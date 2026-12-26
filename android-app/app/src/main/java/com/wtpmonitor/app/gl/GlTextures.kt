package com.wtpmonitor.app.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates crisp procedural Bitmap textures on Android and uploads them to OpenGL ES 3.0
 * with mipmaps & repeat filtering — zero external image assets needed.
 */
object GlTextures {

    class TextureSet(
        val white: Int,
        val grass: Int,
        val concrete: Int,
        val pave: Int,
        val wall: Int,
        val mud: Int,
        val waterRipple: Int,
        val foam: Int,
        val glowRadial: Int,
        val ppliSign: Int
    ) {
        fun dispose() {
            val arr = intArrayOf(white, grass, concrete, pave, wall, mud, waterRipple, foam, glowRadial, ppliSign)
            GLES30.glDeleteTextures(arr.size, arr, 0)
        }
    }

    fun createAll(): TextureSet {
        return TextureSet(
            white = uploadSolidWhite(),
            grass = uploadBitmap(genGrass(512), repeat = true),
            concrete = uploadBitmap(genConcrete(256), repeat = true),
            pave = uploadBitmap(genPave(256), repeat = true),
            wall = uploadBitmap(genCorrugatedWall(256), repeat = true),
            mud = uploadBitmap(genMudBank(256), repeat = true),
            waterRipple = uploadBitmap(genWaterRipple(256), repeat = true),
            foam = uploadBitmap(genFoam(256), repeat = true),
            glowRadial = uploadBitmap(genRadialGlow(128), repeat = false),
            ppliSign = uploadBitmap(genPpliDecal(256, 96), repeat = false)
        )
    }

    private fun uploadSolidWhite(): Int {
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        return uploadBitmap(bmp, repeat = true)
    }

    private fun uploadBitmap(bmp: Bitmap, repeat: Boolean): Int {
        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        val id = tex[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bmp.recycle()
        return id
    }

    private fun genGrass(size: Int): Bitmap {
        val rng = Random(7)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(92, 124, 58))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Organic earth & lush grass mottling
        repeat(80) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            val r = 24f + rng.nextFloat() * 56f
            val warm = it % 2 == 0
            val col = if (warm) Color.argb(46, 134, 118, 62) else Color.argb(56, 46, 86, 30)
            p.shader = RadialGradient(x, y, r, col, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r, p)
        }
        p.shader = null
        // Tiny blades for rich natural ground feel
        repeat(7500) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            val dx = (rng.nextFloat() - 0.5f) * 5f
            val dy = -3f - rng.nextFloat() * 8f
            p.color = if (rng.nextBoolean()) Color.argb(105, 42, 74, 24) else Color.argb(95, 146, 178, 78)
            p.strokeWidth = 1.2f
            c.drawLine(x, y, x + dx, y + dy, p)
        }
        return bmp
    }

    private fun genConcrete(size: Int): Bitmap {
        val rng = Random(19)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(186, 184, 176))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(45) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            val r = 18f + rng.nextFloat() * 44f
            val col = if (it % 2 == 0) Color.argb(30, 72, 68, 58) else Color.argb(36, 232, 230, 222)
            p.shader = RadialGradient(x, y, r, col, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r, p)
        }
        p.shader = null
        repeat(3500) {
            p.color = if (rng.nextBoolean()) Color.argb(60, 65, 62, 56) else Color.argb(65, 236, 234, 228)
            val w = 1f + rng.nextFloat() * 2f
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            c.drawRect(x, y, x + w, y + w, p)
        }
        return bmp
    }

    private fun genPave(size: Int): Bitmap {
        val bmp = genConcrete(size)
        val c = Canvas(bmp)
        val p = Paint().apply {
            color = Color.argb(95, 62, 60, 54)
            strokeWidth = 3f
        }
        val step = size / 2f
        c.drawLine(0f, 0f, size.toFloat(), 0f, p)
        c.drawLine(0f, step, size.toFloat(), step, p)
        c.drawLine(0f, 0f, 0f, size.toFloat(), p)
        c.drawLine(step, 0f, step, size.toFloat(), p)
        return bmp
    }

    private fun genCorrugatedWall(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        var x = 0
        while (x < size) {
            p.shader = LinearGradient(
                x.toFloat(), 0f, (x + 16).toFloat(), 0f,
                intArrayOf(Color.rgb(186, 182, 174), Color.rgb(238, 235, 226), Color.rgb(186, 182, 174)),
                null,
                Shader.TileMode.CLAMP
            )
            c.drawRect(x.toFloat(), 0f, (x + 16).toFloat(), size.toFloat(), p)
            x += 16
        }
        return bmp
    }

    private fun genMudBank(size: Int): Bitmap {
        val rng = Random(31)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(122, 102, 74))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(400) {
            val v = 96 + rng.nextInt(100)
            p.color = Color.argb(210, v, v - 10, v - 26)
            val rx = 2f + rng.nextFloat() * 4f
            val ry = 1.5f + rng.nextFloat() * 3f
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            c.drawOval(x - rx, y - ry, x + rx, y + ry, p)
        }
        return bmp
    }

    private fun genWaterRipple(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val tau = (Math.PI * 2.0).toFloat()
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val w1 = sin((u * 2f + v * 3f) * tau)
                val w2 = cos((u * 5f - v * 2f) * tau) * 0.6f
                val w3 = sin((u * 7f + v * 6f) * tau) * 0.3f
                val k = ((w1 + w2 + w3) * 0.25f + 0.5f).coerceIn(0f, 1f)
                val r = (165 + k * 90).toInt().coerceIn(0, 255)
                val g = (205 + k * 50).toInt().coerceIn(0, 255)
                val b = (225 + k * 30).toInt().coerceIn(0, 255)
                pixels[y * size + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun genFoam(size: Int): Bitmap {
        val rng = Random(42)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(260) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            val r = 4f + rng.nextFloat() * 11f
            p.shader = RadialGradient(
                x, y, r,
                Color.argb(120 + rng.nextInt(110), 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            c.drawCircle(x, y, r, p)
        }
        return bmp
    }

    private fun genRadialGlow(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val half = size * 0.5f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                half, half, half,
                intArrayOf(
                    Color.argb(255, 255, 255, 255),
                    Color.argb(140, 255, 232, 185),
                    Color.argb(40, 255, 200, 120),
                    Color.argb(0, 255, 190, 100)
                ),
                floatArrayOf(0f, 0.28f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(half, half, half, p)
        return bmp
    }

    private fun genPpliDecal(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 95, 209)
            textSize = 68f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText("PPLI", w * 0.5f, h * 0.74f, p)
        return bmp
    }
}
