package com.brokotha.core

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Voxa-r real 3D interface — OpenGL ES 3.0, puropuri nijer code.
 *
 * Kono model file, Lottie, video ba onno app-er asset nai. Packet,
 * sada cursor-arrow character ar gol nil Start disc — sob procedural
 * mesh (math diye banano) ar nijer lekha GLSL ES 3.00 shader:
 *  - background: pure black, glow/gradient nai
 *  - packet: silver iridescent holographic foil pouch, vertex
 *    shader-e tear strip curl, fragment-e studio reflection +
 *    thin-film iridescence + seal rib, seam-e choto nil dot
 *  - character: nijer bezier outline (tip dan dike majhkhane, bam
 *    dike chaora matha, niche duto paa, majhe concave curve)
 *    latitude ring diye inflate kora pearl shell; shudhu duto choto
 *    lomba oval kalo chokh — mukh/haat/blush/dot nai
 *  - Start: gol nil disc, vitore upore choto sada character,
 *    niche 'Start' lekha (shader stroke SDF), chap dile disc bose
 *
 * ES 3.0 na thakle purono 2D [VoxaCharacterView] fallback chole,
 * crash hoy na. Frame cap 30 fps (Vivo Y21 battery/gorom bachate).
 *
 * API purono view-er motoi: [mode] 0=packet 1=character 2=start,
 * [openProgress] packet kholar 0..1, [spinDeg], [expression].
 */
class VoxaGLView(context: Context) : FrameLayout(context) {

    var mode: Int = 0
        set(value) {
            field = value
            renderer.mode = value
            fallback?.mode = value
        }

    var openProgress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            renderer.openProgress = field
            fallback?.openProgress = field
        }

    var spinDeg: Float = 0f
        set(value) {
            field = value
            renderer.spinDeg = value
            fallback?.spinDeg = value
        }

    var expression: VoxaCharacterView.Expression = VoxaCharacterView.Expression.IDLE
        set(value) {
            field = value
            renderer.expression = value
            fallback?.expression = value
        }

    private val renderer = VoxaRenderer()
    private var glView: GLSurfaceView? = null
    private var fallback: VoxaCharacterView? = null

    /** ES 3.0 sotti cholche kina (report/QA-r jonno). */
    val usingGl: Boolean get() = glView != null

    init {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val es3 = (am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0) >= 0x30000
        if (es3) {
            glView = GLSurfaceView(context).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                isClickable = false
                isFocusable = false
            }
            addView(glView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else {
            fallback = VoxaCharacterView(context).apply {
                isClickable = false
                isFocusable = false
            }
            addView(fallback, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        renderer.pressedProvider = { isPressed }
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        renderer.pressed = pressed
    }

    /** Activity onResume theke dak dite hoy. */
    fun onResume() {
        glView?.onResume()
    }

    /** Activity onPause theke dak dite hoy. */
    fun onPause() {
        glView?.onPause()
    }

    override fun onDetachedFromWindow() {
        glView?.onPause()
        super.onDetachedFromWindow()
    }
}

/** Ekta procedural mesh: interleaved pos3+normal3+uv2, 16-bit index. */
private class GlMesh(vertices: FloatArray, indices: ShortArray) {
    private var vao = 0
    private var vbo = 0
    private var ebo = 0
    private val indexCount = indices.size
    private val vertexData: FloatBuffer = ByteBuffer
        .allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder())
        .asFloatBuffer().apply { put(vertices); position(0) }
    private val indexData: ShortBuffer = ByteBuffer
        .allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder())
        .asShortBuffer().apply { put(indices); position(0) }
    val triangleCount: Int get() = indexCount / 3

    fun upload() {
        val ids = IntArray(3)
        GLES30.glGenVertexArrays(1, ids, 0)
        GLES30.glGenBuffers(1, ids, 1)
        GLES30.glGenBuffers(1, ids, 2)
        vao = ids[0]; vbo = ids[1]; ebo = ids[2]
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER, vertexData.capacity() * 4,
            vertexData, GLES30.GL_STATIC_DRAW,
        )
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
        GLES30.glBufferData(
            GLES30.GL_ELEMENT_ARRAY_BUFFER, indexData.capacity() * 2,
            indexData, GLES30.GL_STATIC_DRAW,
        )
        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(
            GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0,
        )
        GLES30.glBindVertexArray(0)
    }
}

/** Mesh bananor helper — sob math, kono file na. */
private object MeshFactory {

    /** Crease: cx, cy, dirX, dirY, amplitude, width. */
    private val CREASES = arrayOf(
        floatArrayOf(-0.85f, 0.65f, 0.8f, -0.6f, 0.025f, 0.090f),
        floatArrayOf(0.85f, 0.62f, -0.75f, -0.65f, -0.027f, 0.081f),
        floatArrayOf(-0.88f, -0.8f, 0.85f, 0.5f, -0.023f, 0.090f),
        floatArrayOf(0.88f, -0.82f, -0.8f, 0.55f, 0.026f, 0.076f),
        floatArrayOf(-0.2f, 0.7f, 0.35f, -1f, 0.018f, 0.063f),
        floatArrayOf(0.3f, -0.9f, -0.3f, 1f, -0.020f, 0.068f),
        floatArrayOf(-0.9f, 0.05f, 1f, 0.18f, 0.017f, 0.072f),
        floatArrayOf(0.9f, 0.1f, -1f, -0.12f, -0.018f, 0.072f),
        floatArrayOf(0.05f, 0.72f, -0.55f, -0.85f, 0.022f, 0.059f),
    )

    private class Builder {
        val verts = ArrayList<Float>()
        val idx = ArrayList<Short>()
        fun vertex(p: FloatArray, n: FloatArray, u: Float, v: Float): Int {
            verts.add(p[0]); verts.add(p[1]); verts.add(p[2])
            verts.add(n[0]); verts.add(n[1]); verts.add(n[2])
            verts.add(u); verts.add(v)
            return verts.size / 8 - 1
        }
        fun tri(a: Int, b: Int, c: Int) {
            idx.add(a.toShort()); idx.add(b.toShort()); idx.add(c.toShort())
        }
        fun build() = GlMesh(verts.toFloatArray(), idx.toShortArray())
    }

