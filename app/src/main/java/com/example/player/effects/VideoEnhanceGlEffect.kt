package com.example.player.effects

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.opengl.GLES20
import android.os.Build
import android.view.View
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Applies real-time GPU video beautification (edge-preserving bilateral smoothing +
 * multi-scale unsharp mask sharpening + micro-contrast clarity).
 *
 * - On Android 13+ (API 33+), uses AGSL [RuntimeShader] + [RenderEffect] directly on the
 *   rendering [TextureView], updating immediately even while video is paused and avoiding
 *   codec/VideoFrameProcessor surface compatibility quirks.
 * - On Android 7–12 (API 24–32), falls back to Media3 [VideoEnhanceGlEffect].
 */
object VideoEnhanceRenderEffect {

    private const val AGSL_ENHANCE_SHADER = """
        uniform shader content;
        uniform float2 uMaxCoord;
        uniform float uSharpness;
        uniform float uSmoothness;

        float calcLuma(float3 c) {
            return dot(c, float3(0.299, 0.587, 0.114));
        }

        float3 sampleClamped(float2 coord) {
            return float3(content.eval(clamp(coord, float2(0.0), uMaxCoord)).rgb);
        }

        half4 main(float2 fragCoord) {
            half4 centerSample = content.eval(fragCoord);
            float3 center = float3(centerSample.rgb);

            if (uSharpness <= 0.005 && uSmoothness <= 0.005) {
                return centerSample;
            }

            float stepPx = clamp(max(uMaxCoord.x, uMaxCoord.y) / 720.0, 1.25, 2.75);
            float2 dx1 = float2(stepPx, 0.0);
            float2 dy1 = float2(0.0, stepPx);
            float2 dx2 = float2(stepPx * 2.1, 0.0);
            float2 dy2 = float2(0.0, stepPx * 2.1);

            float3 n0 = sampleClamped(fragCoord - dx1);
            float3 n1 = sampleClamped(fragCoord + dx1);
            float3 n2 = sampleClamped(fragCoord - dy1);
            float3 n3 = sampleClamped(fragCoord + dy1);
            float3 n4 = sampleClamped(fragCoord - dx2 - dy2);
            float3 n5 = sampleClamped(fragCoord + dx2 - dy2);
            float3 n6 = sampleClamped(fragCoord - dx2 + dy2);
            float3 n7 = sampleClamped(fragCoord + dx2 + dy2);

            // 1. Edge-preserving bilateral smoothing for compression denoise & skin softening
            float cLuma = calcLuma(center);
            float invSigma = mix(28.0, 12.0, uSmoothness);
            float d0 = calcLuma(n0) - cLuma;
            float d1 = calcLuma(n1) - cLuma;
            float d2 = calcLuma(n2) - cLuma;
            float d3 = calcLuma(n3) - cLuma;
            float d4 = calcLuma(n4) - cLuma;
            float d5 = calcLuma(n5) - cLuma;
            float d6 = calcLuma(n6) - cLuma;
            float d7 = calcLuma(n7) - cLuma;

            float w0 = exp(-d0 * d0 * invSigma);
            float w1 = exp(-d1 * d1 * invSigma);
            float w2 = exp(-d2 * d2 * invSigma);
            float w3 = exp(-d3 * d3 * invSigma);
            float w4 = exp(-d4 * d4 * invSigma) * 0.65;
            float w5 = exp(-d5 * d5 * invSigma) * 0.65;
            float w6 = exp(-d6 * d6 * invSigma) * 0.65;
            float w7 = exp(-d7 * d7 * invSigma) * 0.65;

            float totalW = 1.0 + w0 + w1 + w2 + w3 + w4 + w5 + w6 + w7;
            float3 smoothColor = (
                center +
                n0 * w0 + n1 * w1 + n2 * w2 + n3 * w3 +
                n4 * w4 + n5 * w5 + n6 * w6 + n7 * w7
            ) / totalW;

            float3 baseColor = mix(center, smoothColor, clamp(uSmoothness * 0.92, 0.0, 0.92));

            // 2. Multi-scale unsharp mask sharpening (clamped to avoid edge halos)
            float3 blur = (n0 + n1 + n2 + n3) * 0.16 + (n4 + n5 + n6 + n7) * 0.09;
            float detail = clamp(calcLuma(baseColor) - calcLuma(blur), -0.32, 0.32);
            float3 sharpened = baseColor + float3(detail * uSharpness * 2.35);

            // 3. Subtle clarity & vibrance polish when enhancement is active
            float boost = max(uSharpness, uSmoothness);
            float finalLuma = calcLuma(sharpened);
            float3 balanced = mix(float3(finalLuma), sharpened, 1.0 + boost * 0.10);
            float3 contrasted = (balanced - 0.5) * (1.0 + uSharpness * 0.07) + 0.5;

            return half4(half3(clamp(contrasted, 0.0, 1.0)), centerSample.a);
        }
    """

