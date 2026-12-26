package com.wtpmonitor.app.gl

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.wtpmonitor.app.data.Area
import com.wtpmonitor.app.data.PumpState
import com.wtpmonitor.app.data.ShiftSchedule
import com.wtpmonitor.app.data.TodMode
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class ScreenLabelKind {
    SELECTED_PUMP,
    OPERATOR,
    PUMP,
    ZONE,
    FACILITY
}

data class ScreenLabel(
    val id: String,
    val text: String,
    val subText: String = "",
    val x: Float,
    val y: Float,
    val bgArgb: Long,
    val fgArgb: Long,
    val kind: ScreenLabelKind,
    val priority: Int,
    val pumpKey: String? = null,
    val zoneId: String? = null,
    val dotArgb: Long? = null
)

data class CameraPreset3D(
    val id: String,
    val label: String,
    val target: Vec3f,
    val r: Float,
    val az: Float,
    val pol: Float
)

data class TodSnapshot(
    val label: String,
    val clockText: String,
    val isNight: Boolean
)

/**
 * Pure OpenGL ES 3.0 renderer for WTP Monitor:
 * - 2048x2048 directional shadow map with 3x3 PCF
 * - Procedural mipmapped textures & atmospheric sky dome with sun/moon/clouds/stars
 * - Real 24-bit depth buffer with double-sided ribbons, water ripples & additive VFX
 * - Smooth inertial orbit/pinch/pan camera + projected screen labels & pump ray picking
 */