    private fun sub(a: FloatArray, b: FloatArray) =
        floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])

    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )

    private fun norm(a: FloatArray): FloatArray {
        val len = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).coerceAtLeast(1e-6f)
        return floatArrayOf(a[0] / len, a[1] / len, a[2] / len)
    }

    /**
     * Grid sheet: fn(u,v) -> position, u,v 0..1. Normal central
     * difference diye asol surface thekei hisab hoy, tai fold/puff-e
     * alo thikmoto sore. flip=true hole winding ulto (pichoner sheet).
     */
    private fun grid(
        b: Builder, nx: Int, ny: Int, flip: Boolean,
        fn: (Float, Float) -> FloatArray,
    ) {
        val base = b.verts.size / 8
        val eps = 0.004f
        for (j in 0..ny) {
            for (i in 0..nx) {
                val u = i.toFloat() / nx
                val v = j.toFloat() / ny
                val p = fn(u, v)
                val pu = sub(
                    fn(min(1f, u + eps), v), fn(max(0f, u - eps), v),
                )
                val pv = sub(
                    fn(u, min(1f, v + eps)), fn(u, max(0f, v - eps)),
                )
                var n = norm(cross(pu, pv))
                if (flip) n = floatArrayOf(-n[0], -n[1], -n[2])
                b.vertex(p, n, u * 2f - 1f, v * 2f - 1f)
            }
        }
        for (j in 0 until ny) {
            for (i in 0 until nx) {
                val a = base + j * (nx + 1) + i
                val c = a + nx + 1
                if (!flip) {
                    b.tri(a, a + 1, c); b.tri(a + 1, c + 1, c)
                } else {
                    b.tri(a, c, a + 1); b.tri(a + 1, c, c + 1)
                }
            }
        }
    }

    /**
     * Foil packet body ba tear strip. Pray square sheet: x -0.92..0.92,
     * body y -0.92..0.72, strip y 0.72..0.92 (mot uchchotar ~11%).
     * Puff ellipsoid dome + fold sine + seal-e
     * flat; front/back 2 sheet, kinara weld-e mile jay.
     */
    fun pouch(strip: Boolean): GlMesh {
        val b = Builder()
        val y0 = if (strip) 0.72f else -0.92f
        val y1 = if (strip) 0.92f else 0.72f
        val nx = 144
        val ny = if (strip) 18 else 128
        for (side in intArrayOf(1, -1)) {
            grid(b, nx, ny, flip = side < 0) { u, v ->
                val x = -0.92f + u * 1.84f
                var y = y0 + v * (y1 - y0)
                // Seam line-e halka jagged — chhera kinara soja na.
                if (!strip && v > 0.985f) {
                    y += 0.006f * sin(x * 23f) + 0.004f * sin(x * 57f + 1.7f)
                }
                if (strip && v < 0.015f) {
                    y += 0.006f * sin(x * 23f) + 0.004f * sin(x * 57f + 1.7f)
                }
                val ex = (1f - (x / 0.92f).pow(2)).coerceAtLeast(0f)
                // Pasher weld-e flat jayga: kinara theke 0.14 vitore puff 0.
                val edgeX = ((0.92f - abs(x)) / 0.14f).coerceIn(0f, 1f)
                val eyTop = ((0.72f - y) / 0.5f).coerceIn(0f, 1f)
                val eyBot = ((y + 0.92f) / 0.45f).coerceIn(0f, 1f)
                val seal = min(eyTop, eyBot)
                // Puff 0.28/pashe -> depth/width ~0.30, beshi fola na.
                val sealS = seal * seal * (3f - 2f * seal)
                val puff = 0.28f * sqrt(ex) * edgeX.pow(0.7f) * sealS
                // 9ta hate-bosano crease (nijer position/amplitude):
                // weld/kona theke bhetore dhoka soru bhanj, majhkhane
                // pray mosrin — quilt dheu na, chapa packet.
                var crease = 0f
                for (c in CREASES) {
                    val d = abs((x - c[0]) * c[3] - (y - c[1]) * c[2]) /
                        sqrt(c[2] * c[2] + c[3] * c[3])
                    val along = (x - c[0]) * c[2] + (y - c[1]) * c[3]
                    crease += c[4] * kotlin.math.exp(-(d * d) / (c[5] * c[5])) *
                        (1f - abs(along) / 1.1f).coerceIn(0f, 1f)
                }
                val folds = (0.008f * sin(x * 7.3f + y * 2.1f) + crease) * seal
                val warp = 0.03f * x * y + 0.012f * sin(y * 3.1f)
                floatArrayOf(
                    x * (1f - 0.02f * (1f - y * y)),
                    y,
                    warp + side * (puff + folds + 0.004f),
                )
            }
        }
        return b.build()
    }

    /**
     * Sada character: cursor/play-arrow silhouette. Nijer bezier
     * outline — tip dan dike majhkhane (0.98, 0.04), bam dike chaora
     * gol matha, niche duto paa, paa-er majhe concave curve.
     *
     * Inflate technique: outline-ke latitude ring-e ring-e centroid-er
     * dike shrink kore samne/pichone dome banano hoy (pillow shell).
     * scale = sin(theta)^0.62 dile mukh flat-ish plump thake, kinara
     * gol hoye ghure jay. Normal ellipsoid-approx diye smooth, tai
     * pole-e (mukher majhkhane) shading artifact hoy na.
     */
    fun character(): GlMesh {
        // Cubic bezier segment: p0, c1, c2, p1 — ghori-r kata ulto dike
        // tip theke suru kore abar tip-e sesh.
        val seg = arrayOf(
            // Tip -> upor kinara -> chaora mathar upor-bam
            floatArrayOf(0.95f, 0.10f, 0.42f, 0.55f, -0.02f, 0.84f, -0.50f, 0.82f),
            // Mathar gol bam kinara
            floatArrayOf(-0.50f, 0.82f, -0.80f, 0.80f, -0.86f, 0.52f, -0.82f, 0.16f),
            // Bam kinara soja neme ekta niche point-e (paa duto na)
            floatArrayOf(-0.82f, 0.16f, -0.80f, -0.22f, -0.62f, -0.62f, -0.40f, -0.86f),
            floatArrayOf(-0.40f, -0.86f, -0.30f, -0.94f, -0.16f, -0.90f, -0.08f, -0.72f),
            // Concave underside uthe tip-er dike
            floatArrayOf(-0.08f, -0.72f, 0.02f, -0.50f, 0.10f, -0.34f, 0.24f, -0.26f),
            floatArrayOf(0.24f, -0.26f, 0.48f, -0.14f, 0.78f, -0.02f, 0.95f, 0.10f),
        )
        val perSeg = 24
        val outline = ArrayList<FloatArray>()
        for (s in seg) {
            for (i in 0 until perSeg) {
                val t = i.toFloat() / perSeg
                val mt = 1f - t
                val a = mt * mt * mt
                val bq = 3f * mt * mt * t
                val c = 3f * mt * t * t
                val d = t * t * t
                outline.add(
                    floatArrayOf(
                        a * s[0] + bq * s[2] + c * s[4] + d * s[6],
                        a * s[1] + bq * s[3] + c * s[5] + d * s[7],
                    ),
                )
            }
        }
        val n = outline.size
        val cx = -0.02f
        val cy = 0.02f
        val depth = 0.49f // depth/width ~0.54, chapta balish
        val rings = 40
        val b = Builder()
        for (j in 0..rings) {
            val theta = j.toFloat() / rings * PI.toFloat()
            val shrink = sin(theta).pow(0.62f)
            val z = depth * cos(theta)
            for (i in 0..n) {
                val o = outline[i % n]
                val x = cx + (o[0] - cx) * shrink
                val y = cy + (o[1] - cy) * shrink
                // Ellipsoid-approx normal: mukhe +z, kinara-y baire.
                val normal = norm(
                    floatArrayOf((x - cx) * 0.55f, (y - cy) * 0.65f, z * 2.2f),
                )
                b.vertex(floatArrayOf(x, y, z), normal, o[0], o[1])
            }
        }
        for (j in 0 until rings) {
            for (i in 0 until n) {
                val a = j * (n + 1) + i
                val c = a + n + 1
                b.tri(a, c, a + 1)
                b.tri(a + 1, c, c + 1)
            }
        }
        return b.build()
    }

    /** Ellipsoid (chokh ar seam dot — scale diye). */
    fun ellipsoid(): GlMesh {
        val b = Builder()
        grid(b, 36, 24, flip = false) { u, v ->
            val lon = u * 2f * PI.toFloat()
            val lat = (v - 0.5f) * PI.toFloat()
            floatArrayOf(
                sin(lon) * cos(lat), sin(lat), cos(lon) * cos(lat),
            )
        }
        return b.build()
    }

    /**
     * Start disc: camera-r dike mukh kora gol nil circle — lomba puck
     * na. Profile (radius, z) Z-axis borabor lathe: samne halka dome,
     * gol kinara ghure pichone bondho.
     */
    fun startDisc(): GlMesh {
        val b = Builder()
        val profile = arrayOf(
            floatArrayOf(0.001f, 0.20f), floatArrayOf(0.55f, 0.19f),
            floatArrayOf(0.82f, 0.15f), floatArrayOf(0.95f, 0.06f),
            floatArrayOf(1.00f, -0.05f), floatArrayOf(0.96f, -0.16f),
            floatArrayOf(0.60f, -0.20f), floatArrayOf(0.001f, -0.20f),
        )
        grid(b, 72, profile.size - 1, flip = false) { u, v ->
            val lon = u * 2f * PI.toFloat()
            val f = v * (profile.size - 1)
            val i = min(profile.size - 2, f.toInt())
            val t = f - i
            val r = profile[i][0] + (profile[i + 1][0] - profile[i][0]) * t
            val z = profile[i][1] + (profile[i + 1][1] - profile[i][1]) * t
            floatArrayOf(sin(lon) * r, cos(lon) * r, z)
        }
        return b.build()
    }

    /** Flat ring (pulse ring / orbit ring). */
    fun ring(): GlMesh {
        val b = Builder()
        grid(b, 72, 4, flip = false) { u, v ->
            val lon = u * 2f * PI.toFloat()
            val r = 0.92f + v * 0.16f
            floatArrayOf(sin(lon) * r, cos(lon) * r, 0f)
        }
        return b.build()
    }
}