    fun applyToView(
        view: View,
        sharpness: Float,
        smoothness: Float,
        widthPx: Int,
        heightPx: Int
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val s = sharpness.coerceIn(0f, 1f)
        val sm = smoothness.coerceIn(0f, 1f)
        val isOff = (s <= 0.005f && sm <= 0.005f) || widthPx <= 1 || heightPx <= 1
        val stateKey = if (isOff) "OFF" else "$s|$sm|$widthPx|$heightPx"
        if (view.tag == stateKey) return
        view.tag = stateKey
        if (isOff) {
            view.setRenderEffect(null)
            return
        }
        applyApi33(view, s, sm, widthPx, heightPx)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun applyApi33(
        view: View,
        sharpness: Float,
        smoothness: Float,
        widthPx: Int,
        heightPx: Int
    ) {
        runCatching {
            val shader = RuntimeShader(AGSL_ENHANCE_SHADER).apply {
                setFloatUniform("uMaxCoord", (widthPx - 1).coerceAtLeast(1).toFloat(), (heightPx - 1).coerceAtLeast(1).toFloat())
                setFloatUniform("uSharpness", sharpness)
                setFloatUniform("uSmoothness", smoothness)
            }
            view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
        }
    }
}

/**
 * Fallback OpenGL ES [GlEffect] for pre-Android 13 (API < 33) devices.
 */
@OptIn(UnstableApi::class)
class VideoEnhanceGlEffect : GlEffect {

    @Volatile
    var sharpness: Float = 0f

    @Volatile
    var smoothness: Float = 0f