class WtpGlRenderer(
    private val onLabelsUpdated: (List<ScreenLabel>) -> Unit,
    private val onTodSnapshot: (TodSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private var litProg = 0
    private var shadowProg = 0
    private var skyProg = 0
    private var unlitProg = 0

    // Shadow map FBO
    private val shadowSize = 2048
    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowAvailable = false

    private var textures: GlTextures.TextureSet? = null
    private var scene: WtpScene? = null

    // Uniform locations - LIT
    private var lModel = -1; private var lViewProj = -1; private var lLightVP = -1
    private var lUvOff = -1; private var lTime = -1; private var lWind = -1
    private var lTex = -1; private var lShadowMap = -1; private var lShadowEn = -1
    private var lCamPos = -1; private var lLightDir = -1; private var lLightCol = -1
    private var lLightInt = -1; private var lHemiSky = -1; private var lHemiGnd = -1
    private var lHemiInt = -1; private var lFogCol = -1; private var lFogNear = -1
    private var lFogFar = -1; private var lTint = -1; private var lEmissive = -1
    private var lAlpha = -1; private var lRough = -1; private var lMetal = -1
    private var lExposure = -1; private var lNightFactor = -1

    // Uniform locations - SHADOW
    private var sModel = -1; private var sLightVP = -1

    // Uniform locations - SKY
    private var kViewProj = -1; private var kCamPos = -1; private var kSunDir = -1
    private var kMoonDir = -1; private var kZen = -1; private var kHor = -1
    private var kGnd = -1; private var kCloud = -1; private var kSunCol = -1
    private var kSunAmt = -1; private var kMoonAmt = -1; private var kStarsAmt = -1
    private var kGlowAmt = -1; private var kTime = -1

    // Uniform locations - UNLIT
    private var uModel = -1; private var uViewProj = -1; private var uTex = -1
    private var uTint = -1; private var uAlpha = -1

    // Viewport & matrices
    private var viewW = 1
    private var viewH = 1
    private val projM = FloatArray(16)
    private val viewM = FloatArray(16)
    private val viewProjM = FloatArray(16)
    private val lightViewM = FloatArray(16)
    private val lightProjM = FloatArray(16)
    private val lightVPM = FloatArray(16)
    private val modelM = FloatArray(16)
    private val tmpVec = FloatArray(4)
    private val outVec = FloatArray(4)

    // Smooth inertial camera
    @Volatile private var camAz = 0.56f
    @Volatile private var camPol = 0.94f
    @Volatile private var camR = 50f
    @Volatile private var camTx = 2f
    @Volatile private var camTy = 1.4f
    @Volatile private var camTz = -27f

    @Volatile private var tgtAz = 0.56f
    @Volatile private var tgtPol = 0.94f
    @Volatile private var tgtR = 50f
    @Volatile private var tgtX = 2f
    @Volatile private var tgtY = 1.4f
    @Volatile private var tgtZ = -27f

    private var lastArea: Area? = null
    @Volatile private var activeArea: Area = Area.WWT
    @Volatile private var todMode: TodMode = TodMode.AUTO
    @Volatile private var nowMillis: Long = System.currentTimeMillis()
    @Volatile private var showLabels: Boolean = true
    @Volatile private var xrayPipes: Boolean = false
    @Volatile private var selectedPumpKey: String? = null
    @Volatile private var selectedZoneId: String? = null
    @Volatile private var dutyName: String = "-"
    @Volatile private var dutyColorHex: Long = 0xFF2F86EE

    private val pumpStates = ConcurrentHashMap<String, PumpState>()

    // Animation timers
    private var startNano = System.nanoTime()
    private var lastFrameNano = System.nanoTime()
    private var elapsed = 0f
    private var lastLabelPushMs = 0L
    private var lastTodPushMs = 0L
    private var lastVpPushSig = 0f

    // Reusable lighting arrays
    private val zenCol = FloatArray(3)
    private val horCol = FloatArray(3)
    private val gndCol = FloatArray(3)
    private val cloudCol = FloatArray(3)
    private val hemiSkyCol = FloatArray(3)
    private val hemiGndCol = FloatArray(3)
    private val lightCol = FloatArray(3)
    private val fogCol = FloatArray(3)
    private val sunCol = FloatArray(3)
    private val sunDir = FloatArray(3)
    private val moonDir = FloatArray(3)
    private val lightDir = FloatArray(3)

    private val whiteRgb = floatArrayOf(1f, 1f, 1f)
    private val blackRgb = floatArrayOf(0f, 0f, 0f)
    private val tmpRgb = FloatArray(3)
    private val tmpEm = FloatArray(3)

    // Precomputed patrol waypoints
    private val workerPathA = listOf(
        Vec3f(-14f, 0.02f, 2.2f), Vec3f(10f, 0.02f, 2.2f),
        Vec3f(10f, 0.02f, 15.6f), Vec3f(-14f, 0.02f, 15.6f)
    )
    private val workerPathB = listOf(
        Vec3f(-14f, 0.02f, -32.6f), Vec3f(18f, 0.02f, -32.6f),
        Vec3f(18f, 0.02f, -43.5f), Vec3f(-14f, 0.02f, -43.5f)
    )

    private val truckLoop = listOf(
        Vec3f(-17f, 0.02f, 41f),
        Vec3f(-17f, 0.02f, 2.6f),
        Vec3f(17f, 0.02f, 2.6f),
        Vec3f(17f, 0.02f, -20.5f),
        Vec3f(17f, 0.02f, 2.6f),
        Vec3f(-17f, 0.02f, 2.6f)
    )

    fun updateState(
        area: Area,
        pumps: Map<String, PumpState>,
        tod: TodMode,
        nowMs: Long,
        labelsVisible: Boolean,
        xray: Boolean,
        selPump: String?,
        selZone: String?
    ) {
        val areaChanged = lastArea != area
        lastArea = area
        activeArea = area
        todMode = tod
        nowMillis = nowMs
        showLabels = labelsVisible
        xrayPipes = xray
        selectedPumpKey = selPump
        selectedZoneId = selZone

        pumps.forEach { (k, v) -> pumpStates[k] = v }
        val duty = ShiftSchedule.dutyAt(area, nowMs)
        dutyName = duty.name
        dutyColorHex = duty.shift.colorHex

        if (areaChanged) {
            applyPreset("miring")
        }
    }

    fun applyPreset(id: String) {
        val p = presetsFor(activeArea).firstOrNull { it.id == id } ?: return
        flyTo(p.target, p.r, p.az, p.pol)
    }

    fun flyTo(target: Vec3f, r: Float, az: Float, pol: Float) {
        tgtX = target.x.coerceIn(-42f, 42f)
        tgtY = target.y.coerceIn(0f, 12f)
        tgtZ = target.z.coerceIn(-52f, 46f)
        tgtR = r.coerceIn(9f, 120f)
        tgtAz = az
        tgtPol = pol.coerceIn(0.18f, 1.42f)
    }

    fun orbit(dxPx: Float, dyPx: Float) {
        tgtAz -= dxPx * 0.0068f
        tgtPol = (tgtPol - dyPx * 0.0056f).coerceIn(0.18f, 1.42f)
    }

    fun zoomBy(factor: Float) {
        tgtR = (tgtR * factor).coerceIn(9f, 120f)
    }

    fun pan(dxPx: Float, dyPx: Float) {
        val scale = tgtR * 0.00145f
        val fwdX = -sin(camAz)
        val fwdZ = -cos(camAz)
        val rightX = cos(camAz)
        val rightZ = -sin(camAz)
        tgtX = (tgtX - (rightX * dxPx - fwdX * dyPx) * scale).coerceIn(-42f, 42f)
        tgtZ = (tgtZ - (rightZ * dxPx - fwdZ * dyPx) * scale).coerceIn(-52f, 46f)
    }

    fun pickPump(px: Float, py: Float, density: Float): String? {
        val sc = scene ?: return null
        val maxDist = 44f * density
        var bestKey: String? = null
        var bestD = maxDist
        val areaKeys = if (activeArea == Area.WWT) {
            setOf("INF1", "INF2", "PIT1", "PIT2", "SEC1", "SEC2")
        } else {
            setOf("SUM1", "SUM2", "SUM3", "SUM4", "DIS1", "DIS2", "UV1", "UV2")
        }
        sc.pumpHandles.forEach { h ->
            val sp = project(h.focus.x, h.focus.y + 0.35f, h.focus.z) ?: return@forEach
            val d = hypot(sp.first - px, sp.second - py)
            val bias = if (h.key in areaKeys) 0f else 12f * density
            if (d + bias < bestD) {
                bestD = d + bias
                bestKey = h.key
            }
        }
        return bestKey
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LESS)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glClearColor(0.55f, 0.72f, 0.88f, 1f)

        litProg = GlShaders.compileProgram(GlShaders.LIT_VS, GlShaders.LIT_FS)
        shadowProg = GlShaders.compileProgram(GlShaders.SHADOW_VS, GlShaders.SHADOW_FS)
        skyProg = GlShaders.compileProgram(GlShaders.SKY_VS, GlShaders.SKY_FS)
        unlitProg = GlShaders.compileProgram(GlShaders.UNLIT_VS, GlShaders.UNLIT_FS)
        cacheUniforms()

        textures?.dispose()
        textures = GlTextures.createAll()

        scene?.dispose()
        scene = WtpSceneBuilder.build { key -> pumpStates[key]?.isActiveRun == true }

        setupShadowMap()

        startNano = System.nanoTime()
        lastFrameNano = startNano
        elapsed = 0f
    }

    private fun cacheUniforms() {
        lModel = GLES30.glGetUniformLocation(litProg, "uModel")
        lViewProj = GLES30.glGetUniformLocation(litProg, "uViewProj")
        lLightVP = GLES30.glGetUniformLocation(litProg, "uLightVP")
        lUvOff = GLES30.glGetUniformLocation(litProg, "uUvOffset")
        lTime = GLES30.glGetUniformLocation(litProg, "uTime")
        lWind = GLES30.glGetUniformLocation(litProg, "uWindStrength")
        lTex = GLES30.glGetUniformLocation(litProg, "uTex")
        lShadowMap = GLES30.glGetUniformLocation(litProg, "uShadowMap")
        lShadowEn = GLES30.glGetUniformLocation(litProg, "uShadowEnabled")
        lCamPos = GLES30.glGetUniformLocation(litProg, "uCamPos")
        lLightDir = GLES30.glGetUniformLocation(litProg, "uLightDir")
        lLightCol = GLES30.glGetUniformLocation(litProg, "uLightColor")
        lLightInt = GLES30.glGetUniformLocation(litProg, "uLightIntensity")
        lHemiSky = GLES30.glGetUniformLocation(litProg, "uHemiSky")
        lHemiGnd = GLES30.glGetUniformLocation(litProg, "uHemiGround")
        lHemiInt = GLES30.glGetUniformLocation(litProg, "uHemiIntensity")
        lFogCol = GLES30.glGetUniformLocation(litProg, "uFogColor")
        lFogNear = GLES30.glGetUniformLocation(litProg, "uFogNear")
        lFogFar = GLES30.glGetUniformLocation(litProg, "uFogFar")
        lTint = GLES30.glGetUniformLocation(litProg, "uTint")
        lEmissive = GLES30.glGetUniformLocation(litProg, "uEmissive")
        lAlpha = GLES30.glGetUniformLocation(litProg, "uAlpha")
        lRough = GLES30.glGetUniformLocation(litProg, "uRoughness")
        lMetal = GLES30.glGetUniformLocation(litProg, "uMetallic")
        lExposure = GLES30.glGetUniformLocation(litProg, "uExposure")
        lNightFactor = GLES30.glGetUniformLocation(litProg, "uNightFactor")

        sModel = GLES30.glGetUniformLocation(shadowProg, "uModel")
        sLightVP = GLES30.glGetUniformLocation(shadowProg, "uLightVP")

        kViewProj = GLES30.glGetUniformLocation(skyProg, "uViewProj")
        kCamPos = GLES30.glGetUniformLocation(skyProg, "uCamPos")
        kSunDir = GLES30.glGetUniformLocation(skyProg, "uSunDir")
        kMoonDir = GLES30.glGetUniformLocation(skyProg, "uMoonDir")
        kZen = GLES30.glGetUniformLocation(skyProg, "uZenColor")
        kHor = GLES30.glGetUniformLocation(skyProg, "uHorColor")
        kGnd = GLES30.glGetUniformLocation(skyProg, "uGroundColor")
        kCloud = GLES30.glGetUniformLocation(skyProg, "uCloudColor")
        kSunCol = GLES30.glGetUniformLocation(skyProg, "uSunColor")
        kSunAmt = GLES30.glGetUniformLocation(skyProg, "uSunAmt")
        kMoonAmt = GLES30.glGetUniformLocation(skyProg, "uMoonAmt")
        kStarsAmt = GLES30.glGetUniformLocation(skyProg, "uStarsAmt")
        kGlowAmt = GLES30.glGetUniformLocation(skyProg, "uGlowAmt")
        kTime = GLES30.glGetUniformLocation(skyProg, "uTime")

        uModel = GLES30.glGetUniformLocation(unlitProg, "uModel")
        uViewProj = GLES30.glGetUniformLocation(unlitProg, "uViewProj")
        uTex = GLES30.glGetUniformLocation(unlitProg, "uTex")
        uTint = GLES30.glGetUniformLocation(unlitProg, "uTint")
        uAlpha = GLES30.glGetUniformLocation(unlitProg, "uAlpha")
    }

    private fun setupShadowMap() {
        shadowAvailable = tryInitShadowFbo(GLES30.GL_DEPTH_COMPONENT24) ||
            tryInitShadowFbo(GLES30.GL_DEPTH_COMPONENT16)
    }

    private fun tryInitShadowFbo(internalFmt: Int): Boolean {
        if (shadowFbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
            shadowFbo = 0
        }
        if (shadowTex != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0)
            shadowTex = 0
        }

        val texs = IntArray(1)
        GLES30.glGenTextures(1, texs, 0)
        shadowTex = texs[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        val type = if (internalFmt == GLES30.GL_DEPTH_COMPONENT24) {
            GLES30.GL_UNSIGNED_INT
        } else {
            GLES30.GL_UNSIGNED_SHORT
        }
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, internalFmt,
            shadowSize, shadowSize, 0,
            GLES30.GL_DEPTH_COMPONENT, type, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val fbos = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        shadowFbo = fbos[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D,
            shadowTex,
            0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return status == GLES30.GL_FRAMEBUFFER_COMPLETE
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width)
        viewH = max(1, height)
        GLES30.glViewport(0, 0, viewW, viewH)
        val aspect = viewW.toFloat() / viewH.toFloat()
        Matrix.perspectiveM(projM, 0, 44f, aspect, 0.4f, 520f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val sc = scene ?: return
        val tx = textures ?: return

        val nowNano = System.nanoTime()
        val dt = ((nowNano - lastFrameNano) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
        lastFrameNano = nowNano
        elapsed = (nowNano - startNano) / 1_000_000_000f

        // Smooth inertial camera interpolation
        val damp = 1f - kotlin.math.exp(-dt * 9.5f)
        camAz += (tgtAz - camAz) * damp
        camPol += (tgtPol - camPol) * damp
        camR += (tgtR - camR) * damp
        camTx += (tgtX - camTx) * damp
        camTy += (tgtY - camTy) * damp
        camTz += (tgtZ - camTz) * damp

        val sinP = sin(camPol)
        val eyeX = camTx + camR * sinP * sin(camAz)
        val eyeY = camTy + camR * cos(camPol)
        val eyeZ = camTz + camR * sinP * cos(camAz)
        Matrix.setLookAtM(viewM, 0, eyeX, eyeY, eyeZ, camTx, camTy, camTz, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjM, 0, projM, 0, viewM, 0)

        // Compute time-of-day atmosphere
        val todHour = resolveHour()
        val env = computeEnvironment(todHour)
        val nightK = env.nightK
        val nowSys = System.currentTimeMillis()
        if (nowSys - lastTodPushMs > 900L) {
            lastTodPushMs = nowSys
            onTodSnapshot(
                TodSnapshot(
                    label = env.label,
                    clockText = ShiftSchedule.formatClock(nowMillis),
                    isNight = nightK > 0.42f
                )
            )
        }

        // Compute texel-snapped directional shadow frustum around plant focus
        val halfSpan = max(36f, min(68f, camR * 0.92f))
        val snapWorld = (halfSpan * 2f) / shadowSize
        val scx = kotlin.math.round(camTx / snapWorld) * snapWorld
        val scz = kotlin.math.round(camTz / snapWorld) * snapWorld
        Matrix.setLookAtM(
            lightViewM, 0,
            scx + lightDir[0] * 78f, lightDir[1] * 78f, scz + lightDir[2] * 78f,
            scx, 0f, scz,
            0f, 1f, 0f
        )
        Matrix.orthoM(lightProjM, 0, -halfSpan, halfSpan, -halfSpan, halfSpan, 14f, 175f)
        Matrix.multiplyMM(lightVPM, 0, lightProjM, 0, lightViewM, 0)

        // --- Dynamic object poses ---
        val truckPose = sampleLoop(truckLoop, (elapsed * 0.032f) % 1f)
        val truckWheelRot = elapsed * 240f
        val flagYawDeg = sin(elapsed * 2.6f) * 10f + cos(elapsed * 4.3f) * 4f
        val infOn = isOn("INF1") || isOn("INF2")

        // ---------------- PASS 1: DIRECTIONAL SHADOW MAP ----------------
        if (shadowAvailable && env.lightInt > 0.05f) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
            GLES30.glViewport(0, 0, shadowSize, shadowSize)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glUseProgram(shadowProg)
            GLES30.glUniformMatrix4fv(sLightVP, 1, false, lightVPM, 0)
            GLES30.glColorMask(false, false, false, false)
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
            GLES30.glPolygonOffset(2.5f, 3.5f)

            drawShadowId(sc.concrete)
            drawShadowId(sc.paveMatte)
            drawShadowId(sc.steel)
            drawShadowId(sc.factoryWall)
            drawShadowId(sc.trunksRocks)
            drawShadowId(sc.foliage)
            drawShadowId(sc.pumpStatic)
            if (!xrayPipes) {
                drawShadowId(sc.pipesWater)
                drawShadowId(sc.pipesWaste)
            }
            sc.pumpHandles.forEach { drawShadowId(it.motorMesh) }

            // Dynamic casters
            setTransRot(3f, 1.72f, -38f, 0f, 1f, 0f, 0f)
            if (infOn) Matrix.rotateM(modelM, 0, elapsed * 58f, 1f, 0f, 0f)
            drawShadowM(sc.rotaryDrum)

            setTransRot(7.5f, 3.68f, -38f, elapsed * 12f, 0f, 1f, 0f)
            drawShadowM(sc.clarifierArm1)

            setTransRot(7f, 3.68f, -26f, -elapsed * 10f, 0f, 1f, 0f)
            drawShadowM(sc.clarifierArm2)

            setTruckMatrix(truckPose)
            drawShadowM(sc.truckBody)

            GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
            GLES30.glColorMask(true, true, true, true)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }

        // ---------------- PASS 2: MAIN SCENE ----------------
        GLES30.glViewport(0, 0, viewW, viewH)
        GLES30.glClearColor(horCol[0], horCol[1], horCol[2], 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_LESS)

        GLES30.glUseProgram(litProg)
        GLES30.glUniformMatrix4fv(lViewProj, 1, false, viewProjM, 0)
        GLES30.glUniformMatrix4fv(lLightVP, 1, false, lightVPM, 0)
        GLES30.glUniform1f(lTime, elapsed)
        GLES30.glUniform1f(lShadowEn, if (shadowAvailable && env.lightInt > 0.05f) 1f else 0f)
        GLES30.glUniform3f(lCamPos, eyeX, eyeY, eyeZ)
        GLES30.glUniform3fv(lLightDir, 1, lightDir, 0)
        GLES30.glUniform3fv(lLightCol, 1, lightCol, 0)
        GLES30.glUniform1f(lLightInt, env.lightInt)
        GLES30.glUniform3fv(lHemiSky, 1, hemiSkyCol, 0)
        GLES30.glUniform3fv(lHemiGnd, 1, hemiGndCol, 0)
        GLES30.glUniform1f(lHemiInt, env.hemiInt)
        GLES30.glUniform3fv(lFogCol, 1, fogCol, 0)
        GLES30.glUniform1f(lFogNear, 68f)
        GLES30.glUniform1f(lFogFar, 255f)
        GLES30.glUniform1f(lExposure, env.exposure)
        GLES30.glUniform1f(lNightFactor, nightK)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glUniform1i(lShadowMap, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(lTex, 0)

        // Static opaque batches
        drawLit(sc.ground, tx.grass, rough = 0.96f, metal = 0f)
        drawLit(sc.concrete, tx.concrete, rough = 0.88f, metal = 0f)
        drawLit(sc.paveMatte, tx.white, rough = 0.85f, metal = 0f)
        drawLit(sc.steel, tx.white, rough = 0.34f, metal = 0.72f)
        drawLit(sc.factoryWall, tx.wall, rough = 0.86f, metal = 0.08f)
        drawLit(sc.riverMud, tx.mud, rough = 0.95f, metal = 0f)
        drawLit(sc.trunksRocks, tx.white, rough = 0.92f, metal = 0f)
        drawLit(sc.foliage, tx.white, rough = 0.88f, metal = 0f, wind = 0.045f)
        drawLit(sc.pumpStatic, tx.white, rough = 0.40f, metal = 0.48f)

        // Windows glow warmly at dusk/night
        val winGlow = smoothstep(0.18f, 0.85f, nightK)
        tmpEm[0] = 1.0f * winGlow * 0.85f
        tmpEm[1] = 0.80f * winGlow * 0.78f
        tmpEm[2] = 0.42f * winGlow * 0.62f
        drawLit(sc.windows, tx.white, rough = 0.14f, metal = 0.25f, emissive = tmpEm)

        // Street lamp bulbs
        val lampGlow = 0.25f + smoothstep(0.22f, 0.75f, nightK) * 1.45f
        tmpEm[0] = 1.0f * lampGlow
        tmpEm[1] = 0.88f * lampGlow
        tmpEm[2] = 0.60f * lampGlow
        drawLit(sc.lampBulbs, tx.white, rough = 0.2f, metal = 0f, emissive = tmpEm)

        // UV Filter glowing panel
        val uvOn = isOn("UV1") || isOn("UV2")
        val uvPulse = if (uvOn) 0.85f + 0.35f * sin(elapsed * 4.5f) else 0.12f
        tmpEm[0] = 0.36f * uvPulse
        tmpEm[1] = 0.30f * uvPulse
        tmpEm[2] = 1.0f * uvPulse
        drawLit(sc.uvPanel, tx.white, rough = 0.25f, metal = 0.1f, emissive = tmpEm)

        // Animated rotary screen drum
        setTransRot(3f, 1.72f, -38f, 0f, 1f, 0f, 0f)
        if (infOn) Matrix.rotateM(modelM, 0, elapsed * 58f, 1f, 0f, 0f)
        drawLit(sc.rotaryDrum, tx.white, rough = 0.34f, metal = 0.68f, model = modelM)

        // Clarifier rotating skimmer bridges
        setTransRot(7.5f, 3.68f, -38f, elapsed * 12f, 0f, 1f, 0f)
        drawLit(sc.clarifierArm1, tx.white, rough = 0.42f, metal = 0.5f, model = modelM)
        setTransRot(7f, 3.68f, -26f, -elapsed * 10f, 0f, 1f, 0f)
        drawLit(sc.clarifierArm2, tx.white, rough = 0.42f, metal = 0.5f, model = modelM)

        // Pumps: motor tint + spinning fan + beacon lamp + LEDs
        sc.pumpHandles.forEach { h ->
            val st = pumpStates[h.key] ?: PumpState()
            val run = st.isActiveRun
            val trip = st.isActiveTrip
            val pulse = 0.5f + 0.5f * sin(elapsed * 7.5f)
            when {
                trip -> {
                    tmpRgb[0] = 0.92f; tmpRgb[1] = 0.20f; tmpRgb[2] = 0.22f
                    tmpEm[0] = 0.72f * (0.4f + 0.6f * pulse); tmpEm[1] = 0.04f; tmpEm[2] = 0.04f
                }
                run -> {
                    tmpRgb[0] = 0.13f; tmpRgb[1] = 0.68f; tmpRgb[2] = 0.36f
                    tmpEm[0] = 0.02f; tmpEm[1] = 0.26f; tmpEm[2] = 0.10f
                }
                st.known -> {
                    tmpRgb[0] = 0.48f; tmpRgb[1] = 0.54f; tmpRgb[2] = 0.62f
                    tmpEm[0] = 0f; tmpEm[1] = 0f; tmpEm[2] = 0f
                }
                else -> {
                    tmpRgb[0] = 0.58f; tmpRgb[1] = 0.63f; tmpRgb[2] = 0.70f
                    tmpEm[0] = 0f; tmpEm[1] = 0f; tmpEm[2] = 0f
                }
            }
            drawLit(h.motorMesh, tx.white, rough = 0.36f, metal = 0.55f, tint = tmpRgb, emissive = tmpEm)

            val fm = h.fanMesh
            val fp = h.fanPivot
            if (fm != null && fp != null) {
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, fp.x, fp.y, fp.z)
                if (run) Matrix.rotateM(modelM, 0, elapsed * 540f, 1f, 0f, 0f)
                drawLit(fm, tx.white, rough = 0.38f, metal = 0.6f, model = modelM)
            }

            // Status beacon sphere above motor / well
            Matrix.setIdentityM(modelM, 0)
            Matrix.translateM(modelM, 0, h.lampPos.x, h.lampPos.y, h.lampPos.z)
            Matrix.scaleM(modelM, 0, 0.14f, 0.14f, 0.14f)
            when {
                trip -> { tmpRgb[0] = 1f; tmpRgb[1] = 0.2f; tmpRgb[2] = 0.2f; tmpEm[0] = 1.4f * (0.35f + 0.65f * pulse); tmpEm[1] = 0.1f; tmpEm[2] = 0.1f }
                run -> { tmpRgb[0] = 0.2f; tmpRgb[1] = 1f; tmpRgb[2] = 0.45f; tmpEm[0] = 0.1f; tmpEm[1] = 1.0f; tmpEm[2] = 0.35f }
                else -> { tmpRgb[0] = 0.55f; tmpRgb[1] = 0.6f; tmpRgb[2] = 0.66f; tmpEm[0] = 0f; tmpEm[1] = 0f; tmpEm[2] = 0f }
            }
            drawLit(sc.unitSphere, tx.white, rough = 0.25f, metal = 0f, tint = tmpRgb, emissive = tmpEm, model = modelM)

            // Sumur panel green/red LEDs
            h.ledGreenPos?.let { p ->
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, p.x, p.y, p.z)
                Matrix.scaleM(modelM, 0, 0.06f, 0.06f, 0.06f)
                val g = if (run) 1.2f else 0.08f
                tmpRgb[0] = 0.12f; tmpRgb[1] = if (run) 1f else 0.28f; tmpRgb[2] = 0.2f
                tmpEm[0] = 0f; tmpEm[1] = g; tmpEm[2] = g * 0.25f
                drawLit(sc.unitSphere, tx.white, rough = 0.2f, metal = 0f, tint = tmpRgb, emissive = tmpEm, model = modelM)
            }
            h.ledRedPos?.let { p ->
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, p.x, p.y, p.z)
                Matrix.scaleM(modelM, 0, 0.06f, 0.06f, 0.06f)
                val r = if (trip) 1.3f * (0.35f + 0.65f * pulse) else 0.08f
                tmpRgb[0] = if (trip) 1f else 0.32f; tmpRgb[1] = 0.12f; tmpRgb[2] = 0.12f
                tmpEm[0] = r; tmpEm[1] = 0f; tmpEm[2] = 0f
                drawLit(sc.unitSphere, tx.white, rough = 0.2f, metal = 0f, tint = tmpRgb, emissive = tmpEm, model = modelM)
            }
        }

        // PPLI Tank Truck + side decals + 4 wheels
        setTruckMatrix(truckPose)
        drawLit(sc.truckBody, tx.white, rough = 0.34f, metal = 0.5f, model = modelM)
        drawLit(sc.truckDecal, tx.ppliSign, rough = 0.38f, metal = 0.1f, model = modelM)
        val wheelOffsets = listOf(
            Triple(1.52f, 0.39f, 0.72f), Triple(1.52f, 0.39f, -0.72f),
            Triple(-1.15f, 0.39f, 0.72f), Triple(-1.15f, 0.39f, -0.72f)
        )
        wheelOffsets.forEach { (wx, wy, wz) ->
            setTruckMatrix(truckPose)
            Matrix.translateM(modelM, 0, wx, wy, wz)
            Matrix.rotateM(modelM, 0, -truckWheelRot, 0f, 0f, 1f)
            drawLit(sc.truckWheel, tx.white, rough = 0.85f, metal = 0.1f, model = modelM)
        }

        // Indonesian waving flag
        Matrix.setIdentityM(modelM, 0)
        Matrix.translateM(modelM, 0, -13.5f, 0f, -6f)
        Matrix.rotateM(modelM, 0, flagYawDeg, 0f, 1f, 0f)
        drawLit(sc.flagRedMesh, tx.white, rough = 0.82f, metal = 0f, model = modelM)
        drawLit(sc.flagWhiteMesh, tx.white, rough = 0.82f, metal = 0f, model = modelM)

        // Birds soaring
        for (i in 0 until 5) {
            val ang = elapsed * (0.26f + i * 0.04f) + i * 1.3f
            val rx = 18f + i * 4.5f
            val rz = 16f + i * 3.5f
            val bx = 2f + cos(ang) * rx
            val bz = -14f + sin(ang) * rz
            val by = 14f + sin(elapsed * 1.6f + i) * 1.4f + i * 0.9f
            val yawDeg = (atan2(cos(ang) * rz, -sin(ang) * rx) * -180f / PI.toFloat())
            Matrix.setIdentityM(modelM, 0)
            Matrix.translateM(modelM, 0, bx, by, bz)
            Matrix.rotateM(modelM, 0, yawDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelM, 0, 1.0f, 0.8f + 0.3f * sin(elapsed * 8f + i), 1.0f)
            drawLit(sc.birdMesh, tx.white, rough = 0.7f, metal = 0f, model = modelM)
        }

        // Ducks drifting gently on river
        for (i in 0 until 3) {
            val dz = -22f + ((elapsed * 1.25f + i * 19f) % 52f)
            val dx = WtpSceneBuilder.riverCenterX(dz) + (i - 1) * 1.1f
            val bob = sin(elapsed * 2.5f + i * 2f) * 0.04f
            Matrix.setIdentityM(modelM, 0)
            Matrix.translateM(modelM, 0, dx, 0.08f + bob, dz)
            Matrix.rotateM(modelM, 0, -90f, 0f, 1f, 0f)
            drawLit(sc.duckMesh, tx.white, rough = 0.7f, metal = 0f, model = modelM)
        }

        // Fish swimming / leaping along the river
        sc.fishList.forEachIndexed { idx, f ->
            val zPos = -38f + ((f.baseZ + 38f + elapsed * f.speed * 1.8f) % 68f + 68f) % 68f
            val xPos = WtpSceneBuilder.riverCenterX(zPos) + f.offX * 0.72f
            val jumpCycle = sin(elapsed * 1.15f + f.phase)
            val jumpY = if (jumpCycle > 0.86f) (jumpCycle - 0.86f) * 4.2f else -0.02f
            if (jumpY > -0.01f) {
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, xPos, 0.06f + jumpY, zPos)
                Matrix.rotateM(modelM, 0, if (f.speed > 0) -90f else 90f, 0f, 1f, 0f)
                Matrix.rotateM(modelM, 0, cos(elapsed * 4f + idx) * 28f, 0f, 0f, 1f)
                Matrix.scaleM(modelM, 0, f.scale, f.scale, f.scale)
                drawLit(sc.fishMesh, tx.white, rough = 0.25f, metal = 0.2f, model = modelM)
            }
        }

        // Patrolling workers
        drawPatrolWorker(sc.workerBody, tx.white, workerPathA, (elapsed * 0.045f) % 1f, 0f)
        drawPatrolWorker(sc.workerBody, tx.white, workerPathB, (elapsed * 0.040f + 0.5f) % 1f, 2f)

        // Active shift operator near the active area
        val opPos = computeOperatorPosition()
        val opMesh = if (activeArea == Area.WWT) sc.opBodyWwt else sc.opBodyUtl
        Matrix.setIdentityM(modelM, 0)
        Matrix.translateM(modelM, 0, opPos.x, opPos.y + abs(sin(elapsed * 4.8f)) * 0.06f, opPos.z)
        Matrix.rotateM(modelM, 0, opPos.yawDeg, 0f, 1f, 0f)
        drawLit(opMesh, tx.white, rough = 0.72f, metal = 0f, model = modelM)

        // Pipes (opaque if !xrayPipes)
        if (!xrayPipes) {
            drawLit(sc.pipesWater, tx.white, rough = 0.36f, metal = 0.45f)
            drawLit(sc.pipesWaste, tx.white, rough = 0.42f, metal = 0.40f)
        }

        // ---------------- SKY DOME (GL_LEQUAL, drawn after opaque) ----------------
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(skyProg)
        GLES30.glUniformMatrix4fv(kViewProj, 1, false, viewProjM, 0)
        GLES30.glUniform3f(kCamPos, eyeX, eyeY, eyeZ)
        GLES30.glUniform3fv(kSunDir, 1, sunDir, 0)
        GLES30.glUniform3fv(kMoonDir, 1, moonDir, 0)
        GLES30.glUniform3fv(kZen, 1, zenCol, 0)
        GLES30.glUniform3fv(kHor, 1, horCol, 0)
        GLES30.glUniform3fv(kGnd, 1, gndCol, 0)
        GLES30.glUniform3fv(kCloud, 1, cloudCol, 0)
        GLES30.glUniform3fv(kSunCol, 1, sunCol, 0)
        GLES30.glUniform1f(kSunAmt, env.sunAmt)
        GLES30.glUniform1f(kMoonAmt, env.moonAmt)
        GLES30.glUniform1f(kStarsAmt, env.starsAmt)
        GLES30.glUniform1f(kGlowAmt, env.glowAmt)
        GLES30.glUniform1f(kTime, elapsed)
        sc.skyDome.draw()
        GLES30.glDepthFunc(GLES30.GL_LESS)

        // ---------------- TRANSPARENT PASS (Water, Foam, X-ray Pipes, Ghosts) ----------------
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        GLES30.glUseProgram(litProg)
        GLES30.glUniform2f(lUvOff, 0f, -elapsed * 0.28f)
        drawLit(sc.riverWater, tx.waterRipple, rough = 0.12f, metal = 0.18f, alpha = 0.88f, uvOffsetSet = true)
        GLES30.glUniform2f(lUvOff, elapsed * 0.04f, -elapsed * 0.36f)
        drawLit(sc.riverFoam, tx.foam, rough = 0.7f, metal = 0f, alpha = 0.65f, uvOffsetSet = true)
        GLES30.glUniform2f(lUvOff, elapsed * 0.08f, elapsed * 0.06f)
        drawLit(sc.basinWater, tx.waterRipple, rough = 0.18f, metal = 0.10f, alpha = 0.84f, uvOffsetSet = true)
        GLES30.glUniform2f(lUvOff, 0f, 0f)
        drawLit(sc.outfallJet, tx.white, rough = 0.25f, metal = 0f, alpha = 0.76f)

        if (xrayPipes) {
            drawLit(sc.pipesWater, tx.white, rough = 0.3f, metal = 0.3f, alpha = 0.34f)
            drawLit(sc.pipesWaste, tx.white, rough = 0.3f, metal = 0.3f, alpha = 0.34f)
        }

        // Subtle ghostly silhouettes drifting near the river late at night
        if (nightK > 0.72f) {
            val gAlpha = ((nightK - 0.72f) / 0.28f) * 0.34f
            for (i in 0 until 2) {
                val gx = WtpSceneBuilder.riverCenterX(-18f + i * 24f) + 5.8f + sin(elapsed * 0.6f + i * 3f) * 1.4f
                val gz = -18f + i * 24f + cos(elapsed * 0.5f + i) * 1.8f
                val gy = 0.2f + sin(elapsed * 1.8f + i) * 0.25f
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, gx, gy, gz)
                tmpEm[0] = 0.65f; tmpEm[1] = 0.9f; tmpEm[2] = 1.0f
                drawLit(sc.ghostMesh, tx.white, rough = 0.5f, metal = 0f, alpha = gAlpha, emissive = tmpEm, model = modelM)
            }
        }

        // ---------------- ADDITIVE VFX PASS (Lamp pools, Bubbles, Flow Pulses, Rings) ----------------
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(unlitProg)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProjM, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(uTex, 0)

        // Night warm lamp halos & ground pools
        if (nightK > 0.22f) {
            val k = smoothstep(0.22f, 0.8f, nightK)
            tmpRgb[0] = 1.0f; tmpRgb[1] = 0.82f; tmpRgb[2] = 0.50f
            sc.lampPositions.forEach { lp ->
                // Ground warm pool
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, lp.x + 0.35f, 0.08f, lp.z)
                Matrix.scaleM(modelM, 0, 8.8f, 1f, 8.8f)
                drawUnlit(sc.unitQuad, tx.glowRadial, tmpRgb, 0.42f * k, modelM)
                // Bulb glow halo
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, lp.x + 0.35f, 4.22f, lp.z)
                Matrix.scaleM(modelM, 0, 1.35f, 0.65f, 1.35f)
                drawUnlit(sc.unitSphere, tx.glowRadial, tmpRgb, 0.45f * k, modelM)
            }
        }

        // Aeration basin bubbling rings
        tmpRgb[0] = 0.78f; tmpRgb[1] = 0.94f; tmpRgb[2] = 1.0f
        sc.aerationBubbles.forEachIndexed { idx, b ->
            val phase = (elapsed * 1.1f + idx * 0.27f) % 1f
            val r = 0.14f + phase * 0.42f
            Matrix.setIdentityM(modelM, 0)
            Matrix.translateM(modelM, 0, b.x, b.y, b.z)
            Matrix.scaleM(modelM, 0, r, 1f, r)
            drawUnlit(sc.unitRing, tx.white, tmpRgb, (1f - phase) * 0.46f, modelM)
        }

        // River outfall ripple rings
        for (i in 0 until 3) {
            val ph = (elapsed * 0.55f + i * 0.33f) % 1f
            val scR = 0.7f + ph * 4.2f
            Matrix.setIdentityM(modelM, 0)
            Matrix.translateM(modelM, 0, sc.riverOutfallX, 0.09f, sc.riverOutfallZ)
            Matrix.scaleM(modelM, 0, scR, 1f, scR)
            drawUnlit(sc.unitRing, tx.white, tmpRgb, (1f - ph) * 0.52f, modelM)
        }

        // Active pipe flow glowing cores + traveling beads
        val coreAlpha = 0.28f + 0.22f * sin(elapsed * 4.8f)
        sc.flows.forEachIndexed { idx, fl ->
            if (!fl.activeFn()) return@forEachIndexed
            tmpRgb[0] = 0.25f; tmpRgb[1] = 0.80f; tmpRgb[2] = 1.0f
            Matrix.setIdentityM(modelM, 0)
            drawUnlit(fl.coreMesh, tx.white, tmpRgb, coreAlpha, modelM)

            val beadCount = max(1, (fl.totalLen / 3.8f).toInt())
            tmpRgb[0] = 0.72f; tmpRgb[1] = 0.96f; tmpRgb[2] = 1.0f
            for (b in 0 until beadCount) {
                val u = (elapsed * 0.38f + b.toFloat() / beadCount + idx * 0.13f) % 1f
                val p = sampleFlowPoint(fl, u)
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, p.x, p.y, p.z)
                Matrix.scaleM(modelM, 0, 0.20f, 0.20f, 0.20f)
                drawUnlit(sc.unitSphere, tx.white, tmpRgb, 0.82f, modelM)
            }
        }

        // Selected pump pulsing golden ring
        selectedPumpKey?.let { key ->
            sc.pumpHandles.firstOrNull { it.key == key }?.let { h ->
                val s = 0.92f + 0.16f * sin(elapsed * 5.2f)
                tmpRgb[0] = 1.0f; tmpRgb[1] = 0.76f; tmpRgb[2] = 0.12f
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, h.focus.x, 0.12f, h.focus.z)
                Matrix.scaleM(modelM, 0, s, 1f, s)
                drawUnlit(sc.selRingMesh, tx.white, tmpRgb, 0.85f, modelM)
            }
        }

        // Selected zone highlight pad
        selectedZoneId?.let { zid ->
            PlantZones3D.forArea(activeArea).firstOrNull { it.id == zid }?.let { z ->
                val col = colorHex(z.colorRgb)
                Matrix.setIdentityM(modelM, 0)
                Matrix.translateM(modelM, 0, z.cx, 0.14f, z.cz)
                Matrix.scaleM(modelM, 0, z.w + 0.6f, 1f, z.d + 0.6f)
                drawUnlit(sc.unitQuad, tx.white, col, 0.18f + 0.08f * sin(elapsed * 4f), modelM)
            }
        }

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)

        // ---------------- PROJECT SCREEN-SPACE LABELS (throttled ~20 Hz) ----------------
        val vpSig = camAz + camPol + camR + camTx + camTz + (if (showLabels) 100f else 0f)
        if (nowSys - lastLabelPushMs > 55L || abs(vpSig - lastVpPushSig) > 0.002f) {
            lastLabelPushMs = nowSys
            lastVpPushSig = vpSig
            pushLabels(sc, opPos)
        }
    }

    private fun pushLabels(sc: WtpScene, opPos: WorkerPose) {
        if (!showLabels) {
            onLabelsUpdated(emptyList())
            return
        }
        val list = ArrayList<ScreenLabel>(28)

        // 1. Selected pump badge (highest priority)
        selectedPumpKey?.let { key ->
            val h = sc.pumpHandles.firstOrNull { it.key == key }
            if (h != null) {
                project(h.focus.x, h.focus.y + 1.85f, h.focus.z)?.let { (sx, sy) ->
                    val st = pumpStates[key] ?: PumpState()
                    val statusText = when {
                        !st.known -> "OFFLINE"
                        st.isActiveTrip -> "TRIP"
                        st.isActiveRun -> "RUN"
                        else -> "STOP"
                    }
                    val bg = when {
                        st.isActiveTrip -> 0xE6DC2626
                        st.isActiveRun -> 0xE615803D
                        else -> 0xE6475569
                    }
                    list.add(
                        ScreenLabel(
                            id = "sel_$key",
                            text = key,
                            subText = statusText,
                            x = sx, y = sy,
                            bgArgb = bg, fgArgb = 0xFFFFFFFF,
                            kind = ScreenLabelKind.SELECTED_PUMP,
                            priority = 100,
                            pumpKey = key
                        )
                    )
                }
            }
        }

        // 2. Active shift operator badge
        project(opPos.x, opPos.y + 2.35f, opPos.z)?.let { (sx, sy) ->
            list.add(
                ScreenLabel(
                    id = "op_active",
                    text = dutyName,
                    x = sx, y = sy,
                    bgArgb = dutyColorHex, fgArgb = 0xFFFFFFFF,
                    kind = ScreenLabelKind.OPERATOR,
                    priority = 90
                )
            )
        }

        // 3. Pumps for active area
        val areaKeys = if (activeArea == Area.WWT) {
            setOf("INF1", "INF2", "PIT1", "PIT2", "SEC1", "SEC2")
        } else {
            setOf("SUM1", "SUM2", "SUM3", "SUM4", "DIS1", "DIS2", "UV1", "UV2")
        }
        sc.pumpHandles.forEach { h ->
            if (h.key !in areaKeys || h.key == selectedPumpKey) return@forEach
            val st = pumpStates[h.key] ?: PumpState()
            project(h.focus.x, h.focus.y + 1.35f, h.focus.z)?.let { (sx, sy) ->
                val dot = when {
                    st.isActiveTrip -> 0xFFEF4444
                    st.isActiveRun -> 0xFF22C55E
                    else -> 0xFF94A3B8
                }
                list.add(
                    ScreenLabel(
                        id = "p_${h.key}",
                        text = h.key,
                        x = sx, y = sy,
                        bgArgb = if (st.isActiveTrip) 0xE6B91C1C else 0xD90F172A,
                        fgArgb = 0xFFFFFFFF,
                        kind = ScreenLabelKind.PUMP,
                        priority = if (st.isActiveTrip) 88 else 70,
                        pumpKey = h.key,
                        dotArgb = dot
                    )
                )
            }
        }

        // 4. Facility landmark labels
        sc.labelAnchors.forEach { la ->
            if (la.areaOnly != null && la.areaOnly != activeArea) return@forEach
            project(la.pos.x, la.pos.y, la.pos.z)?.let { (sx, sy) ->
                list.add(
                    ScreenLabel(
                        id = la.id,
                        text = la.text,
                        x = sx, y = sy,
                        bgArgb = (0xD9000000L or (la.bgHex.toLong() and 0xFFFFFFL)),
                        fgArgb = (0xFF000000L or (la.fgHex.toLong() and 0xFFFFFFL)),
                        kind = ScreenLabelKind.FACILITY,
                        priority = if (la.id == "l_river" || la.id == "l_indofood") 55 else 45
                    )
                )
            }
        }

        onLabelsUpdated(list)
    }

    private fun project(wx: Float, wy: Float, wz: Float): Pair<Float, Float>? {
        tmpVec[0] = wx; tmpVec[1] = wy; tmpVec[2] = wz; tmpVec[3] = 1f
        Matrix.multiplyMV(outVec, 0, viewProjM, 0, tmpVec, 0)
        val w = outVec[3]
        if (w <= 0.1f) return null
        val ndcX = outVec[0] / w
        val ndcY = outVec[1] / w
        if (ndcX < -1.05f || ndcX > 1.05f || ndcY < -1.05f || ndcY > 1.05f) return null
        val sx = (ndcX * 0.5f + 0.5f) * viewW
        val sy = (1f - (ndcY * 0.5f + 0.5f)) * viewH
        return sx to sy
    }

    private fun isOn(key: String): Boolean = pumpStates[key]?.isActiveRun == true

    private fun drawShadowId(mesh: GlMesh) {
        Matrix.setIdentityM(modelM, 0)
        GLES30.glUniformMatrix4fv(sModel, 1, false, modelM, 0)
        mesh.draw()
    }

    private fun drawShadowM(mesh: GlMesh) {
        GLES30.glUniformMatrix4fv(sModel, 1, false, modelM, 0)
        mesh.draw()
    }

    private fun drawLit(
        mesh: GlMesh,
        texId: Int,
        rough: Float,
        metal: Float,
        tint: FloatArray = whiteRgb,
        emissive: FloatArray = blackRgb,
        alpha: Float = 1f,
        wind: Float = 0f,
        model: FloatArray? = null,
        uvOffsetSet: Boolean = false
    ) {
        if (model == null) {
            Matrix.setIdentityM(modelM, 0)
            GLES30.glUniformMatrix4fv(lModel, 1, false, modelM, 0)
        } else {
            GLES30.glUniformMatrix4fv(lModel, 1, false, model, 0)
        }
        if (!uvOffsetSet) {
            GLES30.glUniform2f(lUvOff, 0f, 0f)
        }
        GLES30.glUniform1f(lWind, wind)
        GLES30.glUniform1f(lRough, rough)
        GLES30.glUniform1f(lMetal, metal)
        GLES30.glUniform3fv(lTint, 1, tint, 0)
        GLES30.glUniform3fv(lEmissive, 1, emissive, 0)
        GLES30.glUniform1f(lAlpha, alpha)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        mesh.draw()
    }

    private fun drawUnlit(
        mesh: GlMesh,
        texId: Int,
        tint: FloatArray,
        alpha: Float,
        model: FloatArray
    ) {
        GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
        GLES30.glUniform3fv(uTint, 1, tint, 0)
        GLES30.glUniform1f(uAlpha, alpha)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        mesh.draw()
    }

    private fun setTransRot(x: Float, y: Float, z: Float, deg: Float, rx: Float, ry: Float, rz: Float) {
        Matrix.setIdentityM(modelM, 0)
        Matrix.translateM(modelM, 0, x, y, z)
        if (deg != 0f) Matrix.rotateM(modelM, 0, deg, rx, ry, rz)
    }

    private fun setTruckMatrix(pose: WorkerPose) {
        Matrix.setIdentityM(modelM, 0)
        Matrix.translateM(modelM, 0, pose.x, pose.y, pose.z)
        Matrix.rotateM(modelM, 0, pose.yawDeg, 0f, 1f, 0f)
    }

    private fun drawPatrolWorker(mesh: GlMesh, texId: Int, path: List<Vec3f>, u: Float, phase: Float) {
        val pose = sampleLoop(path, u)
        val bob = abs(sin(elapsed * 5.2f + phase)) * 0.07f
        Matrix.setIdentityM(modelM, 0)
        Matrix.translateM(modelM, 0, pose.x, pose.y + bob, pose.z)
        Matrix.rotateM(modelM, 0, pose.yawDeg, 0f, 1f, 0f)
        drawLit(mesh, texId, rough = 0.72f, metal = 0f, model = modelM)
    }

    private data class WorkerPose(val x: Float, val y: Float, val z: Float, val yawDeg: Float)

    private fun sampleLoop(pts: List<Vec3f>, u: Float): WorkerPose {
        val n = pts.size
        val scaled = ((u % 1f) + 1f) % 1f * n
        val idx = scaled.toInt() % n
        val next = (idx + 1) % n
        val f = scaled - scaled.toInt()
        val a = pts[idx]
        val b = pts[next]
        val x = a.x + (b.x - a.x) * f
        val y = a.y + (b.y - a.y) * f
        val z = a.z + (b.z - a.z) * f
        val yawDeg = atan2(-(b.z - a.z), b.x - a.x) * 180f / PI.toFloat()
        return WorkerPose(x, y, z, yawDeg)
    }

    private fun computeOperatorPosition(): WorkerPose {
        val path = if (activeArea == Area.WWT) {
            listOf(Vec3f(-6f, 0.02f, -33.5f), Vec3f(14f, 0.02f, -33.5f), Vec3f(14f, 0.02f, -21f), Vec3f(-6f, 0.02f, -21f))
        } else {
            listOf(Vec3f(-11f, 0.02f, 1.5f), Vec3f(15f, 0.02f, 1.5f), Vec3f(15f, 0.02f, 13.5f), Vec3f(-11f, 0.02f, 13.5f))
        }
        return sampleLoop(path, (elapsed * 0.036f) % 1f)
    }

    private fun sampleFlowPoint(fl: FlowSegment, u: Float): Vec3f {
        val dist = u.coerceIn(0f, 1f) * fl.totalLen
        for (i in 0 until fl.pts.size - 1) {
            val d0 = fl.cumLen[i]
            val d1 = fl.cumLen[i + 1]
            if (dist <= d1 || i == fl.pts.size - 2) {
                val segLen = max(0.0001f, d1 - d0)
                val f = ((dist - d0) / segLen).coerceIn(0f, 1f)
                return Vec3f.lerp(fl.pts[i], fl.pts[i + 1], f)
            }
        }
        return fl.pts.last()
    }

    private fun resolveHour(): Float = when (todMode) {
        TodMode.PAGI -> 8.5f
        TodMode.SIANG -> 13.0f
        TodMode.SORE -> 17.5f
        TodMode.MALAM -> 21.5f
        TodMode.AUTO -> {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f + cal.get(Calendar.SECOND) / 3600f
        }
    }

    private data class EnvParams(
        val label: String,
        val nightK: Float,
        val lightInt: Float,
        val hemiInt: Float,
        val exposure: Float,
        val sunAmt: Float,
        val moonAmt: Float,
        val starsAmt: Float,
        val glowAmt: Float
    )

    private fun computeEnvironment(h: Float): EnvParams {
        val t = ((h % 24f) + 24f) % 24f
        val nightK = when {
            t < 5.0f || t >= 19.2f -> 1f
            t < 6.4f -> 1f - smoothstep(5.0f, 6.4f, t)
            t > 17.3f -> smoothstep(17.3f, 19.2f, t)
            else -> 0f
        }
        val dawnK = if (t in 5.0f..7.8f) 1f - abs(t - 6.2f) / 1.8f else 0f
        val duskK = if (t in 16.4f..19.0f) 1f - abs(t - 17.6f) / 1.4f else 0f
        val goldenK = max(0f, max(dawnK, duskK)).coerceIn(0f, 1f)
        val dayK = (1f - nightK).coerceIn(0f, 1f)

        val label = when {
            t < 5.4f || t >= 18.42f -> "Malam"
            t < 10.5f -> "Pagi"
            t < 15.5f -> "Siang"
            else -> "Sore"
        }

        // Sun & moon orbital directions
        val sunAngle = ((t - 6f) / 12f) * PI.toFloat()
        sunDir[0] = -cos(sunAngle) * 0.85f
        sunDir[1] = sin(sunAngle).coerceAtLeast(-0.3f)
        sunDir[2] = 0.42f
        norm3(sunDir)

        val moonAngle = ((t - 18f) / 12f) * PI.toFloat()
        moonDir[0] = -cos(moonAngle) * 0.72f
        moonDir[1] = max(0.28f, sin(moonAngle))
        moonDir[2] = -0.38f
        norm3(moonDir)

        if (nightK < 0.55f) {
            lightDir[0] = sunDir[0]
            lightDir[1] = max(0.28f, sunDir[1])
            lightDir[2] = sunDir[2]
        } else {
            lightDir[0] = moonDir[0]
            lightDir[1] = max(0.36f, moonDir[1])
            lightDir[2] = moonDir[2]
        }
        norm3(lightDir)

        // Atmospheric colors blended smoothly between night, golden hour, and crisp midday
        mix3(zenCol, 0x0A1530, 0x2E74C8, dayK)
        blend3Hex(zenCol, 0x4D4D88, goldenK * 0.55f)

        mix3(horCol, 0x162442, 0xB8D6F0, dayK)
        blend3Hex(horCol, 0xF29F67, goldenK * 0.68f)

        mix3(gndCol, 0x0B1018, 0x4C5C48, dayK)
        mix3(cloudCol, 0x243350, 0xF6F8FC, dayK)
        blend3Hex(cloudCol, 0xFFD2A6, goldenK * 0.62f)

        mix3(fogCol, 0x142038, 0xB8D4EC, dayK)
        blend3Hex(fogCol, 0xE6A078, goldenK * 0.52f)

        mix3(sunCol, 0xFFD0A0, 0xFFF7E4, dayK)
        blend3Hex(sunCol, 0xFF9E58, goldenK * 0.7f)

        mix3(lightCol, 0x8BA8E0, 0xFFF4DC, dayK)
        blend3Hex(lightCol, 0xFFB072, goldenK * 0.65f)

        mix3(hemiSkyCol, 0x3A5488, 0xA8D4FF, dayK)
        mix3(hemiGndCol, 0x1E2630, 0x5C6848, dayK)

        return EnvParams(
            label = label,
            nightK = nightK,
            lightInt = 0.62f + dayK * 1.48f - goldenK * 0.15f,
            hemiInt = 0.42f + dayK * 0.36f,
            exposure = 1.08f + nightK * 0.22f,
            sunAmt = smoothstep(-0.08f, 0.22f, sunDir[1]),
            moonAmt = smoothstep(0.18f, 0.7f, nightK),
            starsAmt = smoothstep(0.32f, 0.9f, nightK),
            glowAmt = 0.3f + goldenK * 0.7f
        )
    }

    private fun mix3(out: FloatArray, aHex: Int, bHex: Int, t: Float) {
        val k = t.coerceIn(0f, 1f)
        val ar = ((aHex shr 16) and 0xFF) / 255f
        val ag = ((aHex shr 8) and 0xFF) / 255f
        val ab = (aHex and 0xFF) / 255f
        val br = ((bHex shr 16) and 0xFF) / 255f
        val bg = ((bHex shr 8) and 0xFF) / 255f
        val bb = (bHex and 0xFF) / 255f
        out[0] = ar + (br - ar) * k
        out[1] = ag + (bg - ag) * k
        out[2] = ab + (bb - ab) * k
    }

    private fun blend3Hex(out: FloatArray, hex: Int, t: Float) {
        val k = t.coerceIn(0f, 1f)
        val r = ((hex shr 16) and 0xFF) / 255f
        val g = ((hex shr 8) and 0xFF) / 255f
        val b = (hex and 0xFF) / 255f
        out[0] = out[0] + (r - out[0]) * k
        out[1] = out[1] + (g - out[1]) * k
        out[2] = out[2] + (b - out[2]) * k
    }

    private fun norm3(v: FloatArray) {
        val l = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (l > 1e-6f) {
            v[0] /= l; v[1] /= l; v[2] /= l
        }
    }

    companion object {
        fun presetsFor(area: Area): List<CameraPreset3D> {
            val zOff = if (area == Area.WWT) -32f else 3f
            val rDef = if (area == Area.WWT) 49f else 38f
            return listOf(
                CameraPreset3D("miring", "Miring", Vec3f(2f, 1.4f, zOff), rDef, 0.52f, 0.94f),
                CameraPreset3D("penuh", "Penuh", Vec3f(0f, 1f, -6f), 92f, 0.36f, 0.92f),
                CameraPreset3D("atas", "Atas", Vec3f(2f, 0.5f, zOff), rDef * 1.18f, 0.04f, 0.22f),
                CameraPreset3D("dekat", "Dekat", Vec3f(if (area == Area.WWT) -2f else 4f, 1.4f, zOff), 24f, 0.58f, 1.05f),
                CameraPreset3D("sungai", "Sungai", Vec3f(28f, 1.2f, -14f), 36f, -0.78f, 1.06f)
            )
        }
    }
}