/**
 * Renderer: ekta lit program (part uniform diye material bodlay),
 * ekta quad program (pure black background / 'Start' lekha).
 * Draw call proti frame 20-er niche.
 */
private class VoxaRenderer : GLSurfaceView.Renderer {

    @Volatile var mode: Int = 0
    @Volatile var openProgress: Float = 0f
    @Volatile var spinDeg: Float = 0f
    @Volatile var expression: VoxaCharacterView.Expression =
        VoxaCharacterView.Expression.IDLE
    @Volatile var pressed: Boolean = false
    var pressedProvider: () -> Boolean = { false }

    private var litProgram = 0
    private var quadProgram = 0
    private var width = 1
    private var visW = 1f
    private var visH = 2f
    private var height = 1
    private var startMs = 0L
    private var lastFrameMs = 0L

    private lateinit var pouchBody: GlMesh
    private lateinit var pouchStrip: GlMesh
    private lateinit var characterMesh: GlMesh
    private lateinit var ellipsoidMesh: GlMesh
    private lateinit var discMesh: GlMesh
    private lateinit var ringMesh: GlMesh

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val tmp = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        litProgram = buildProgram(LIT_VERTEX, LIT_FRAGMENT)
        quadProgram = buildProgram(QUAD_VERTEX, QUAD_FRAGMENT)
        pouchBody = MeshFactory.pouch(strip = false).apply { upload() }
        pouchStrip = MeshFactory.pouch(strip = true).apply { upload() }
        characterMesh = MeshFactory.character().apply { upload() }
        ellipsoidMesh = MeshFactory.ellipsoid().apply { upload() }
        discMesh = MeshFactory.startDisc().apply { upload() }
        ringMesh = MeshFactory.ring().apply { upload() }
        startMs = SystemClock.elapsedRealtime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w)
        height = max(1, h)
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(proj, 0, 16f, aspect, 0.1f, 30f)
        visH = 2f * 7f * kotlin.math.tan(Math.toRadians(8.0)).toFloat()
        visW = visH * aspect
        Matrix.setLookAtM(view, 0, 0f, 0.05f, 7f, 0f, 0f, 0f, 0f, 1f, 0f)
    }

    override fun onDrawFrame(gl: GL10?) {
        // 30 fps cap — entry phone-e gorom/battery bachay.
        val now = SystemClock.elapsedRealtime()
        val since = now - lastFrameMs
        if (lastFrameMs > 0 && since < 33) {
            try {
                Thread.sleep(33 - since)
            } catch (_: InterruptedException) {
            }
        }
        lastFrameMs = SystemClock.elapsedRealtime()
        val t = (lastFrameMs - startMs) / 1000f

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        drawBackground(t)
        when (mode) {
            0 -> drawPacketScene(t)
            2 -> drawStartScene(t)
            else -> drawCharacterScene(t, scale = 0.40f * visW / 1.82f, cy = visH * (0.5f - 0.351f))
        }
    }

    // ---------- Scene ----------

    /** Mejhe: chapta thanda alo pool + durotto onujayi contact shadow. */
    /** Packet diameter = min(0.74W, 0.53H) — reference formula. */
    private val unit: Float get() = min(0.74f * visW, 0.53f * visH) / 1.84f

    private fun drawFloor(t: Float, cx: Float, supportY: Float, halfWidth: Float) {
        val floorY = -0.38f * visH // floor line screen-er 88% uchchotay
        drawQuad(
            0f, floorY, -0.25f, visW * 0.27f, visH * 0.021f,
            QUAD_GLOW, 0.85f, t,
        )
        val gap = max(0f, supportY - floorY)
        val contact = 1f / (1f + 2.8f * gap / max(halfWidth, 0.2f))
        val shadowW = halfWidth * (1.55f - 0.45f * contact)
        drawQuad(
            cx, floorY + 0.015f, -0.2f, shadowW * 0.5f, visH * 0.012f,
            QUAD_SHADOW, 0.62f * contact, t,
        )
    }

    private fun drawPacketScene(t: Float) {
        val tear = openProgress
        val u = unit
        val bob = sin(t * 1.7f) * 0.035f * u
        // Packet centre screen-er 51% uchchotay, charpashe kalo faka.
        val cy = visH * (0.5f - 0.51f)
        drawFloor(t, 0f, cy - 0.92f * u + bob, 0.92f * u)
        // Rest pose yaw -21.8 pitch +5.2 roll -2.8 (soja front na);
        // tear suru hole square-up hoye soja hoy.
        val sq = (tear * 4f).coerceIn(0f, 1f)
        identity()
        translate(0f, cy + bob, 0f)
        rotate(-21.8f * (1f - sq) + sin(t * 0.9f) * 3f * (1f - tear), 0f, 1f, 0f)
        rotate(5.2f * (1f - sq), 1f, 0f, 0f)
        rotate(-2.8f * (1f - sq), 0f, 0f, 1f)
        scale(u, u, u)
        drawLit(pouchBody, PART_FOIL, tear, t, squash = 1f)
        drawLit(pouchStrip, PART_STRIP, tear, t, squash = 1f)

        // Nil tear dot — seam borabor sore, pulse kore.
        if (tear < 0.98f) {
            val tipX = (-0.92f + tear * 1.84f) * u
            val pulse = (0.045f + 0.008f * sin(t * 4.4f)) * u
            identity()
            translate(tipX, cy + 0.72f * u + bob, 0.42f * u)
            scale(pulse, pulse, pulse)
            drawLit(ellipsoidMesh, PART_BLUE, 0f, t, squash = 1f)
        }
        // Character beriye ashe tear-er sesh dike, spring overshoot shoho.
        if (tear > 0.72f) {
            val p = ((tear - 0.72f) / 0.28f).coerceIn(0f, 1f)
            val sc = easeOutBack(p) * 0.80f * u
            if (sc > 0.02f) {
                drawCharacter(
                    t, cx = 0f, cy = cy + (-0.50f + p * 0.58f) * u + bob,
                    scale = sc, spin = 0f,
                )
            }
        }
    }

    private fun drawCharacterScene(t: Float, scale: Float, cy: Float) {
        drawFloor(t, 0f, cy - 0.88f * scale, 0.80f * scale)
        drawCharacter(t, cx = 0f, cy = cy, scale = scale, spin = spinDeg)
    }

    private fun drawStartScene(t: Float) {
        val isDown = pressed || pressedProvider()
        val press = if (isDown) 0.04f else 0f
        // Disc diameter screen width-er 44.2%, centre 49.3% uchchotay.
        val discY = visH * (0.5f - 0.493f)
        val discR = 0.442f * visW / 2f * (1f - press)
        val ringPhase = (t % 2.2f) / 2.2f
        val ringScale = discR * (0.98f + ringPhase * 0.38f)
        identity()
        translate(0f, discY, -0.12f)
        scale(ringScale, ringScale, 1f)
        drawLit(ringMesh, PART_RING, ringPhase, t, squash = 1f)
        identity()
        translate(0f, discY, 0f)
        scale(discR, discR, 1f)
        drawLit(discMesh, PART_BLUE, 0f, t, squash = 1f)
        val bob = sin(t * 2.1f) * 0.02f
        drawCharacter(
            t, cx = 0f, cy = discY + discR * 0.36f + bob,
            scale = discR * 0.42f, spin = spinDeg, cz = 0.22f,
        )
        drawQuad(
            0f, discY - discR * 0.55f, 0.24f, discR * 0.42f, discR * 0.16f,
            QUAD_TEXT, 1f, t,
        )
    }

    /** Character + shudhu duto choto lomba oval kalo chokh. */
    private fun drawCharacter(
        t: Float, cx: Float, cy: Float, scale: Float, spin: Float,
        cz: Float = 0f,
    ) {
        // Breathe period ~2.66s, amplitude halka; haat nai, busy motion na.
        val breathe = 1f + 0.016f * sin(t * 2.36f)
        val swayX = 0.012f * sin(t * 1.58f) * scale
        val bobY = 0.014f * sin(t * 2.36f + 0.6f) * scale
        val blink = blinkAmount(t)
        val gazeX = when (expression) {
            VoxaCharacterView.Expression.THINKING -> 0.03f
            else -> 0.02f * sin(t * 0.55f)
        }
        val gazeY = when (expression) {
            VoxaCharacterView.Expression.THINKING -> 0.03f
            VoxaCharacterView.Expression.SLEEPY -> -0.02f
            else -> 0.012f * sin(t * 0.8f + 1f)
        }
        val eyeOpen = when (expression) {
            VoxaCharacterView.Expression.HAPPY -> 0.18f
            VoxaCharacterView.Expression.SLEEPY -> 0.12f
            else -> 1f - blink * 0.92f
        }

        // Shorir — cursor-arrow pearl shell, tip dan dike.
        identity()
        translate(cx + swayX, cy + bobY, cz)
        rotate(spin + sin(t * 1.19f) * 4f, 0f, 1f, 0f)
        rotate(sin(t * 1.88f) * 2.2f, 0f, 0f, 1f)
        scale(scale, scale, scale)
        drawLit(characterMesh, PART_PEARL, 0f, t, squash = breathe)

        // Chokh (2ta): chaora mathar dike, choto lomba oval, kalo.
        // Mukh, haat, blush, nil dot — kichui nai.
        val faceZ = 0.50f * scale
        for (eyeLocalX in floatArrayOf(-0.34f, 0.02f)) {
            identity()
            val eyeX = (eyeLocalX + gazeX) * scale
            translate(
                cx + swayX + orbitX(eyeX, faceZ, spin),
                cy + bobY + (0.15f + gazeY) * scale,
                cz + orbitZ(eyeX, faceZ, spin),
            )
            rotate(spin, 0f, 1f, 0f)
            scale(
                0.085f * scale,
                0.135f * scale * max(0.08f, eyeOpen),
                0.05f * scale,
            )
            drawLit(ellipsoidMesh, PART_EYE, 0f, t, squash = 1f)
        }
    }

    /** Spin-er sathe mukher ongsho ghore — chokh shorir chhere jay na. */
    private fun orbitX(x: Float, z: Float, spin: Float): Float {
        val r = Math.toRadians(spin.toDouble())
        return (x * cos(r) + z * sin(r)).toFloat()
    }

    private fun orbitZ(x: Float, z: Float, spin: Float): Float {
        val r = Math.toRadians(spin.toDouble())
        return (-x * sin(r) + z * cos(r)).toFloat()
    }

    private fun blinkAmount(t: Float): Float {
        // 12.3s beat-e 4ta blink (ekta double), ~0.33/s — metronome na.
        // Close ~65ms druto, open ~125ms aste, smoothstep easing.
        val cycle = t % 12.3f
        fun smooth(x: Float): Float {
            val c = x.coerceIn(0f, 1f)
            return c * c * (3f - 2f * c)
        }
        fun pulse(at: Float): Float {
            val d = cycle - at
            return when {
                d in -0.065f..0f -> smooth((d + 0.065f) / 0.065f)
                d in 0f..0.125f -> 1f - smooth(d / 0.125f)
                else -> 0f
            }
        }
        return max(
            max(pulse(1.02f), pulse(4.64f)),
            max(pulse(8.76f), pulse(9.06f)),
        )
    }

    private fun easeOutBack(p: Float): Float {
        val c = 1.70158f
        val q = p - 1f
        return 1f + (c + 1f) * q * q * q + c * q * q
    }

    // ---------- Draw helper ----------

    private fun identity() = Matrix.setIdentityM(model, 0)
    private fun translate(x: Float, y: Float, z: Float) =
        Matrix.translateM(model, 0, x, y, z)
    private fun rotate(deg: Float, x: Float, y: Float, z: Float) =
        Matrix.rotateM(model, 0, deg, x, y, z)
    private fun scale(x: Float, y: Float, z: Float) =
        Matrix.scaleM(model, 0, x, y, z)

    private fun drawLit(mesh: GlMesh, part: Int, tear: Float, t: Float, squash: Float) {
        GLES30.glUseProgram(litProgram)
        Matrix.multiplyMM(tmp, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)
        GLES30.glUniformMatrix4fv(loc(litProgram, "uMVP"), 1, false, mvp, 0)
        GLES30.glUniformMatrix4fv(loc(litProgram, "uModel"), 1, false, model, 0)
        GLES30.glUniform1i(loc(litProgram, "uPart"), part)
        GLES30.glUniform1f(loc(litProgram, "uTear"), tear)
        GLES30.glUniform1f(loc(litProgram, "uTime"), t)
        GLES30.glUniform1f(loc(litProgram, "uSquash"), squash)
        if (part == PART_RING) {
            GLES30.glDepthMask(false)
            mesh.draw()
            GLES30.glDepthMask(true)
        } else {
            mesh.draw()
        }
    }

    private fun drawBackground(t: Float) {
        GLES30.glUseProgram(quadProgram)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glUniform4f(loc(quadProgram, "uRect"), 0f, 0f, 1f, 1f)
        GLES30.glUniform1i(loc(quadProgram, "uKind"), QUAD_BG)
        GLES30.glUniform1f(loc(quadProgram, "uAlpha"), 1f)
        GLES30.glUniform1f(loc(quadProgram, "uTime"), t)
        GLES30.glUniform1f(loc(quadProgram, "uAspect"), width.toFloat() / height)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun drawQuad(
        cx: Float, cy: Float, z: Float, sx: Float, sy: Float,
        kind: Int, alpha: Float, t: Float,
    ) {
        // World position-ke NDC-te project kore quad bosano hoy.
        val p = floatArrayOf(cx, cy, z, 1f)
        val vp = FloatArray(16)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val clip = FloatArray(4)
        Matrix.multiplyMV(clip, 0, vp, 0, p, 0)
        if (clip[3] <= 0f) return
        val ndcX = clip[0] / clip[3]
        val ndcY = clip[1] / clip[3]
        val scaleX = sx * proj[0] / clip[3]
        val scaleY = sy * proj[5] / clip[3]
        GLES30.glUseProgram(quadProgram)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUniform4f(loc(quadProgram, "uRect"), ndcX, ndcY, scaleX, scaleY)
        GLES30.glUniform1i(loc(quadProgram, "uKind"), kind)
        GLES30.glUniform1f(loc(quadProgram, "uAlpha"), alpha)
        GLES30.glUniform1f(loc(quadProgram, "uTime"), t)
        GLES30.glUniform1f(loc(quadProgram, "uAspect"), width.toFloat() / height)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private val locCache = HashMap<String, Int>()
    private fun loc(program: Int, name: String): Int {
        val key = "$program:$name"
        return locCache.getOrPut(key) {
            GLES30.glGetUniformLocation(program, name)
        }
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        fun compile(type: Int, src: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, src)
            GLES30.glCompileShader(shader)
            val status = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES30.glGetShaderInfoLog(shader)
                GLES30.glDeleteShader(shader)
                throw IllegalStateException("Voxa shader compile fail: $log")
            }
            return shader
        }
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            throw IllegalStateException(
                "Voxa shader link fail: ${GLES30.glGetProgramInfoLog(program)}",
            )
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return program
    }

    private companion object {
        const val PART_FOIL = 0
        const val PART_STRIP = 1
        const val PART_PEARL = 2
        const val PART_BLUE = 3
        const val PART_EYE = 4
        const val PART_RING = 6

        const val QUAD_BG = 0
        const val QUAD_GLOW = 1
        const val QUAD_SHADOW = 2
        const val QUAD_TEXT = 3

        val LIT_VERTEX = """
            #version 300 es
            precision highp float;
            precision highp int;
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform int uPart;
            uniform float uTear;
            uniform float uTime;
            uniform float uSquash;
            out vec3 vNormal;
            out vec3 vWorld;
            out vec2 vUv;
            out float vFacing;

            void main() {
                vec3 p = aPos;
                vec3 n = aNormal;
                if (uPart == 0 || uPart == 1) {
                    // Tear: tip baam theke daane jay, freed ongsho curl kore.
                    float tip = mix(-0.98, 0.98, uTear);
                    float freed = 1.0 - smoothstep(tip - 0.25, tip + 0.10, p.x);
                    if (uPart == 1) {
                        // Strip hinge (y=0.72) borabor ulto dike ghore.
                        float ang = freed * (0.9 + uTear * 0.9);
                        float dy = p.y - 0.72;
                        float c = cos(ang);
                        float s = sin(ang);
                        p.y = 0.72 + dy * c - p.z * s;
                        p.z = dy * s + p.z * c + freed * 0.22;
                        p.x -= freed * uTear * 0.15;
                        p.y += freed * uTear * 0.35;
                        n = vec3(n.x, n.y * c - n.z * s, n.y * s + n.z * c);
                    } else {
                        // Body-r mukh khule: lip niche + baire sore.
                        float lip = smoothstep(0.25, 0.72, p.y) * freed;
                        p.y -= lip * 0.10 * uTear;
                        p.z += lip * 0.20 * uTear * sign(aPos.z + 0.001);
                        p.x *= 1.0 - lip * 0.05 * uTear;
                    }
                }
                if (uPart == 2) {
                    // Squash-and-stretch, volume rokkha kore.
                    p.y *= uSquash;
                    p.x /= sqrt(max(uSquash, 0.5));
                }
                vec4 world = uModel * vec4(p, 1.0);
                vWorld = world.xyz;
                vNormal = normalize(mat3(uModel) * n);
                vUv = aUv;
                vFacing = normalize(vec3(0.0, 0.0, 7.0) - world.xyz).z;
                gl_Position = uMVP * vec4(p, 1.0);
            }
        """.trimIndent()

        val LIT_FRAGMENT = """
            #version 300 es
            precision highp float;
            precision highp int;
            uniform int uPart;
            uniform float uTear;
            uniform float uTime;
            in vec3 vNormal;
            in vec3 vWorld;
            in vec2 vUv;
            in float vFacing;
            out vec4 fragColor;

            float band(float x, float w, float f) {
                return 1.0 - smoothstep(w, w + f, abs(x));
            }
            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
            }
            // Procedural studio: softbox strip + dark flag, cubemap charai.
            vec3 studio(vec3 r) {
                // Kalo ghorer photo-studio: niche ondhokar wall, upore
                // halka gradient, tar upor soru softbox strip + kalo flag.
                float base = 0.15 + 0.30 * smoothstep(-0.7, 0.9, r.y)
                    + 0.05 * r.z;
                float strips =
                    band(r.x * 0.85 + r.y * 0.40 - 0.34, 0.028, 0.07) * 0.58 +
                    band(r.x * 0.55 - r.y * 0.75 + 0.52, 0.016, 0.05) * 0.46 +
                    band(r.y - 0.58, 0.012, 0.045) * 0.62 +
                    band(r.x * 0.95 - r.y * 0.25 + 0.62, 0.035, 0.09) * 0.36 +
                    band(r.x * 0.30 + r.y * 0.90 - 0.78, 0.020, 0.06)
                        * 0.42 * smoothstep(-0.2, 0.5, r.z);
                float flags =
                    band(r.x + 0.18, 0.09, 0.07) * 0.30 +
                    band(r.y + 0.42, 0.12, 0.09) * 0.28 +
                    band(r.x * 0.7 + r.y * 0.7 + 0.55, 0.07, 0.06) * 0.24;
                float v = clamp(base + strips - flags, 0.04, 1.15);
                return vec3(v * 0.97, v * 0.99, v * 1.04);
            }
            vec3 lit(vec3 base, float shininess, float specStrength) {
                vec3 n = normalize(vNormal);
                if (!gl_FrontFacing) n = -n;
                vec3 viewDir = normalize(vec3(0.0, 0.05, 7.0) - vWorld);
                vec3 keyDir = normalize(vec3(-0.45, 0.85, 0.75));
                vec3 rimDir = normalize(vec3(0.65, 0.25, -0.55));
                float diff = max(dot(n, keyDir), 0.0);
                float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0);
                vec3 halfDir = normalize(keyDir + viewDir);
                float spec = pow(max(dot(n, halfDir), 0.0), shininess)
                    * specStrength;
                float rimLight = max(dot(n, rimDir), 0.0) * 0.25;
                vec3 col = base * (0.34 + 0.78 * diff + rimLight)
                    + vec3(spec)
                    + vec3(0.9) * rim * 0.12;
                return col;
            }
            void main() {
                vec3 n = normalize(vNormal);
                vec3 viewDir = normalize(vec3(0.0, 0.05, 7.0) - vWorld);
                float facing = max(dot(n, viewDir), 0.0);
                vec3 col;
                float alpha = 1.0;
                if (uPart == 0 || uPart == 1) {
                    if (!gl_FrontFacing) {
                        col = vec3(0.16, 0.17, 0.20)
                            + vec3(0.05) * (0.5 + 0.5 * vUv.y);
                    } else {
                        // Seal mask: kinara theke durotto (uv space).
                        float sealDist = min(
                            1.0 - abs(vUv.x),
                            min(vUv.y + 1.0, 1.0 - vUv.y) * 0.8);
                        float seal = 1.0 - smoothstep(0.02, 0.16, sealDist);
                        // Weld rib kinara borabor, reflection-keo soray.
                        float ribPhase = sealDist * 300.0;
                        float ribFade = clamp(1.2 - fwidth(ribPhase), 0.0, 1.0);
                        vec3 rn = normalize(n + vec3(
                            sin(ribPhase) * 0.035,
                            cos(ribPhase) * 0.035, 0.0) * seal * ribFade);
                        vec3 refl = reflect(-viewDir, rn);
                        // Silver control-e: blow-out na, rong boshar
                        // mid-tone thake.
                        vec3 silver = vec3(0.30) + 0.50 * studio(refl);
                        // Thin-film: sqrt optical path, signed cosine —
                        // rong channel jog-o kore, biyog-o kore.
                        float thick = 1.0 + 0.04 * sin(vUv.x * 7.0 + vUv.y * 5.0)
                            + 0.03 * sin(vUv.x * 13.0 - vUv.y * 9.0);
                        float path = thick
                            * sqrt(max(2.18 - (1.0 - facing * facing), 0.4));
                        vec3 film = cos(6.2831 * (path * vec3(0.83, 1.0, 1.17)
                            + vec3(0.0, 0.33, 0.67)));
                        // Ditiyo spectrum reflection dik diye sore —
                        // packet ghurale rong fold-er upor bhese jay.
                        vec3 drift = cos(6.2831 * (refl.x * 0.9 + refl.y * 0.6
                            + vec3(0.0, 0.33, 0.67)));
                        // Jor kom, soru path-band-e peak, ujjol jaygay
                        // rong bondho — highlight sada-i thake.
                        float pd = (path - 1.42) / 0.17;
                        float bandPeak = exp(-pd * pd);
                        float hueStrength = (0.04 + 0.05 * bandPeak)
                            * (1.0 - smoothstep(0.70, 0.92, silver.g))
                            * (1.0 - seal * 0.55);
                        col = silver + film * hueStrength
                            + drift * hueStrength * 0.15;
                        // Grazing rim-e halka nil fresnel.
                        col += vec3(0.05, 0.08, 0.16)
                            * pow(1.0 - facing, 3.0);
                        col += sin(ribPhase) * 0.045 * seal * ribFade;
                        col = mix(col, vec3(0.62, 0.64, 0.70), seal * 0.35);
                        // Perforation dash seam-ei (body-r uporer kinara),
                        // chhera ongsho-te dash nai.
                        if (uPart == 0) {
                            float tipX = mix(-0.98, 0.98, uTear);
                            float dashBand = band(vUv.y - 0.965, 0.010, 0.010);
                            float dash = step(0.40, fract(vUv.x * 6.5));
                            float uncut = step(tipX, vUv.x * 0.92);
                            col *= 1.0 - dashBand * dash * uncut * 0.35;
                        }
                        col += (hash(vUv * 317.0) - 0.5) * 0.018;
                        col = clamp(col, 0.03, 1.0);
                    }
                } else if (uPart == 2) {
                    // Pearl: chhaya nil-dhusor, alo-te pray-sada —
                    // diffuse multiply na, gradient mix.
                    vec3 pn = gl_FrontFacing ? n : -n;
                    float pFacing = max(dot(pn, viewDir), 0.0);
                    vec3 keyDir = normalize(vec3(-0.50, 0.72, 0.62));
                    float diff = max(dot(pn, keyDir), 0.0);
                    float mixAmt = clamp(
                        0.58 * pFacing + 0.52 * diff, 0.0, 1.0);
                    col = mix(vec3(0.50, 0.58, 0.78),
                        vec3(0.955, 0.965, 1.0), mixAmt);
                    // Chaora norom sheen, hard specular na.
                    vec3 halfDir = normalize(keyDir + viewDir);
                    col += vec3(1.0, 0.98, 0.94)
                        * pow(max(dot(pn, halfDir), 0.0), 22.0) * 0.10;
                    // Kinara-y halka nil rim.
                    col += vec3(0.16, 0.17, 0.21)
                        * pow(1.0 - pFacing, 3.0);
                    // Niche theke ushno mejher bounce.
                    col += vec3(0.09, 0.04, 0.02)
                        * max(-pn.y, 0.0);
                } else if (uPart == 3) {
                    // Nil glossy Start disc / seam dot.
                    col = lit(vec3(0.05, 0.38, 0.98), 64.0, 0.85);
                    col += vec3(0.0, 0.25, 0.65) * pow(facing, 2.0) * 0.35;
                } else if (uPart == 4) {
                    // Chokh alada material: pray-kalo nil, durbol
                    // diffuse, ek bindu hard glint — bheja/jibonto.
                    vec3 en = gl_FrontFacing ? n : -n;
                    vec3 eKey = normalize(vec3(-0.50, 0.72, 0.62));
                    col = vec3(0.045, 0.042, 0.065)
                        * (0.55 + 0.45 * max(dot(en, eKey), 0.0));
                    vec3 eHalf = normalize(eKey + viewDir);
                    col += vec3(0.10)
                        * pow(max(dot(en, eHalf), 0.0), 24.0);
                    vec3 glintDir = normalize(vec3(-0.35, 0.55, 0.76));
                    vec3 gHalf = normalize(glintDir + viewDir);
                    col += vec3(0.70)
                        * pow(max(dot(en, gHalf), 0.0), 135.0);
                } else {
                    // Pulse ring: phase onujayi fade.
                    col = vec3(0.15, 0.55, 1.0);
                    alpha = (1.0 - uTear) * 0.55;
                }
                fragColor = vec4(col, alpha);
            }
        """.trimIndent()

        val QUAD_VERTEX = """
            #version 300 es
            uniform vec4 uRect;
            out vec2 vP;
            void main() {
                vec2 corner = vec2(
                    float(gl_VertexID & 1) * 2.0 - 1.0,
                    float((gl_VertexID >> 1) & 1) * 2.0 - 1.0);
                vP = corner;
                gl_Position = vec4(uRect.xy + corner * uRect.zw, 0.0, 1.0);
            }
        """.trimIndent()

        val QUAD_FRAGMENT = """
            #version 300 es
            precision highp float;
            uniform int uKind;
            uniform float uAlpha;
            uniform float uTime;
            uniform float uAspect;
            in vec2 vP;
            out vec4 fragColor;
            float seg(vec2 p, vec2 a, vec2 b) {
                vec2 pa = p - a;
                vec2 ba = b - a;
                float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
                return length(pa - ba * h);
            }
            float letterS(vec2 p) {
                float d = seg(p, vec2(0.24, 0.44), vec2(0.02, 0.60));
                d = min(d, seg(p, vec2(0.02, 0.60), vec2(-0.24, 0.48)));
                d = min(d, seg(p, vec2(-0.24, 0.48), vec2(-0.28, 0.22)));
                d = min(d, seg(p, vec2(-0.28, 0.22), vec2(-0.08, 0.04)));
                d = min(d, seg(p, vec2(-0.08, 0.04), vec2(0.16, -0.08)));
                d = min(d, seg(p, vec2(0.16, -0.08), vec2(0.28, -0.30)));
                d = min(d, seg(p, vec2(0.28, -0.30), vec2(0.10, -0.55)));
                d = min(d, seg(p, vec2(0.10, -0.55), vec2(-0.22, -0.50)));
                return d;
            }
            float letterT(vec2 p) {
                float d = seg(p, vec2(0.0, 0.60), vec2(0.0, -0.42));
                d = min(d, seg(p, vec2(0.0, -0.42), vec2(0.20, -0.56)));
                d = min(d, seg(p, vec2(-0.26, 0.16), vec2(0.26, 0.16)));
                return d;
            }
            float letterA(vec2 p) {
                float d = abs(length(p - vec2(-0.05, -0.14)) - 0.33);
                d = min(d, seg(p, vec2(0.28, 0.20), vec2(0.28, -0.54)));
                return d;
            }
            float letterR(vec2 p) {
                float d = seg(p, vec2(-0.26, 0.22), vec2(-0.26, -0.54));
                d = min(d, seg(p, vec2(-0.26, 0.0), vec2(0.0, 0.24)));
                d = min(d, seg(p, vec2(0.0, 0.24), vec2(0.28, 0.02)));
                return d;
            }
            void main() {
                if (uKind == 0) {
                    // Background: pure black.
                    fragColor = vec4(vec3(0.0), 1.0);
                } else if (uKind == 3) {
                    // 'Start' lekha: nijer stroke SDF, sada.
                    vec2 p = vec2(vP.x * 2.93, vP.y);
                    float d = letterS(p - vec2(-1.95, 0.0));
                    d = min(d, letterT(p - vec2(-0.98, 0.0)));
                    d = min(d, letterA(p - vec2(0.0, 0.0)));
                    d = min(d, letterR(p - vec2(0.95, 0.0)));
                    d = min(d, letterT(p - vec2(1.90, 0.0)));
                    float a = (1.0 - smoothstep(0.075, 0.105, d)) * uAlpha;
                    fragColor = vec4(vec3(1.0), a);
                } else if (uKind == 1) {
                    // Floor pool: kalo mejhe-te chapta thanda alo.
                    float d = length(vP);
                    float a = exp(-4.5 * d * d) * uAlpha;
                    fragColor = vec4(vec3(0.20, 0.21, 0.27), a);
                } else {
                    // Contact shadow: pool-er bhitor occlusion.
                    float d = length(vP);
                    float a = exp(-3.4 * d * d) * uAlpha;
                    fragColor = vec4(vec3(0.0), a);
                }
            }
        """.trimIndent()
    }
}