    fun updateParameters(sharpness: Float, smoothness: Float) {
        this.sharpness = sharpness.coerceIn(0f, 1f)
        this.smoothness = smoothness.coerceIn(0f, 1f)
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return VideoEnhanceShaderProgram(
            useHdr = useHdr,
            sharpnessProvider = { sharpness },
            smoothnessProvider = { smoothness }
        )
    }
}

@OptIn(UnstableApi::class)
private class VideoEnhanceShaderProgram(
    useHdr: Boolean,
    private val sharpnessProvider: () -> Float,
    private val smoothnessProvider: () -> Float
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var outputWidth: Int = 1
    private var outputHeight: Int = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        outputWidth = inputWidth.coerceAtLeast(1)
        outputHeight = inputHeight.coerceAtLeast(1)
        try {
            if (glProgram == null) {
                glProgram = GlProgram(VERTEX_SHADER_GLSL, FRAGMENT_SHADER_GLSL).apply {
                    setBufferAttribute(
                        "aFramePosition",
                        GlUtil.getNormalizedCoordinateBounds(),
                        GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                    )
                }
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(e)
        }
        return Size(outputWidth, outputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            val stepScale = (maxOf(outputWidth, outputHeight) / 720f).coerceIn(1.25f, 2.75f)
            program.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(stepScale / outputWidth.toFloat(), stepScale / outputHeight.toFloat())
            )
            program.setFloatUniform("uSharpness", sharpnessProvider())
            program.setFloatUniform("uSmoothness", smoothnessProvider())
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram?.delete()
            glProgram = null
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER_GLSL = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        private const val FRAGMENT_SHADER_GLSL = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uSharpness;
            uniform float uSmoothness;
            varying vec2 vTexSamplingCoord;

            float calcLuma(vec3 c) {
                return dot(c, vec3(0.299, 0.587, 0.114));
            }

            void main() {
                vec4 centerSample = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 center = centerSample.rgb;

                if (uSharpness <= 0.005 && uSmoothness <= 0.005) {
                    gl_FragColor = centerSample;
                    return;
                }

                vec2 dx1 = vec2(uTexelSize.x, 0.0);
                vec2 dy1 = vec2(0.0, uTexelSize.y);
                vec2 dx2 = dx1 * 2.1;
                vec2 dy2 = dy1 * 2.1;

                vec3 n0 = texture2D(uTexSampler, clamp(vTexSamplingCoord - dx1, 0.0, 1.0)).rgb;
                vec3 n1 = texture2D(uTexSampler, clamp(vTexSamplingCoord + dx1, 0.0, 1.0)).rgb;
                vec3 n2 = texture2D(uTexSampler, clamp(vTexSamplingCoord - dy1, 0.0, 1.0)).rgb;
                vec3 n3 = texture2D(uTexSampler, clamp(vTexSamplingCoord + dy1, 0.0, 1.0)).rgb;
                vec3 n4 = texture2D(uTexSampler, clamp(vTexSamplingCoord - dx2 - dy2, 0.0, 1.0)).rgb;
                vec3 n5 = texture2D(uTexSampler, clamp(vTexSamplingCoord + dx2 - dy2, 0.0, 1.0)).rgb;
                vec3 n6 = texture2D(uTexSampler, clamp(vTexSamplingCoord - dx2 + dy2, 0.0, 1.0)).rgb;
                vec3 n7 = texture2D(uTexSampler, clamp(vTexSamplingCoord + dx2 + dy2, 0.0, 1.0)).rgb;

                float centerLuma = calcLuma(center);
                float invSigma = mix(28.0, 12.0, uSmoothness);
                float d0 = calcLuma(n0) - centerLuma;
                float d1 = calcLuma(n1) - centerLuma;
                float d2 = calcLuma(n2) - centerLuma;
                float d3 = calcLuma(n3) - centerLuma;
                float d4 = calcLuma(n4) - centerLuma;
                float d5 = calcLuma(n5) - centerLuma;
                float d6 = calcLuma(n6) - centerLuma;
                float d7 = calcLuma(n7) - centerLuma;

                float w0 = exp(-d0 * d0 * invSigma);
                float w1 = exp(-d1 * d1 * invSigma);
                float w2 = exp(-d2 * d2 * invSigma);
                float w3 = exp(-d3 * d3 * invSigma);
                float w4 = exp(-d4 * d4 * invSigma) * 0.65;
                float w5 = exp(-d5 * d5 * invSigma) * 0.65;
                float w6 = exp(-d6 * d6 * invSigma) * 0.65;
                float w7 = exp(-d7 * d7 * invSigma) * 0.65;

                float totalWeight = 1.0 + w0 + w1 + w2 + w3 + w4 + w5 + w6 + w7;
                vec3 smoothColor = (
                    center +
                    n0 * w0 + n1 * w1 + n2 * w2 + n3 * w3 +
                    n4 * w4 + n5 * w5 + n6 * w6 + n7 * w7
                ) / totalWeight;

                vec3 baseColor = mix(center, smoothColor, clamp(uSmoothness * 0.92, 0.0, 0.92));

                vec3 boxBlur = (n0 + n1 + n2 + n3) * 0.16 + (n4 + n5 + n6 + n7) * 0.09;
                float detail = clamp(calcLuma(baseColor) - calcLuma(boxBlur), -0.32, 0.32);
                vec3 sharpened = baseColor + vec3(detail * uSharpness * 2.35);

                float boost = max(uSharpness, uSmoothness);
                float finalLuma = calcLuma(sharpened);
                vec3 balanced = mix(vec3(finalLuma), sharpened, 1.0 + boost * 0.10);
                vec3 contrasted = (balanced - 0.5) * (1.0 + uSharpness * 0.07) + 0.5;

                gl_FragColor = vec4(clamp(contrasted, 0.0, 1.0), centerSample.a);
            }
        """
    }
}
