package com.arcadiagames.tv.ui

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Nitidez e cor para os vídeos de prévia (que são pequenos, 640x480, e ficam grandes na tela):
 * máscara de nitidez (realça os contornos dos pixels) e um pouco mais de saturação.
 */
@UnstableApi
class VideoSharpen(private val amount: Float = 0.9f, private val saturation: Float = 1.18f) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Program(amount, saturation)

    private class Program(private val amount: Float, private val saturation: Float) : BaseGlShaderProgram(false, 1) {
        private val glProgram = GlProgram(VERTEX, FRAGMENT)
        private var texel = floatArrayOf(0f, 0f)

        init {
            glProgram.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            texel = floatArrayOf(1f / inputWidth.coerceAtLeast(1), 1f / inputHeight.coerceAtLeast(1))
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform("uTexel", texel)
            glProgram.setFloatUniform("uAmount", amount)
            glProgram.setFloatUniform("uSaturation", saturation)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        override fun release() {
            super.release()
            runCatching { glProgram.delete() }
        }
    }

    private companion object {
        const val VERTEX = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """
        const val FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexel;
            uniform float uAmount;
            uniform float uSaturation;
            varying vec2 vTexSamplingCoord;
            void main() {
              vec2 uv = vTexSamplingCoord;
              vec4 c = texture2D(uTexSampler, uv);
              vec3 blur = (texture2D(uTexSampler, uv + vec2(uTexel.x, 0.0)).rgb +
                           texture2D(uTexSampler, uv - vec2(uTexel.x, 0.0)).rgb +
                           texture2D(uTexSampler, uv + vec2(0.0, uTexel.y)).rgb +
                           texture2D(uTexSampler, uv - vec2(0.0, uTexel.y)).rgb) * 0.25;
              vec3 sharp = c.rgb + (c.rgb - blur) * uAmount;
              float gray = dot(sharp, vec3(0.299, 0.587, 0.114));
              vec3 col = mix(vec3(gray), sharp, uSaturation);
              gl_FragColor = vec4(clamp(col, 0.0, 1.0), c.a);
            }
        """
    }
}
