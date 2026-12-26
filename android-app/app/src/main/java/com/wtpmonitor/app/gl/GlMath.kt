package com.wtpmonitor.app.gl

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3f(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun copyOf() = Vec3f(x, y, z)
    operator fun plus(o: Vec3f) = Vec3f(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3f) = Vec3f(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3f(x * s, y * s, z * s)
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3f {
        val l = length()
        return if (l > 1e-6f) Vec3f(x / l, y / l, z / l) else Vec3f(0f, 1f, 0f)
    }
    companion object {
        fun lerp(a: Vec3f, b: Vec3f, t: Float) =
            Vec3f(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)
        fun dot(a: Vec3f, b: Vec3f) = a.x * b.x + a.y * b.y + a.z * b.z
        fun cross(a: Vec3f, b: Vec3f) = Vec3f(
            a.y * b.z - a.z * b.y,
            a.z * b.x - a.x * b.z,
            a.x * b.y - a.y * b.x
        )
    }
}

fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

fun colorHex(rgb: Int): FloatArray {
    val r = ((rgb shr 16) and 0xFF) / 255f
    val g = ((rgb shr 8) and 0xFF) / 255f
    val b = (rgb and 0xFF) / 255f
    return floatArrayOf(r, g, b)
}

/**
 * Interleaved vertex buffer format:
 * pos(3) + normal(3) + uv(2) + color(3) = 11 floats per vertex (44 bytes).
 */
class GlMesh(
    val vao: Int,
    val vbo: Int,
    val ibo: Int,
    val indexCount: Int,
    val dynamicVertices: Boolean = false
) {
    fun draw() {
        if (indexCount <= 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun updateVertices(verts: FloatArray) {
        val fb = floatBuffer(verts)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, verts.size * 4, fb)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun dispose() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
    }

    companion object {
        const val STRIDE_FLOATS = 11
        const val STRIDE_BYTES = STRIDE_FLOATS * 4

        fun create(vertices: FloatArray, indices: IntArray, dynamic: Boolean = false): GlMesh {
            val vaos = IntArray(1)
            val bufs = IntArray(2)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glGenBuffers(2, bufs, 0)

            val vao = vaos[0]
            val vbo = bufs[0]
            val ibo = bufs[1]

            GLES30.glBindVertexArray(vao)

            val vBuf = floatBuffer(vertices)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                vertices.size * 4,
                vBuf,
                if (dynamic) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW
            )

            val iBuf = intBuffer(indices)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES30.glBufferData(
                GLES30.GL_ELEMENT_ARRAY_BUFFER,
                indices.size * 4,
                iBuf,
                GLES30.GL_STATIC_DRAW
            )

            // location 0: position (3)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 0)
            // location 1: normal (3)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 3 * 4)
            // location 2: uv (2)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, STRIDE_BYTES, 6 * 4)
            // location 3: color (3)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 8 * 4)

            GLES30.glBindVertexArray(0)
            return GlMesh(vao, vbo, ibo, indices.size, dynamic)
        }

        private fun floatBuffer(data: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(data)
                position(0)
            }

        private fun intBuffer(data: IntArray): IntBuffer =
            ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().apply {
                put(data)
                position(0)
            }
    }
}

/**
 * Lightweight procedural geometry builder supporting boxes, cylinders, cones,
 * spheres, tori, discs, ribbons, pipes between points, and merged static batches.
 */
class MeshBuilder {
    private val verts = FloatArrayList(4096)
    private val idxs = IntArrayList(4096)

    private class FloatArrayList(cap: Int) {
        var data = FloatArray(cap)
        var size = 0
        fun add(v: Float) {
            if (size >= data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        fun toArray() = data.copyOf(size)
    }

    private class IntArrayList(cap: Int) {
        var data = IntArray(cap)
        var size = 0
        fun add(v: Int) {
            if (size >= data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        fun toArray() = data.copyOf(size)
    }

    val vertexCount: Int get() = verts.size / GlMesh.STRIDE_FLOATS

    fun addVertex(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float = 1f, g: Float = 1f, b: Float = 1f
    ): Int {
        val idx = vertexCount
        verts.add(px); verts.add(py); verts.add(pz)
        verts.add(nx); verts.add(ny); verts.add(nz)
        verts.add(u); verts.add(v)
        verts.add(r); verts.add(g); verts.add(b)
        return idx
    }

    fun addTri(a: Int, b: Int, c: Int) {
        idxs.add(a); idxs.add(b); idxs.add(c)
    }

    fun addQuad(a: Int, b: Int, c: Int, d: Int) {
        idxs.add(a); idxs.add(b); idxs.add(c)
        idxs.add(a); idxs.add(c); idxs.add(d)
    }

    fun box(
        w: Float, h: Float, d: Float,
        cx: Float = 0f, cy: Float = 0f, cz: Float = 0f,
        rgb: Int = 0xFFFFFF,
        tile: Float = 0f,
        rotY: Float = 0f
    ): MeshBuilder {
        val col = colorHex(rgb)
        val hw = w * 0.5f; val hh = h * 0.5f; val hd = d * 0.5f
        val cY = cos(rotY); val sY = sin(rotY)

        fun face(
            pts: Array<FloatArray>,
            nx: Float, ny: Float, nz: Float,
            uLen: Float, vLen: Float
        ) {
            val uScale = if (tile > 0f) uLen / tile else 1f
            val vScale = if (tile > 0f) vLen / tile else 1f
            val uvs = arrayOf(
                floatArrayOf(0f, 0f),
                floatArrayOf(uScale, 0f),
                floatArrayOf(uScale, vScale),
                floatArrayOf(0f, vScale)
            )
            val rnx = nx * cY + nz * sY
            val rnz = -nx * sY + nz * cY
            val base = vertexCount
            for (i in 0 until 4) {
                val lx = pts[i][0]; val ly = pts[i][1]; val lz = pts[i][2]
                val rx = lx * cY + lz * sY + cx
                val rz = -lx * sY + lz * cY + cz
                addVertex(rx, ly + cy, rz, rnx, ny, rnz, uvs[i][0], uvs[i][1], col[0], col[1], col[2])
            }
            addQuad(base, base + 1, base + 2, base + 3)
        }

        // Front (+Z)
        face(arrayOf(floatArrayOf(-hw, -hh, hd), floatArrayOf(hw, -hh, hd), floatArrayOf(hw, hh, hd), floatArrayOf(-hw, hh, hd)), 0f, 0f, 1f, w, h)
        // Back (-Z)
        face(arrayOf(floatArrayOf(hw, -hh, -hd), floatArrayOf(-hw, -hh, -hd), floatArrayOf(-hw, hh, -hd), floatArrayOf(hw, hh, -hd)), 0f, 0f, -1f, w, h)
        // Right (+X)
        face(arrayOf(floatArrayOf(hw, -hh, hd), floatArrayOf(hw, -hh, -hd), floatArrayOf(hw, hh, -hd), floatArrayOf(hw, hh, hd)), 1f, 0f, 0f, d, h)
        // Left (-X)
        face(arrayOf(floatArrayOf(-hw, -hh, -hd), floatArrayOf(-hw, -hh, hd), floatArrayOf(-hw, hh, hd), floatArrayOf(-hw, hh, -hd)), -1f, 0f, 0f, d, h)
        // Top (+Y)
        face(arrayOf(floatArrayOf(-hw, hh, hd), floatArrayOf(hw, hh, hd), floatArrayOf(hw, hh, -hd), floatArrayOf(-hw, hh, -hd)), 0f, 1f, 0f, w, d)
        // Bottom (-Y)
        face(arrayOf(floatArrayOf(-hw, -hh, -hd), floatArrayOf(hw, -hh, -hd), floatArrayOf(hw, -hh, hd), floatArrayOf(-hw, -hh, hd)), 0f, -1f, 0f, w, d)
        return this
    }

    fun planeXZ(
        w: Float, d: Float,
        cx: Float = 0f, cy: Float = 0f, cz: Float = 0f,
        rgb: Int = 0xFFFFFF,
        uRep: Float = 1f, vRep: Float = 1f
    ): MeshBuilder {
        val col = colorHex(rgb)
        val hw = w * 0.5f; val hd = d * 0.5f
        val b = vertexCount
        addVertex(cx - hw, cy, cz + hd, 0f, 1f, 0f, 0f, vRep, col[0], col[1], col[2])
        addVertex(cx + hw, cy, cz + hd, 0f, 1f, 0f, uRep, vRep, col[0], col[1], col[2])
        addVertex(cx + hw, cy, cz - hd, 0f, 1f, 0f, uRep, 0f, col[0], col[1], col[2])
        addVertex(cx - hw, cy, cz - hd, 0f, 1f, 0f, 0f, 0f, col[0], col[1], col[2])
        addQuad(b, b + 1, b + 2, b + 3)
        return this
    }

    fun cylinder(
        rTop: Float, rBot: Float, h: Float,
        cx: Float = 0f, cy: Float = 0f, cz: Float = 0f,
        seg: Int = 20,
        rgb: Int = 0xFFFFFF,
        caps: Boolean = true,
        axis: Char = 'y'
    ): MeshBuilder {
        val col = colorHex(rgb)
        val hh = h * 0.5f
        val slope = (rBot - rTop) / maxOf(0.001f, h)

        fun mapPt(lx: Float, ly: Float, lz: Float): Vec3f = when (axis) {
            'x' -> Vec3f(ly + cx, -lx + cy, lz + cz)
            'z' -> Vec3f(lx + cx, lz + cy, ly + cz)
            else -> Vec3f(lx + cx, ly + cy, lz + cz)
        }

        fun mapNrm(lx: Float, ly: Float, lz: Float): Vec3f = when (axis) {
            'x' -> Vec3f(ly, -lx, lz)
            'z' -> Vec3f(lx, lz, ly)
            else -> Vec3f(lx, ly, lz)
        }.normalized()

        val sideStart = vertexCount
        for (i in 0..seg) {
            val u = i.toFloat() / seg
            val a = u * 2f * PI.toFloat()
            val ca = cos(a); val sa = sin(a)
            val n = mapNrm(ca, slope, sa)
            val pBot = mapPt(ca * rBot, -hh, sa * rBot)
            val pTop = mapPt(ca * rTop, hh, sa * rTop)
            addVertex(pBot.x, pBot.y, pBot.z, n.x, n.y, n.z, u, 0f, col[0], col[1], col[2])
            addVertex(pTop.x, pTop.y, pTop.z, n.x, n.y, n.z, u, 1f, col[0], col[1], col[2])
        }
        for (i in 0 until seg) {
            val b0 = sideStart + i * 2
            addQuad(b0, b0 + 2, b0 + 3, b0 + 1)
        }

        if (caps) {
            if (rTop > 0.001f) {
                val nTop = mapNrm(0f, 1f, 0f)
                val pCenter = mapPt(0f, hh, 0f)
                val cIdx = addVertex(pCenter.x, pCenter.y, pCenter.z, nTop.x, nTop.y, nTop.z, 0.5f, 0.5f, col[0], col[1], col[2])
                for (i in 0..seg) {
                    val a = i.toFloat() / seg * 2f * PI.toFloat()
                    val ca = cos(a); val sa = sin(a)
                    val p = mapPt(ca * rTop, hh, sa * rTop)
                    addVertex(p.x, p.y, p.z, nTop.x, nTop.y, nTop.z, 0.5f + ca * 0.5f, 0.5f + sa * 0.5f, col[0], col[1], col[2])
                }
                for (i in 0 until seg) {
                    addTri(cIdx, cIdx + 1 + i + 1, cIdx + 1 + i)
                }
            }
            if (rBot > 0.001f) {
                val nBot = mapNrm(0f, -1f, 0f)
                val pCenter = mapPt(0f, -hh, 0f)
                val cIdx = addVertex(pCenter.x, pCenter.y, pCenter.z, nBot.x, nBot.y, nBot.z, 0.5f, 0.5f, col[0], col[1], col[2])
                for (i in 0..seg) {
                    val a = i.toFloat() / seg * 2f * PI.toFloat()
                    val ca = cos(a); val sa = sin(a)
                    val p = mapPt(ca * rBot, -hh, sa * rBot)
                    addVertex(p.x, p.y, p.z, nBot.x, nBot.y, nBot.z, 0.5f + ca * 0.5f, 0.5f + sa * 0.5f, col[0], col[1], col[2])
                }
                for (i in 0 until seg) {
                    addTri(cIdx, cIdx + 1 + i, cIdx + 1 + i + 1)
                }
            }
        }
        return this
    }

    fun sphere(
        radius: Float,
        cx: Float = 0f, cy: Float = 0f, cz: Float = 0f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
        rings: Int = 10, sectors: Int = 14,
        rgb: Int = 0xFFFFFF,
        organicSeed: Float = 0f,
        topTintHex: Int? = null
    ): MeshBuilder {
        val col = colorHex(rgb)
        val topCol = topTintHex?.let { colorHex(it) }
        val start = vertexCount
        for (i in 0..rings) {
            val v = i.toFloat() / rings
            val phi = v * PI.toFloat()
            val sp = sin(phi); val cp = cos(phi)
            for (j in 0..sectors) {
                val u = j.toFloat() / sectors
                val theta = u * 2f * PI.toFloat()
                val nx = sp * cos(theta)
                val ny = cp
                val nz = sp * sin(theta)
                var k = 1f
                if (organicSeed != 0f) {
                    val n = sin(nx * 4.1f + organicSeed) * cos(ny * 3.7f + organicSeed * 1.4f) +
                        sin(nz * 4.9f + organicSeed * 0.7f) * 0.5f
                    k = 1f + 0.14f * n
                }
                val rMix: Float; val gMix: Float; val bMix: Float
                if (topCol != null) {
                    val hMix = smoothstep(-0.4f, 0.7f, ny)
                    val shade = 0.68f + 0.38f * hMix
                    rMix = (col[0] + (topCol[0] - col[0]) * hMix) * shade
                    gMix = (col[1] + (topCol[1] - col[1]) * hMix) * shade
                    bMix = (col[2] + (topCol[2] - col[2]) * hMix) * shade
                } else {
                    rMix = col[0]; gMix = col[1]; bMix = col[2]
                }
                addVertex(
                    cx + nx * radius * sx * k,
                    cy + ny * radius * sy * k,
                    cz + nz * radius * sz * k,
                    nx, ny, nz,
                    u, v,
                    rMix, gMix, bMix
                )
            }
        }
        val stride = sectors + 1
        for (i in 0 until rings) {
            for (j in 0 until sectors) {
                val a = start + i * stride + j
                val b = a + stride
                addQuad(a, b, b + 1, a + 1)
            }
        }
        return this
    }

    fun torus(
        majorR: Float, minorR: Float,
        cx: Float = 0f, cy: Float = 0f, cz: Float = 0f,
        majorSeg: Int = 24, minorSeg: Int = 8,
        rgb: Int = 0xFFFFFF,
        axis: Char = 'y'
    ): MeshBuilder {
        val col = colorHex(rgb)
        val start = vertexCount
        for (i in 0..majorSeg) {
            val u = i.toFloat() / majorSeg
            val theta = u * 2f * PI.toFloat()
            val ct = cos(theta); val st = sin(theta)
            for (j in 0..minorSeg) {
                val v = j.toFloat() / minorSeg
                val phi = v * 2f * PI.toFloat()
                val cp = cos(phi); val sp = sin(phi)
                val r = majorR + minorR * cp
                val lx = r * ct
                val ly = minorR * sp
                val lz = r * st
                val nx = cp * ct
                val ny = sp
                val nz = cp * st
                val p = when (axis) {
                    'x' -> Vec3f(ly + cx, lx + cy, lz + cz)
                    'z' -> Vec3f(lx + cx, lz + cy, ly + cz)
                    else -> Vec3f(lx + cx, ly + cy, lz + cz)
                }
                val n = when (axis) {
                    'x' -> Vec3f(ny, nx, nz)
                    'z' -> Vec3f(nx, nz, ny)
                    else -> Vec3f(nx, ny, nz)
                }
                addVertex(p.x, p.y, p.z, n.x, n.y, n.z, u, v, col[0], col[1], col[2])
            }
        }
        val stride = minorSeg + 1
        for (i in 0 until majorSeg) {
            for (j in 0 until minorSeg) {
                val a = start + i * stride + j
                val b = a + stride
                addQuad(a, b, b + 1, a + 1)
            }
        }
        return this
    }

    fun segment(
        a: Vec3f, b: Vec3f, r: Float,
        seg: Int = 12,
        rgb: Int = 0xFFFFFF,
        caps: Boolean = false
    ): MeshBuilder {
        val dir = b - a
        val len = dir.length()
        if (len < 1e-4f) return this
        val uAxis = dir.normalized()
        val ref = if (kotlin.math.abs(uAxis.y) < 0.92f) Vec3f(0f, 1f, 0f) else Vec3f(1f, 0f, 0f)
        val right = Vec3f.cross(uAxis, ref).normalized()
        val fwd = Vec3f.cross(right, uAxis).normalized()
        val col = colorHex(rgb)

        val start = vertexCount
        for (i in 0..seg) {
            val u = i.toFloat() / seg
            val ang = u * 2f * PI.toFloat()
            val ca = cos(ang); val sa = sin(ang)
            val n = (right * ca + fwd * sa).normalized()
            val p0 = a + n * r
            val p1 = b + n * r
            addVertex(p0.x, p0.y, p0.z, n.x, n.y, n.z, u, 0f, col[0], col[1], col[2])
            addVertex(p1.x, p1.y, p1.z, n.x, n.y, n.z, u, len * 0.5f, col[0], col[1], col[2])
        }
        for (i in 0 until seg) {
            val k = start + i * 2
            addQuad(k, k + 2, k + 3, k + 1)
        }
        if (caps) {
            val c0 = addVertex(a.x, a.y, a.z, -uAxis.x, -uAxis.y, -uAxis.z, 0.5f, 0.5f, col[0], col[1], col[2])
            val c1 = addVertex(b.x, b.y, b.z, uAxis.x, uAxis.y, uAxis.z, 0.5f, 0.5f, col[0], col[1], col[2])
            for (i in 0 until seg) {
                addTri(c0, start + i * 2, start + (i + 1) * 2)
                addTri(c1, start + (i + 1) * 2 + 1, start + i * 2 + 1)
            }
        }
        return this
    }

    fun pipePolyline(
        pts: List<Vec3f>, r: Float,
        rgb: Int = 0x1D5FB4,
        withFlanges: Boolean = true,
        withSupports: Boolean = true,
        flangeRgb: Int = 0xB9C0C8,
        supportRgb: Int = 0x30353D
    ): MeshBuilder {
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            val d = b - a
            val len = d.length()
            segment(a, b, r, 12, rgb, caps = false)
            if (withFlanges && len > 0.9f) {
                val u = d.normalized()
                val f1a = a + u * 0.08f; val f1b = a + u * 0.17f
                val f2a = b - u * 0.17f; val f2b = b - u * 0.08f
                segment(f1a, f1b, r * 1.45f, 12, flangeRgb, caps = true)
                segment(f2a, f2b, r * 1.45f, 12, flangeRgb, caps = true)
            }
            if (withSupports && len > 2.6f && kotlin.math.abs(d.y) < 0.05f && a.y > 0.85f) {
                val n = (len / 3.2f).toInt().coerceAtLeast(1)
                for (k in 1..n) {
                    val t = k.toFloat() / (n + 1)
                    val px = a.x + d.x * t
                    val pz = a.z + d.z * t
                    val py = a.y - r
                    if (py > 0.1f) {
                        cylinder(0.05f, 0.05f, py, px, py * 0.5f, pz, 6, supportRgb, caps = false)
                        box(0.34f, 0.06f, 0.34f, px, 0.06f, pz, supportRgb)
                    }
                }
            }
        }
        pts.forEach { p ->
            sphere(r * 1.12f, p.x, p.y, p.z, rings = 6, sectors = 10, rgb = rgb)
        }
        return this
    }

    /**
     * Curved river ribbon along center points with variable half-width and UV tiling.
     */
    fun riverStrip(
        centers: List<Pair<Float, Float>>,
        y: Float,
        halfWidthBase: Float,
        uCross: Float,
        vTileLen: Float,
        edgeColor: Int,
        midColor: Int,
        offsetLeft: Float = -1f,
        offsetRight: Float = 1f
    ): MeshBuilder {
        val cE = colorHex(edgeColor)
        val cM = colorHex(midColor)
        var dist = 0f
        val start = vertexCount
        val cols = 5
        centers.forEachIndexed { i, p ->
            val prev = centers[maxOf(0, i - 1)]
            val next = centers[minOf(centers.size - 1, i + 1)]
            var tx = next.first - prev.first
            var tz = next.second - prev.second
            val tl = hypot(tx, tz).coerceAtLeast(1e-4f)
            tx /= tl; tz /= tl
            if (i > 0) dist += hypot(p.first - prev.first, p.second - prev.second)
            val hw = halfWidthBase + 0.5f * sin(p.second / 9f)
            for (c in 0 until cols) {
                val frac = c.toFloat() / (cols - 1)
                val s = offsetLeft + (offsetRight - offsetLeft) * frac
                val off = s * hw
                val midBlend = 1f - kotlin.math.abs(s).coerceIn(0f, 1f)
                val r = cE[0] + (cM[0] - cE[0]) * midBlend
                val g = cE[1] + (cM[1] - cE[1]) * midBlend
                val b = cE[2] + (cM[2] - cE[2]) * midBlend
                addVertex(
                    p.first - tz * off,
                    y,
                    p.second + tx * off,
                    0f, 1f, 0f,
                    frac * uCross,
                    dist / vTileLen,
                    r, g, b
                )
            }
        }
        for (i in 0 until centers.size - 1) {
            for (c in 0 until cols - 1) {
                val a = start + i * cols + c
                val b = a + cols
                addQuad(a, b, b + 1, a + 1)
            }
        }
        return this
    }

    fun railingCircle(cx: Float, cz: Float, r: Float, yBase: Float, posts: Int = 20, rgb: Int = 0xE8B21C): MeshBuilder {
        for (i in 0 until posts) {
            val a = i.toFloat() / posts * 2f * PI.toFloat()
            cylinder(0.028f, 0.028f, 0.62f, cx + cos(a) * r, yBase + 0.31f, cz + sin(a) * r, 6, rgb, caps = false)
        }
        torus(r, 0.03f, cx, yBase + 0.62f, cz, majorSeg = 28, minorSeg = 6, rgb = rgb)
        torus(r, 0.022f, cx, yBase + 0.32f, cz, majorSeg = 28, minorSeg = 6, rgb = rgb)
        return this
    }

    fun disc(r: Float, cx: Float, cy: Float, cz: Float, seg: Int = 20, rgb: Int = 0xFFFFFF): MeshBuilder {
        val col = colorHex(rgb)
        val c = addVertex(cx, cy, cz, 0f, 1f, 0f, 0.5f, 0.5f, col[0], col[1], col[2])
        for (i in 0..seg) {
            val a = i.toFloat() / seg * 2f * PI.toFloat()
            val ca = cos(a); val sa = sin(a)
            addVertex(cx + ca * r, cy, cz + sa * r, 0f, 1f, 0f, 0.5f + ca * 0.5f, 0.5f + sa * 0.5f, col[0], col[1], col[2])
        }
        for (i in 0 until seg) {
            addTri(c, c + 1 + i + 1, c + 1 + i)
        }
        return this
    }

    fun ring(innerR: Float, outerR: Float, cx: Float, cy: Float, cz: Float, seg: Int = 28, rgb: Int = 0xFFFFFF): MeshBuilder {
        val col = colorHex(rgb)
        val start = vertexCount
        for (i in 0..seg) {
            val u = i.toFloat() / seg
            val a = u * 2f * PI.toFloat()
            val ca = cos(a); val sa = sin(a)
            addVertex(cx + ca * innerR, cy, cz + sa * innerR, 0f, 1f, 0f, u, 0f, col[0], col[1], col[2])
            addVertex(cx + ca * outerR, cy, cz + sa * outerR, 0f, 1f, 0f, u, 1f, col[0], col[1], col[2])
        }
        for (i in 0 until seg) {
            val k = start + i * 2
            addQuad(k, k + 2, k + 3, k + 1)
        }
        return this
    }

    /**
     * Pitched gable roof with crisp ridge overhang, gable triangle walls, and standing-seam UV tiling.
     */
    fun gableRoof(
        w: Float, d: Float, rise: Float,
        cx: Float, yBase: Float, cz: Float,
        roofRgb: Int = 0x435062,
        gableRgb: Int = 0xE6E2D6,
        overhangX: Float = 0.35f,
        overhangZ: Float = 0.4f,
        tile: Float = 2.6f
    ): MeshBuilder {
        val rc = colorHex(roofRgb)
        val gc = colorHex(gableRgb)
        val hw = w * 0.5f
        val hd = d * 0.5f
        val rhw = hw + overhangX
        val rhd = hd + overhangZ
        val slopeLen = hypot(rhd, rise)
        val nx = 0f
        val ny = rhd / slopeLen
        val nz = rise / slopeLen
        val uLen = (rhw * 2f) / tile
        val vLen = slopeLen / tile

        // Front slope (+Z)
        val f0 = addVertex(cx - rhw, yBase, cz + rhd, nx, ny, nz, 0f, 0f, rc[0], rc[1], rc[2])
        val f1 = addVertex(cx + rhw, yBase, cz + rhd, nx, ny, nz, uLen, 0f, rc[0], rc[1], rc[2])
        val f2 = addVertex(cx + rhw, yBase + rise, cz, nx, ny, nz, uLen, vLen, rc[0], rc[1], rc[2])
        val f3 = addVertex(cx - rhw, yBase + rise, cz, nx, ny, nz, 0f, vLen, rc[0], rc[1], rc[2])
        addQuad(f0, f1, f2, f3)

        // Back slope (-Z)
        val b0 = addVertex(cx + rhw, yBase, cz - rhd, nx, ny, -nz, 0f, 0f, rc[0], rc[1], rc[2])
        val b1 = addVertex(cx - rhw, yBase, cz - rhd, nx, ny, -nz, uLen, 0f, rc[0], rc[1], rc[2])
        val b2 = addVertex(cx - rhw, yBase + rise, cz, nx, ny, -nz, uLen, vLen, rc[0], rc[1], rc[2])
        val b3 = addVertex(cx + rhw, yBase + rise, cz, nx, ny, -nz, 0f, vLen, rc[0], rc[1], rc[2])
        addQuad(b0, b1, b2, b3)

        // Roof fascia thickness trim along eaves
        box(rhw * 2f, 0.14f, 0.09f, cx, yBase - 0.04f, cz + rhd, roofRgb)
        box(rhw * 2f, 0.14f, 0.09f, cx, yBase - 0.04f, cz - rhd, roofRgb)
        // Ridge cap
        box(rhw * 2f + 0.06f, 0.12f, 0.34f, cx, yBase + rise + 0.04f, cz, 0x313C4A)

        // Left & Right gable triangles
        val l0 = addVertex(cx - hw, yBase, cz - hd, -1f, 0f, 0f, 0f, 0f, gc[0], gc[1], gc[2])
        val l1 = addVertex(cx - hw, yBase, cz + hd, -1f, 0f, 0f, d / tile, 0f, gc[0], gc[1], gc[2])
        val l2 = addVertex(cx - hw, yBase + rise, cz, -1f, 0f, 0f, d / (tile * 2f), rise / tile, gc[0], gc[1], gc[2])
        addTri(l0, l1, l2)

        val r0 = addVertex(cx + hw, yBase, cz + hd, 1f, 0f, 0f, 0f, 0f, gc[0], gc[1], gc[2])
        val r1 = addVertex(cx + hw, yBase, cz - hd, 1f, 0f, 0f, d / tile, 0f, gc[0], gc[1], gc[2])
        val r2 = addVertex(cx + hw, yBase + rise, cz, 1f, 0f, 0f, d / (tile * 2f), rise / tile, gc[0], gc[1], gc[2])
        addTri(r0, r1, r2)
        return this
    }

    /**
     * Vertical textured signage quad facing any cardinal direction.
     */
    fun signQuad(
        w: Float, h: Float,
        cx: Float, cy: Float, cz: Float,
        nx: Float, nz: Float
    ): MeshBuilder {
        val rightX = nz
        val rightZ = -nx
        val hw = w * 0.5f
        val hh = h * 0.5f
        val v0 = addVertex(cx - rightX * hw, cy - hh, cz - rightZ * hw, nx, 0f, nz, 0f, 1f, 1f, 1f, 1f)
        val v1 = addVertex(cx + rightX * hw, cy - hh, cz + rightZ * hw, nx, 0f, nz, 1f, 1f, 1f, 1f, 1f)
        val v2 = addVertex(cx + rightX * hw, cy + hh, cz + rightZ * hw, nx, 0f, nz, 1f, 0f, 1f, 1f, 1f)
        val v3 = addVertex(cx - rightX * hw, cy + hh, cz - rightZ * hw, nx, 0f, nz, 0f, 0f, 1f, 1f, 1f)
        addQuad(v0, v1, v2, v3)
        return this
    }

    /**
     * Industrial stair flight with treads and dual yellow handrails.
     */
    fun stairFlight(
        start: Vec3f, end: Vec3f,
        width: Float = 0.72f,
        steps: Int = 6,
        stepRgb: Int = 0x5B6572,
        railRgb: Int = 0xE8B21C
    ): MeshBuilder {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val dz = end.z - start.z
        val hLen = hypot(dx, dz).coerceAtLeast(0.05f)
        val yaw = atan2(-dz, dx)
        val rightX = -dz / hLen * (width * 0.5f)
        val rightZ = dx / hLen * (width * 0.5f)

        // Stringer side beams
        segment(Vec3f(start.x + rightX, start.y, start.z + rightZ), Vec3f(end.x + rightX, end.y, end.z + rightZ), 0.045f, 6, stepRgb, caps = true)
        segment(Vec3f(start.x - rightX, start.y, start.z - rightZ), Vec3f(end.x - rightX, end.y, end.z - rightZ), 0.045f, 6, stepRgb, caps = true)

        // Handrails
        listOf(-1f, 1f).forEach { s ->
            val rx = rightX * s
            val rz = rightZ * s
            segment(
                Vec3f(start.x + rx, start.y + 0.85f, start.z + rz),
                Vec3f(end.x + rx, end.y + 0.85f, end.z + rz),
                0.028f, 6, railRgb, caps = true
            )
            for (k in 0..2) {
                val u = k / 2f
                val px = start.x + dx * u + rx
                val py = start.y + dy * u
                val pz = start.z + dz * u + rz
                cylinder(0.024f, 0.024f, 0.85f, px, py + 0.425f, pz, 6, railRgb, caps = false)
            }
        }

        // Individual stair treads
        val treadD = (hLen / steps).coerceAtLeast(0.2f)
        for (i in 0 until steps) {
            val u = (i + 0.5f) / steps
            box(treadD * 0.92f, 0.05f, width, start.x + dx * u, start.y + dy * u, start.z + dz * u, stepRgb, rotY = yaw)
        }
        return this
    }

    /**
     * Vertical safety ladder with optional protective hoop cage.
     */
    fun cagedLadder(
        x: Float, z: Float, angleRad: Float,
        yBottom: Float, yTop: Float,
        withCage: Boolean = true,
        rgb: Int = 0xE8B21C
    ): MeshBuilder {
        val h = yTop - yBottom
        val px = -sin(angleRad) * 0.24f
        val pz = cos(angleRad) * 0.24f
        val outX = cos(angleRad)
        val outZ = sin(angleRad)
        cylinder(0.03f, 0.03f, h, x + px, yBottom + h * 0.5f, z + pz, 6, rgb)
        cylinder(0.03f, 0.03f, h, x - px, yBottom + h * 0.5f, z - pz, 6, rgb)
        var ry = yBottom + 0.3f
        while (ry < yTop - 0.1f) {
            segment(Vec3f(x - px, ry, z - pz), Vec3f(x + px, ry, z + pz), 0.02f, 6, rgb, caps = false)
            ry += 0.34f
        }
        if (withCage && h > 2.6f) {
            var cy = yBottom + 1.8f
            while (cy < yTop + 0.25f) {
                val r = 0.38f
                val segs = 10
                for (i in 0 until segs) {
                    val a0 = angleRad - PI.toFloat() * 0.6f + (i.toFloat() / segs) * PI.toFloat() * 1.2f
                    val a1 = angleRad - PI.toFloat() * 0.6f + ((i + 1).toFloat() / segs) * PI.toFloat() * 1.2f
                    segment(
                        Vec3f(x + outX * 0.34f + cos(a0) * r, cy, z + outZ * 0.34f + sin(a0) * r),
                        Vec3f(x + outX * 0.34f + cos(a1) * r, cy, z + outZ * 0.34f + sin(a1) * r),
                        0.018f, 4, rgb, caps = false
                    )
                }
                cy += 0.85f
            }
            for (s in listOf(-1f, 0f, 1f)) {
                val a = angleRad + s * 0.9f
                val bx = x + outX * 0.34f + cos(a) * 0.38f
                val bz = z + outZ * 0.34f + sin(a) * 0.38f
                cylinder(0.016f, 0.016f, h - 1.55f, bx, yBottom + 1.8f + (h - 1.8f) * 0.5f, bz, 4, rgb, caps = false)
            }
        }
        return this
    }

    /**
     * Undulating distant hill ring enclosing the industrial valley so the horizon feels natural.
     */
    fun valleyHills(
        innerR: Float = 96f,
        outerR: Float = 265f,
        rings: Int = 10,
        sectors: Int = 64
    ): MeshBuilder {
        val base = vertexCount
        fun hFn(ang: Float, t: Float): Float {
            val env = smoothstep(0.0f, 0.62f, t) * (1f - smoothstep(0.86f, 1.0f, t) * 0.35f)
            val wave = 1.0f +
                0.55f * sin(ang * 3f + 0.6f) +
                0.36f * cos(ang * 7f - 1.2f) +
                0.24f * sin(ang * 13f + t * 2.8f) +
                0.15f * cos(ang * 21f - t * 3.5f)
            return (-0.25f) + env * (16f + wave * 12.5f)
        }
        val pts = Array(rings + 1) { Array(sectors + 1) { Vec3f() } }
        for (i in 0..rings) {
            val t = i.toFloat() / rings
            val r = innerR + (outerR - innerR) * t
            for (j in 0..sectors) {
                val u = j.toFloat() / sectors
                val ang = u * 2f * PI.toFloat()
                val x = cos(ang) * r
                val z = sin(ang) * r
                pts[i][j] = Vec3f(x, hFn(ang, t), z)
            }
        }
        val lowCol = colorHex(0x4C7338)
        val midCol = colorHex(0x3B6136)
        val peakCol = colorHex(0x527456)
        for (i in 0..rings) {
            val t = i.toFloat() / rings
            for (j in 0..sectors) {
                val p = pts[i][j]
                val pL = pts[i][if (j == 0) sectors - 1 else j - 1]
                val pR = pts[i][if (j == sectors) 1 else j + 1]
                val pD = pts[maxOf(0, i - 1)][j]
                val pU = pts[minOf(rings, i + 1)][j]
                val n = Vec3f.cross(pU - pD, pR - pL).normalized()
                val upN = if (n.y < 0f) Vec3f(-n.x, -n.y, -n.z) else n
                val elev = ((p.y) / 36f).coerceIn(0f, 1f)
                val rC: Float; val gC: Float; val bC: Float
                if (elev < 0.55f) {
                    val m = elev / 0.55f
                    rC = lowCol[0] + (midCol[0] - lowCol[0]) * m
                    gC = lowCol[1] + (midCol[1] - lowCol[1]) * m
                    bC = lowCol[2] + (midCol[2] - lowCol[2]) * m
                } else {
                    val m = (elev - 0.55f) / 0.45f
                    rC = midCol[0] + (peakCol[0] - midCol[0]) * m
                    gC = midCol[1] + (peakCol[1] - midCol[1]) * m
                    bC = midCol[2] + (peakCol[2] - midCol[2]) * m
                }
                addVertex(p.x, p.y, p.z, upN.x, upN.y, upN.z, j * 0.45f, t * 4f, rC, gC, bC)
            }
        }
        val stride = sectors + 1
        for (i in 0 until rings) {
            for (j in 0 until sectors) {
                val a = base + i * stride + j
                val b = a + stride
                addQuad(a, b, b + 1, a + 1)
            }
        }
        return this
    }

    /**
     * Vertical cloth plane subdivided for smooth sinusoidal flag waving in GLSL.
     */
    fun clothFlag(
        w: Float, h: Float,
        xStart: Float, yCenter: Float, z: Float,
        cols: Int = 14, rows: Int = 4,
        rgb: Int = 0xFFFFFF
    ): MeshBuilder {
        val c = colorHex(rgb)
        val start = vertexCount
        for (r in 0..rows) {
            val v = r.toFloat() / rows
            val y = yCenter - h * 0.5f + h * v
            for (col in 0..cols) {
                val u = col.toFloat() / cols
                val x = xStart + w * u
                addVertex(x, y, z, 0f, 0f, 1f, u, v, c[0], c[1], c[2])
            }
        }
        val stride = cols + 1
        for (r in 0 until rows) {
            for (col in 0 until cols) {
                val a = start + r * stride + col
                val b = a + stride
                addQuad(a, a + 1, b + 1, b)
            }
        }
        return this
    }

    /**
     * Overhead structural steel pipe rack frame (H-post + crossbeam + bracing).
     */
    fun pipeRackPortal(x: Float, z: Float, width: Float, height: Float, axisX: Boolean = false, rgb: Int = 0x4E5866): MeshBuilder {
        val hw = width * 0.5f
        if (axisX) {
            box(0.18f, height, 0.18f, x - hw, height * 0.5f, z, rgb)
            box(0.18f, height, 0.18f, x + hw, height * 0.5f, z, rgb)
            box(width + 0.35f, 0.18f, 0.22f, x, height, z, rgb)
            box(0.42f, 0.1f, 0.42f, x - hw, 0.05f, z, 0x353D48)
            box(0.42f, 0.1f, 0.42f, x + hw, 0.05f, z, 0x353D48)
        } else {
            box(0.18f, height, 0.18f, x, height * 0.5f, z - hw, rgb)
            box(0.18f, height, 0.18f, x, height * 0.5f, z + hw, rgb)
            box(0.22f, 0.18f, width + 0.35f, x, height, z, rgb)
            box(0.42f, 0.1f, 0.42f, x, 0.05f, z - hw, 0x353D48)
            box(0.42f, 0.1f, 0.42f, x, 0.05f, z + hw, 0x353D48)
        }
        return this
    }

    fun build(dynamic: Boolean = false): GlMesh =
        GlMesh.create(verts.toArray(), idxs.toArray(), dynamic)
}

fun headingAngle(dx: Float, dz: Float): Float = atan2(-dz, dx)
