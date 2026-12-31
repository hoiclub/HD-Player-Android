package com.example.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

data class AudioPlaybackSnapshot(
    val title: String = "",
    val artist: String = "",
    val formatLabel: String = "",
    val thumbnailPath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false
)

interface AudioSessionCallbacks {
    fun onPlayPause()
    fun onNext()
    fun onPrevious()
    fun onSeekTo(positionMs: Long)
    fun onStop()
}

object AudioSessionBridge {
    @Volatile
    var snapshot: AudioPlaybackSnapshot = AudioPlaybackSnapshot()

    @Volatile
    var callbacks: AudioSessionCallbacks? = null

    @Volatile
    var activeService: AudioPlaybackService? = null

    @Volatile
    var isForegroundRunning: Boolean = false

    fun updateSnapshot(newSnapshot: AudioPlaybackSnapshot) {
        snapshot = newSnapshot
        activeService?.refreshNotificationFromBridge()
    }
}

class AudioPlaybackService : Service() {

    private var mediaSession: MediaSession? = null
    private var lastArtPath: String? = null
    private var cachedArtBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        mediaSession = MediaSession(this, "HDPlayerMusicSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    if (!AudioSessionBridge.snapshot.isPlaying) {
                        AudioSessionBridge.callbacks?.onPlayPause()
                    }
                }

                override fun onPause() {
                    if (AudioSessionBridge.snapshot.isPlaying) {
                        AudioSessionBridge.callbacks?.onPlayPause()
                    }
                }

                override fun onSkipToNext() {
                    AudioSessionBridge.callbacks?.onNext()
                }

                override fun onSkipToPrevious() {
                    AudioSessionBridge.callbacks?.onPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    AudioSessionBridge.callbacks?.onSeekTo(pos)
                }

                override fun onStop() {
                    AudioSessionBridge.callbacks?.onStop()
                    stopForegroundAndSelf()
                }
            })
            isActive = true
        }
        AudioSessionBridge.activeService = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> AudioSessionBridge.callbacks?.onPlayPause()
            ACTION_NEXT -> AudioSessionBridge.callbacks?.onNext()
            ACTION_PREVIOUS -> AudioSessionBridge.callbacks?.onPrevious()
            ACTION_STOP -> {
                AudioSessionBridge.callbacks?.onStop()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            else -> Unit
        }
        publishNotification(asForeground = true)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!AudioSessionBridge.snapshot.isPlaying) {
            stopForegroundAndSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        AudioSessionBridge.isForegroundRunning = false
        if (AudioSessionBridge.activeService === this) {
            AudioSessionBridge.activeService = null
        }
        mediaSession?.runCatching {
            isActive = false
            release()
        }
        mediaSession = null
        cachedArtBitmap = null
        lastArtPath = null
        super.onDestroy()
    }

    fun refreshNotificationFromBridge() {
        publishNotification(asForeground = false)
    }

    private fun stopForegroundAndSelf() {
        AudioSessionBridge.isForegroundRunning = false
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_music_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_music_desc)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun loadArtBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) {
            lastArtPath = null
            cachedArtBitmap = null
            return null
        }
        if (path == lastArtPath && cachedArtBitmap != null) {
            return cachedArtBitmap
        }
        val decoded = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        lastArtPath = path
        cachedArtBitmap = decoded
        return decoded
    }

    private fun publishNotification(asForeground: Boolean) {
        val snap = AudioPlaybackSnapshot(
            title = AudioSessionBridge.snapshot.title.ifBlank { getString(R.string.app_name) },
            artist = AudioSessionBridge.snapshot.artist,
            formatLabel = AudioSessionBridge.snapshot.formatLabel,
            thumbnailPath = AudioSessionBridge.snapshot.thumbnailPath,
            isPlaying = AudioSessionBridge.snapshot.isPlaying,
            positionMs = AudioSessionBridge.snapshot.positionMs,
            durationMs = AudioSessionBridge.snapshot.durationMs,
            hasPrevious = AudioSessionBridge.snapshot.hasPrevious,
            hasNext = AudioSessionBridge.snapshot.hasNext
        )
        val artBitmap = loadArtBitmap(snap.thumbnailPath)
        val subtitleText = listOfNotNull(
            snap.artist.takeIf { it.isNotBlank() },
            snap.formatLabel.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { getString(R.string.music_playback_notification_subtitle) }

        mediaSession?.let { session ->
            val metadataBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, snap.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitleText)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, snap.durationMs.coerceAtLeast(0L))
            if (artBitmap != null) {
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artBitmap)
            }
            session.setMetadata(metadataBuilder.build())

            val playbackStateCode = if (snap.isPlaying) {
                PlaybackState.STATE_PLAYING
            } else {
                PlaybackState.STATE_PAUSED
            }
            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_STOP
            session.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(playbackStateCode, snap.positionMs.coerceAtLeast(0L), if (snap.isPlaying) 1.0f else 0f, SystemClock.elapsedRealtime())
                    .build()
            )
        }

        val contentIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_ACTIVE_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = serviceActionPendingIntent(101, ACTION_PREVIOUS)
        val toggleIntent = serviceActionPendingIntent(102, ACTION_TOGGLE_PLAY_PAUSE)
        val nextIntent = serviceActionPendingIntent(103, ACTION_NEXT)
        val stopIntent = serviceActionPendingIntent(104, ACTION_STOP)

        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }

        builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(snap.title)
            .setContentText(subtitleText)
            .setContentIntent(contentIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(snap.isPlaying)
            .setOnlyAlertOnce(true)
            .setDeleteIntent(stopIntent)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    getString(R.string.action_previous_track),
                    prevIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    if (snap.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (snap.isPlaying) getString(R.string.action_pause) else getString(R.string.action_play),
                    toggleIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    getString(R.string.action_next_track),
                    nextIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    getString(R.string.action_stop),
                    stopIntent
                ).build()
            )

        if (artBitmap != null) {
            builder.setLargeIcon(artBitmap)
        }
        mediaSession?.sessionToken?.let { token ->
            builder.setStyle(
                Notification.MediaStyle()
                    .setMediaSession(token)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        }

        val notification = builder.build()
        if (asForeground || !AudioSessionBridge.isForegroundRunning) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            AudioSessionBridge.isForegroundRunning = true
        } else {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun serviceActionPendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(this, AudioPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val TAG = "AudioPlaybackService"
        private const val CHANNEL_ID = "hd_player_music_playback"
        private const val NOTIFICATION_ID = 4102

        const val EXTRA_OPEN_ACTIVE_PLAYER = "extra_open_active_player"
        private const val ACTION_START_OR_UPDATE = "com.example.player.ACTION_START_OR_UPDATE"
        private const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.player.ACTION_TOGGLE_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.example.player.ACTION_NEXT"
        private const val ACTION_PREVIOUS = "com.example.player.ACTION_PREVIOUS"
        private const val ACTION_STOP = "com.example.player.ACTION_STOP"
        private const val ACTION_STOP_SERVICE = "com.example.player.ACTION_STOP_SERVICE"

        fun startOrUpdate(context: Context, snapshot: AudioPlaybackSnapshot) {
            AudioSessionBridge.snapshot = snapshot
            val active = AudioSessionBridge.activeService
            if (active != null && AudioSessionBridge.isForegroundRunning) {
                active.refreshNotificationFromBridge()
                return
            }
            val intent = Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start AudioPlaybackService in current state: ${err.message}")
            }
        }

        fun stop(context: Context) {
            AudioSessionBridge.isForegroundRunning = false
            val active = AudioSessionBridge.activeService
            if (active != null) {
                runCatching {
                    active.stopSelf()
                }
            }
            runCatching {
                context.stopService(Intent(context, AudioPlaybackService::class.java))
            }
        }
    }
}
