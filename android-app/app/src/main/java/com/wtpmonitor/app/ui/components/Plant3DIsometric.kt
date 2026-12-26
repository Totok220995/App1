package com.wtpmonitor.app.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtpmonitor.app.data.Area
import com.wtpmonitor.app.data.PlantCatalog
import com.wtpmonitor.app.data.PumpState
import com.wtpmonitor.app.data.ShiftSchedule
import com.wtpmonitor.app.data.TodMode
import com.wtpmonitor.app.ui.theme.WtpColors
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class ZoneDef(
    val id: String,
    val name: String,
    val short: String,
    val keys: List<String>,
    val cx: Float,
    val cz: Float,
    val w: Float,
    val d: Float,
    val color: Color,
    val camZoom: Float = 1.0f,
    val camAz: Float = 0.45f,
    val camPol: Float = 0.92f
)

private val COMMON_ZONES = listOf(
    ZoneDef("kantor", "Kantor", "Kantor", emptyList(), -4f, 30f, 18f, 12f, Color(0xFF2F86EE), 1.0f),
    ZoneDef("parkir", "Parkiran", "Parkir", emptyList(), 18f, 31f, 20f, 13f, Color(0xFF6B7A90), 0.95f),
    ZoneDef("pos", "Pos Satpam", "Satpam", emptyList(), -23f, 38f, 7f, 7f, Color(0xFFD6479A), 1.3f),
    ZoneDef("panel", "Ruang Panel", "Panel", emptyList(), -27f, -9f, 10f, 8f, Color(0xFFE08A1E), 1.25f),
    ZoneDef("chem", "Gudang Chemical", "Chemical", emptyList(), -28f, 12f, 12f, 10f, Color(0xFF12A98A), 1.15f)
)

private val UTL_ZONES = listOf(
    ZoneDef("sumur", "Area Sumur", "Sumur", listOf("SUM1", "SUM2", "SUM3", "SUM4"), -4.5f, -3f, 14.5f, 7f, Color(0xFF2F86EE), 1.45f),
    ZoneDef("dist", "Tanki Distribusi", "Distribusi", listOf("DIS1", "DIS2"), 10.5f, -3f, 15.5f, 8.8f, Color(0xFF12A98A), 1.4f),
    ZoneDef("uv", "Area WTP UV", "WTP UV", listOf("UV1", "UV2"), 1.5f, 9f, 22f, 7.6f, Color(0xFF6A5BE2), 1.3f)
) + COMMON_ZONES

private val WWT_ZONES = listOf(
    ZoneDef("inf", "Influent & Screening", "Influent", listOf("INF1", "INF2"), -4.5f, -38f, 19f, 9f, Color(0xFF2F86EE), 1.3f),
    ZoneDef("pit", "Primary & Pump Pit", "Primary · Pit", listOf("PIT1", "PIT2"), 11.5f, -38f, 13f, 9f, Color(0xFF12A98A), 1.4f),
    ZoneDef("eq", "Bak Ekualisasi", "Ekualisasi", emptyList(), 22f, -38f, 6.5f, 6f, Color(0xFFE08A1E), 1.6f),
    ZoneDef("bio", "Biologis / Aerasi", "Aerasi", emptyList(), -5f, -26f, 12f, 7f, Color(0xFF6A5BE2), 1.4f),
    ZoneDef("sec", "Secondary & RAS", "Secondary", listOf("SEC1", "SEC2"), 5f, -24f, 10f, 10f, Color(0xFFD6479A), 1.45f),
    ZoneDef("eff", "Effluent & Sungai", "Effluent", emptyList(), 19f, -26f, 14f, 8f, Color(0xFF12A98A), 1.35f)
) + COMMON_ZONES

private data class PumpPos3D(val key: String, val x: Float, val z: Float, val isWell: Boolean = false)

private val PUMP_POS_3D = listOf(
    PumpPos3D("SUM1", -10f, -3f, true),
    PumpPos3D("SUM2", -6.6f, -3f, true),
    PumpPos3D("SUM3", -3.2f, -3f, true),
    PumpPos3D("SUM4", 0.2f, -3f, true),
    PumpPos3D("DIS1", 10.5f, -5.2f),
    PumpPos3D("DIS2", 10.5f, -0.8f),
    PumpPos3D("UV1", -1.2f, 7.6f),
    PumpPos3D("UV2", -1.2f, 10.4f),
    PumpPos3D("INF1", -3.8f, -39.6f),
    PumpPos3D("INF2", -3.8f, -36.4f),
    PumpPos3D("PIT1", 15.5f, -39.6f),
    PumpPos3D("PIT2", 15.5f, -36.4f),
    PumpPos3D("SEC1", 1.5f, -22.2f),
    PumpPos3D("SEC2", 1.5f, -20.2f)
)

/**
 * Pure native Jetpack Compose 3D-projected isometric plant view (ZERO WebView / HTML).
 * Renders tanks, basins, pipes, river, buildings, moving PPLI truck, rotating clarifiers,
 * day/night lighting, and patrolling shift operators directly on Android Canvas.
 */
@Composable
fun Plant3DIsometric(
    area: Area,
    pumps: Map<String, PumpState>,
    todMode: TodMode,
    nowMillis: Long,
    onTodChange: (TodMode) -> Unit,
    onOpenShiftSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val zones = if (area == Area.WWT) WWT_ZONES else UTL_ZONES
    var selectedZoneId by remember(area) { mutableStateOf<String?>(null) }
    var selectedPumpKey by remember(area) { mutableStateOf<String?>(null) }
    var showLabels by remember { mutableStateOf(true) }
    var xrayPipes by remember { mutableStateOf(false) }
    var showTodMenu by remember { mutableStateOf(false) }

    // Camera state (orbit azimuth, elevation, zoom, target)
    var az by remember { mutableFloatStateOf(0.42f) }
    var pol by remember { mutableFloatStateOf(0.95f) }
    var zoom by remember { mutableFloatStateOf(1.05f) }
    var targetX by remember { mutableFloatStateOf(if (area == Area.WWT) 2f else 3f) }
    var targetZ by remember { mutableFloatStateOf(if (area == Area.WWT) -29f else 2f) }

    LaunchedEffect(area) {
        selectedZoneId = null
        selectedPumpKey = null
        if (area == Area.WWT) {
            targetX = 2f; targetZ = -29f; zoom = 0.92f; az = 0.35f; pol = 0.95f
        } else {
            targetX = 3f; targetZ = 2f; zoom = 1.25f; az = 0.45f; pol = 0.96f
        }
    }

    val anim = rememberInfiniteTransition(label = "plant3d")
    val animT by anim.animateFloat(
        initialValue = 0f,
        targetValue = 62.83185f,
        animationSpec = infiniteRepeatable(
            animation = tween(62832, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    // Compute lighting hour (0..24) from TodMode or device clock
    val hour = remember(todMode, nowMillis) {
        when (todMode) {
            TodMode.PAGI -> 7.25f
            TodMode.SIANG -> 12.0f
            TodMode.SORE -> 16.75f
            TodMode.MALAM -> 21.0f
            TodMode.AUTO -> {
                val c = Calendar.getInstance().apply { timeInMillis = nowMillis }
                c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f
            }
        }
    }
    val isNight = hour >= 18.5f || hour < 5.2f
    val isDusk = (hour in 5.2f..7.5f) || (hour in 16.2f..18.5f)
    val phaseLabel = when {
        hour < 5f || hour >= 18.25f -> "Malam"
        hour < 10.5f -> "Pagi"
        hour < 15f -> "Siang"
        else -> "Sore"
    }

    val skyTop = when {
        isNight -> Color(0xFF060B18)
        isDusk -> Color(0xFF3A5289)
        else -> Color(0xFF4A82CC)
    }
    val skyBottom = when {
        isNight -> Color(0xFF142038)
        isDusk -> Color(0xFFE8A068)
        else -> Color(0xFFBBD7F2)
    }
    val groundBase = when {
        isNight -> Color(0xFF233223)
        isDusk -> Color(0xFF4E6235)
        else -> Color(0xFF5D7A40)
    }

    val curDuty = remember(area, nowMillis) { ShiftSchedule.dutyAt(area, nowMillis) }
    val screenPumpHitPoints = remember { mutableListOf<Pair<String, Offset>>() }

    fun applyPreset(preset: String) {
        selectedZoneId = null
        selectedPumpKey = null
        when (preset) {
            "miring" -> {
                if (area == Area.WWT) { targetX = 2f; targetZ = -29f; zoom = 0.92f; az = 0.35f; pol = 0.95f }
                else { targetX = 3f; targetZ = 2f; zoom = 1.25f; az = 0.45f; pol = 0.96f }
            }
            "penuh" -> { targetX = -4f; targetZ = -2f; zoom = 0.56f; az = 0.3f; pol = 0.85f }
            "atas" -> {
                if (area == Area.WWT) { targetX = 2f; targetZ = -29f; zoom = 0.88f } else { targetX = 3f; targetZ = 2f; zoom = 1.2f }
                az = 0f; pol = 0.25f
            }
            "dekat" -> {
                if (area == Area.WWT) { targetX = 6f; targetZ = -34f; zoom = 1.65f; az = 0.3f; pol = 0.95f }
                else { targetX = 9f; targetZ = -2f; zoom = 1.85f; az = 0.5f; pol = 0.95f }
            }
            "sungai" -> {
                targetX = 29f; targetZ = if (area == Area.WWT) -22f else -8f; zoom = 1.65f; az = -0.55f; pol = 0.98f
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(470.dp)
            .background(Brush.verticalGradient(listOf(skyTop, skyBottom)))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        az -= dragAmount.x * 0.007f
                        pol = (pol - dragAmount.y * 0.005f).coerceIn(0.22f, 1.32f)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val hit = screenPumpHitPoints.minByOrNull {
                            hypot(it.second.x - tapOffset.x, it.second.y - tapOffset.y)
                        }
                        if (hit != null && hypot(hit.second.x - tapOffset.x, hit.second.y - tapOffset.y) < 38f) {
                            selectedPumpKey = hit.first
                            selectedZoneId = null
                        } else {
                            selectedPumpKey = null
                        }
                    }
                }
        ) {
            screenPumpHitPoints.clear()
            val w = size.width
            val h = size.height
            val scale = (minOf(w, h) / 42f) * zoom
            val cosA = cos(az)
            val sinA = sin(az)
            val sinP = sin(pol)
            val cosP = cos(pol)

            fun project(x: Float, y: Float, z: Float): Offset {
                val dx = x - targetX
                val dz = z - targetZ
                val rx = dx * cosA - dz * sinA
                val rz = dx * sinA + dz * cosA
                val sy = rz * cosP - y * sinP
                return Offset(w / 2f + rx * scale, h * 0.56f + sy * scale)
            }

            fun shade(c: Color, factor: Float): Color {
                val light = if (isNight) 0.58f else if (isDusk) 0.88f else 1.0f
                val k = (factor * light).coerceIn(0f, 1.25f)
                return Color(
                    (c.red * k).coerceIn(0f, 1f),
                    (c.green * k).coerceIn(0f, 1f),
                    (c.blue * k).coerceIn(0f, 1f),
                    c.alpha
                )
            }

            fun drawQuad(pts: List<Vec3>, color: Color, strokeColor: Color? = null) {
                val p = Path().apply {
                    pts.forEachIndexed { idx, v ->
                        val o = project(v.x, v.y, v.z)
                        if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                    }
                    close()
                }
                drawPath(p, color = color)
                if (strokeColor != null) {
                    drawPath(p, color = strokeColor, style = Stroke(width = 1f))
                }
            }

            fun drawBox3D(cx: Float, cz: Float, bw: Float, bh: Float, bd: Float, topCol: Color, sideCol: Color = topCol, yBase: Float = 0f) {
                val x0 = cx - bw / 2f; val x1 = cx + bw / 2f
                val z0 = cz - bd / 2f; val z1 = cz + bd / 2f
                val y0 = yBase; val y1 = yBase + bh
                drawQuad(listOf(Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(x1, y1, z1), Vec3(x0, y1, z1)), shade(sideCol, 0.84f))
                drawQuad(listOf(Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0)), shade(sideCol, 0.72f))
                drawQuad(listOf(Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(x0, y1, z1), Vec3(x0, y1, z0)), shade(sideCol, 0.78f))
                drawQuad(listOf(Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y1, z0), Vec3(x0, y1, z0)), shade(sideCol, 0.68f))
                drawQuad(listOf(Vec3(x0, y1, z0), Vec3(x1, y1, z0), Vec3(x1, y1, z1), Vec3(x0, y1, z1)), shade(topCol, 1.0f), Color.Black.copy(alpha = 0.08f))
            }

            fun drawCylTank(cx: Float, cz: Float, r: Float, ht: Float, bodyCol: Color, topCol: Color) {
                val steps = 16
                val topPts = (0 until steps).map { i ->
                    val a = i * (2f * PI.toFloat() / steps)
                    project(cx + cos(a) * r, ht, cz + sin(a) * r)
                }
                val botPts = (0 until steps).map { i ->
                    val a = i * (2f * PI.toFloat() / steps)
                    project(cx + cos(a) * r, 0f, cz + sin(a) * r)
                }
                val bodyPath = Path().apply {
                    for (i in 0 until steps) {
                        val n = (i + 1) % steps
                        moveTo(botPts[i].x, botPts[i].y)
                        lineTo(botPts[n].x, botPts[n].y)
                        lineTo(topPts[n].x, topPts[n].y)
                        lineTo(topPts[i].x, topPts[i].y)
                        close()
                    }
                }
                drawPath(bodyPath, shade(bodyCol, 0.86f))
                val topPath = Path().apply {
                    topPts.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
                    close()
                }
                drawPath(topPath, shade(topCol, 1.02f))
                drawPath(topPath, Color.Black.copy(alpha = 0.14f), style = Stroke(width = 1.2f))
            }

            fun drawPipe3D(pts: List<Vec3>, active: Boolean, isWaste: Boolean = false) {
                val baseColor = when {
                    xrayPipes -> Color(0xFF4CA6FF).copy(alpha = 0.35f)
                    active -> Color(0xFF2F86EE)
                    isWaste -> Color(0xFF56685A)
                    else -> Color(0xFF8C9EB5)
                }
                val path = Path().apply {
                    pts.forEachIndexed { i, v ->
                        val o = project(v.x, v.y, v.z)
                        if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                    }
                }
                drawPath(path, baseColor, style = Stroke(width = maxOf(2f, scale * 0.24f), cap = StrokeCap.Round))
                if (active) {
                    val segCount = pts.size - 1
                    val u = ((animT * 0.45f) % 1f) * segCount
                    val si = u.toInt().coerceIn(0, segCount - 1)
                    val f = u - si
                    val a = pts[si]; val b = pts[si + 1]
                    val pulsePos = project(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, a.z + (b.z - a.z) * f)
                    drawCircle(Color(0xFF9BE7FF), radius = maxOf(2.5f, scale * 0.22f), center = pulsePos)
                }
            }

            fun isOn(key: String) = pumps[key]?.isActiveRun == true

            // Night stars
            if (isNight) {
                for (i in 0 until 26) {
                    val sx = ((i * 73) % 100) / 100f * w
                    val sy = ((i * 37) % 34) / 100f * h
                    drawCircle(Color.White.copy(alpha = 0.45f + 0.35f * sin(animT + i)), 1.6f, Offset(sx, sy))
                }
            }

            // Ground plane
            drawQuad(
                listOf(Vec3(-60f, -0.05f, -62f), Vec3(48f, -0.05f, -62f), Vec3(48f, -0.05f, 48f), Vec3(-60f, -0.05f, 48f)),
                groundBase
            )

            // Main road
            drawQuad(
                listOf(Vec3(-46f, 0f, 1.1f), Vec3(22f, 0f, 1.1f), Vec3(22f, 0f, 4.1f), Vec3(-46f, 0f, 4.1f)),
                shade(Color(0xFF3D4045), 1.0f)
            )
            drawQuad(
                listOf(Vec3(-18.5f, 0f, -39f), Vec3(-15.5f, 0f, -39f), Vec3(-15.5f, 0f, 44f), Vec3(-18.5f, 0f, 44f)),
                shade(Color(0xFF3D4045), 1.0f)
            )

            // River ribbon (curved along x = 31 + 3*sin(z/14))
            val riverLeft = mutableListOf<Offset>()
            val riverRight = mutableListOf<Offset>()
            var rz = -56f
            while (rz <= 44f) {
                val cx = 31f + 3f * sin(rz / 14f)
                val hw = 3.2f + 0.5f * sin(rz / 9f)
                riverLeft.add(project(cx - hw, 0.02f, rz))
                riverRight.add(project(cx + hw, 0.02f, rz))
                rz += 4f
            }
            val riverPath = Path().apply {
                riverLeft.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
                riverRight.reversed().forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(riverPath, if (isNight) Color(0xFF14354F) else Color(0xFF28738E))

            // Swimming fish dots
            for (i in 0 until 6) {
                val fz = -34f + (((animT * 2.2f + i * 7f) % 38f))
                val fx = 31f + 3f * sin(fz / 14f) + sin(animT * 1.4f + i) * 1.6f
                drawCircle(Color(0xFFFF8A2E), maxOf(1.8f, scale * 0.18f), project(fx, 0.08f, fz))
            }

            // Wooden bridge at z=10
            val brX = 31f + 3f * sin(10f / 14f)
            drawBox3D(brX, 10f, 10.6f, 0.5f, 1.9f, Color(0xFF7A5530), Color(0xFF5D3E20))

            // Ground pads
            drawQuad(listOf(Vec3(-11.6f, 0.03f, -6.3f), Vec3(2.2f, 0.03f, -6.3f), Vec3(2.2f, 0.03f, 0.3f), Vec3(-11.6f, 0.03f, 0.3f)), shade(Color(0xFF9FB2C9), 1f))
            drawQuad(listOf(Vec3(3f, 0.03f, -7.3f), Vec3(18.5f, 0.03f, -7.3f), Vec3(18.5f, 0.03f, 1.3f), Vec3(3f, 0.03f, 1.3f)), shade(Color(0xFF95B8A8), 1f))
            drawQuad(listOf(Vec3(-9.5f, 0.03f, 5.3f), Vec3(12.5f, 0.03f, 5.3f), Vec3(12.5f, 0.03f, 12.7f), Vec3(-9.5f, 0.03f, 12.7f)), shade(Color(0xFFB3B0D4), 1f))
            drawQuad(listOf(Vec3(-14.5f, 0.03f, -41.5f), Vec3(25.5f, 0.03f, -41.5f), Vec3(25.5f, 0.03f, -32.5f), Vec3(-14.5f, 0.03f, -32.5f)), shade(Color(0xFF9FB2C9), 1f))
            drawQuad(listOf(Vec3(-11.5f, 0.03f, -31.1f), Vec3(19.5f, 0.03f, -31.1f), Vec3(19.5f, 0.03f, -18.4f), Vec3(-11.5f, 0.03f, -18.4f)), shade(Color(0xFF95B8A8), 1f))

            // Highlight selected zone
            zones.firstOrNull { it.id == selectedZoneId }?.let { z ->
                val pulse = 0.22f + 0.14f * sin(animT * 3f)
                drawQuad(
                    listOf(
                        Vec3(z.cx - z.w / 2f, 0.12f, z.cz - z.d / 2f),
                        Vec3(z.cx + z.w / 2f, 0.12f, z.cz - z.d / 2f),
                        Vec3(z.cx + z.w / 2f, 0.12f, z.cz + z.d / 2f),
                        Vec3(z.cx - z.w / 2f, 0.12f, z.cz + z.d / 2f)
                    ),
                    z.color.copy(alpha = pulse),
                    z.color
                )
            }

            // Facilities (Kantor, Factory, Gudang Chemical, Ruang Panel, Pos Satpam, Parkir)
            drawBox3D(-22.5f, -38f, 8f, 4f, 6f, Color(0xFF4A5568), Color(0xFFECE8DE))
            drawBox3D(-4f, 29f, 13f, 5.4f, 7f, Color(0xFF4A5568), if (isNight) Color(0xFFBDC6D1) else Color(0xFFECE8DE))
            drawBox3D(-23f, 38f, 3.4f, 2.8f, 3.4f, Color(0xFF4A5568), Color(0xFFECE8DE))
            drawBox3D(-27f, -9f, 7f, 3.4f, 5f, Color(0xFF4A5568), Color(0xFFE5DFCE))
            drawBox3D(-29f, 11f, 7.5f, 3.8f, 6f, Color(0xFF4A5568), Color(0xFFE0EBDF))
            drawQuad(listOf(Vec3(8.5f, 0.04f, 25f), Vec3(27.5f, 0.04f, 25f), Vec3(27.5f, 0.04f, 37f), Vec3(8.5f, 0.04f, 37f)), Color(0xFF3D4045))

            // WWT basins & tanks (shifted by WD=-10)
            drawBox3D(-9f, -38f, 4.2f, 1.5f, 3.2f, Color(0xFF6B5A3A), Color(0xFFAAA8A1))
            drawCylTank(7.5f, -38f, 1.9f, 3.6f, Color(0xFFB9C0C8), Color(0xFF4C6650))
            drawBox3D(12f, -38f, 3f, 1.8f, 4.2f, Color(0xFF6B5A3A), Color(0xFFAAA8A1))
            drawBox3D(22f, -38f, 4.2f, 1.5f, 3.2f, Color(0xFF6B5A3A), Color(0xFFAAA8A1))
            drawBox3D(-5f, -26f, 10f, 1.6f, 5f, Color(0xFF5A3F22), Color(0xFFAAA8A1))
            drawCylTank(7f, -26f, 2.3f, 3.6f, Color(0xFFB9C0C8), Color(0xFF4C6650))
            drawCylTank(12.5f, -26f, 1.1f, 2.6f, Color(0xFFB9C0C8), Color(0xFF2F7F9E))
            drawBox3D(17.2f, -26f, 2.2f, 1f, 1.6f, Color(0xFF6B7A90), Color(0xFFAAA8A1))

            // Rotating clarifier arms
            val armAngle = animT * 0.45f
            listOf(Triple(7.5f, -38f, 1.8f), Triple(7f, -26f, 2.2f)).forEach { (cx, cz, rad) ->
                val a = project(cx + cos(armAngle) * rad, 3.85f, cz + sin(armAngle) * rad)
                val b = project(cx - cos(armAngle) * rad, 3.85f, cz - sin(armAngle) * rad)
                drawLine(Color(0xFFE8B21C), a, b, strokeWidth = maxOf(2f, scale * 0.18f))
            }

            // Aeration bubbles when PIT1 or PIT2 running
            if (isOn("PIT1") || isOn("PIT2")) {
                for (i in 0 until 12) {
                    val bx = -8.6f + (i % 5) * 1.8f + sin(animT * 3f + i) * 0.25f
                    val bz = -26f + (if (i % 2 == 0) 1.0f else -1.0f) + cos(animT * 2.5f + i) * 0.2f
                    drawCircle(Color(0xFFFFF5DC).copy(alpha = 0.75f), maxOf(1.5f, scale * 0.16f), project(bx, 1.72f, bz))
                }
            }

            // Utility wells, tanks & UV filter
            listOf(-10f, -6.6f, -3.2f, 0.2f).forEach { wx ->
                drawBox3D(wx, -3f, 2.2f, 1.2f, 2.2f, Color(0xFF2F7F9E), Color(0xFFAAA8A1))
            }
            drawCylTank(6f, -3f, 2.4f, 5.0f, Color(0xFFD2D8DF), Color(0xFFE6EAEE))
            drawCylTank(-6f, 9f, 1.9f, 3.6f, Color(0xFFD2D8DF), Color(0xFFE6EAEE))
            drawCylTank(6f, 9f, 0.85f, 2.8f, Color(0xFFB9C0C8), if (isOn("UV1") || isOn("UV2")) Color(0xFF7B73FF) else Color(0xFF6C63FF))

            // Process pipes
            val infOn = isOn("INF1") || isOn("INF2")
            val pitOn = isOn("PIT1") || isOn("PIT2")
            val sumOn = listOf("SUM1", "SUM2", "SUM3", "SUM4").any { isOn(it) }
            val disOn = isOn("DIS1") || isOn("DIS2")
            val uvOn = isOn("UV1") || isOn("UV2")
            drawPipe3D(listOf(Vec3(-17.5f, 0.9f, -38f), Vec3(7.5f, 0.9f, -38f), Vec3(22f, 0.9f, -38f)), infOn || pitOn, true)
            drawPipe3D(listOf(Vec3(22f, 0.9f, -36.5f), Vec3(22f, 0.9f, -31.5f), Vec3(-10f, 0.9f, -31.5f), Vec3(-10f, 0.9f, -26f)), pitOn, true)
            drawPipe3D(listOf(Vec3(-0.2f, 1.1f, -26f), Vec3(18.5f, 1.1f, -26f), Vec3(27f, 0.8f, -26f)), pitOn, true)
            drawPipe3D(listOf(Vec3(-10f, 2.1f, -3f), Vec3(3.6f, 2.1f, -3f)), sumOn)
            drawPipe3D(listOf(Vec3(8.4f, 1.2f, -3f), Vec3(16.5f, 1.2f, -3f)), disOn)
            drawPipe3D(listOf(Vec3(-9f, 1.0f, 9f), Vec3(-4.1f, 1.0f, 9f)), isOn("SUM2"))
            drawPipe3D(listOf(Vec3(-4.1f, 1.1f, 9f), Vec3(11f, 1.1f, 9f)), uvOn)

            // Moving PPLI truck on the road
            val truckLen = 44f
            val td = (animT * 6f) % (truckLen * 2f)
            val fwd = td < truckLen
            val tx = if (fwd) -26f + td else 18f - (td - truckLen)
            val tz = if (fwd) 3.25f else 1.95f
            drawBox3D(tx, tz, 3.6f, 1.5f, 1.3f, Color(0xFFD62839), Color(0xFFC3141B))
            drawBox3D(tx + (if (fwd) -0.9f else 0.9f), tz, 2.2f, 1.2f, 1.1f, Color(0xFFE9EEF5), Color(0xFFDCE2E8), 0.7f)

            // Night lamp pools
            if (isNight) {
                listOf(-16f to 1f, -4f to 1f, 10f to 1f, -12f to 15f, 14f to 15f, -6f to -44f, 6f to -44f).forEach { (lx, lz) ->
                    val lp = project(lx, 0.1f, lz)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFC878).copy(alpha = 0.55f), Color.Transparent),
                            center = lp,
                            radius = maxOf(14f, scale * 3.8f)
                        ),
                        radius = maxOf(14f, scale * 3.8f),
                        center = lp
                    )
                }
            }

            // Outfall ripple when PIT is running
            if (pitOn) {
                val rf = (animT * 0.6f) % 1f
                drawCircle(
                    color = Color.White.copy(alpha = 0.65f * (1f - rf)),
                    radius = maxOf(4f, scale * (0.4f + rf * 2.2f)),
                    center = project(28f, 0.1f, -26f),
                    style = Stroke(width = 1.6f)
                )
            }

            // Draw pump markers and collect tap targets
            PUMP_POS_3D.forEach { pp ->
                val st = pumps[pp.key]
                val pColor = when {
                    st?.isActiveTrip == true -> WtpColors.Bad
                    st?.isActiveRun == true -> WtpColors.Ok
                    st?.known == true -> Color(0xFF7B879B)
                    else -> Color(0xFF9AA7BB)
                }
                val pos = project(pp.x, if (pp.isWell) 1.5f else 1.2f, pp.z)
                screenPumpHitPoints.add(pp.key to pos)
                val r = maxOf(4.5f, scale * 0.55f)
                if (selectedPumpKey == pp.key) {
                    drawCircle(Color(0xFFFFB703), radius = r + 5f, center = pos, style = Stroke(width = 2.6f))
                }
                if (st?.isActiveTrip == true) {
                    drawCircle(WtpColors.Bad.copy(alpha = 0.25f + 0.25f * sin(animT * 9f)), radius = r + 6f, center = pos)
                }
                drawCircle(pColor, radius = r, center = pos)
                drawCircle(Color.White, radius = r, center = pos, style = Stroke(width = 1.3f))
                if (showLabels) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (isNight) Color.White.toArgb() else Color(0xFF0F2A4D).toArgb()
                        textSize = 20f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    drawContext.canvas.nativeCanvas.drawText(pp.key, pos.x, pos.y - r - 4f, paint)
                }
            }

            // Active shift operator patrolling indicator
            val opAngle = animT * 0.28f
            val opX = (if (area == Area.WWT) 4f else 2f) + cos(opAngle) * 7f
            val opZ = (if (area == Area.WWT) -32f else 4.7f) + sin(opAngle) * 2.2f
            val opPt = project(opX, 1.4f, opZ)
            val shiftCol = Color(curDuty.shift.colorHex)
            drawCircle(shiftCol, maxOf(5.5f, scale * 0.5f), opPt)
            drawCircle(Color.White, maxOf(5.5f, scale * 0.5f), opPt, style = Stroke(width = 1.5f))
            if (showLabels) {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = shiftCol.toArgb()
                    textSize = 21f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText(curDuty.name, opPt.x, opPt.y - 14f, lp)
            }

            // Key facility labels
            if (showLabels) {
                val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = (if (isNight) Color(0xFFEAF2FF) else Color(0xFF12315C)).toArgb()
                    textSize = 22f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                listOf(
                    Triple("SUMUR", -4.8f, -6.2f),
                    Triple("DISTRIBUSI", 8f, -6.2f),
                    Triple("WTP UV", 0f, 12.2f),
                    Triple("AERASI", -5f, -26f),
                    Triple("SUNGAI", 31f, -22f),
                    Triple("KANTOR", -4f, 29f),
                    Triple("INDOFOOD", -22.5f, -38f)
                ).forEach { (txt, lx, lz) ->
                    val o = project(lx, 5.2f, lz)
                    drawContext.canvas.nativeCanvas.drawText(txt, o.x, o.y, labelPaint)
                }
            }
        }

        // Top controls bar (camera presets, time-of-day, shift button)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .fillMaxWidth(0.84f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "miring" to "Miring",
                    "penuh" to "Penuh",
                    "atas" to "Atas",
                    "dekat" to "Dekat",
                    "sungai" to "Sungai"
                ).forEach { (id, label) ->
                    OverlayChip(label = label, active = false) { applyPreset(id) }
                }
                OverlayChip(
                    label = if (showLabels) "Label" else "Tanpa label",
                    active = !showLabels,
                    icon = if (showLabels) Icons.Default.Visibility else Icons.Default.VisibilityOff
                ) { showLabels = !showLabels }
                OverlayChip(
                    label = if (xrayPipes) "Pipa padat" else "Pipa tembus",
                    active = xrayPipes
                ) { xrayPipes = !xrayPipes }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.94f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.clickable { showTodMenu = !showTodMenu }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = WtpColors.Blue, modifier = Modifier.size(16.dp))
                        Text(ShiftSchedule.formatClock(nowMillis), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = WtpColors.Ink)
                        Text(phaseLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = WtpColors.Blue)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.94f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.clickable { onOpenShiftSheet() }
                ) {
                    Text(
                        text = "${curDuty.name} · ${curDuty.shift.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(curDuty.shift.colorHex),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (showTodMenu) {
                Row(
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.95f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TodMode.entries.forEach { m ->
                        val active = todMode == m
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) WtpColors.Blue else Color.Transparent)
                                .clickable { onTodChange(m) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = m.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else WtpColors.Mute
                            )
                        }
                    }
                }
            }
        }

        // Right zoom buttons
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.94f),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(38.dp)
                    .clickable { zoom = (zoom * 1.2f).coerceAtMost(2.8f) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom in", tint = WtpColors.Ink)
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.94f),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(38.dp)
                    .clickable { zoom = (zoom / 1.2f).coerceAtLeast(0.45f) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom out", tint = WtpColors.Ink)
                }
            }
        }

        // Selected pump popup
        selectedPumpKey?.let { key ->
            val st = pumps[key] ?: PumpState()
            val meta = PlantCatalog.PUMPS[key]
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.95f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 58.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(meta?.shortName ?: key, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = WtpColors.Ink)
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Tutup",
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { selectedPumpKey = null },
                            tint = WtpColors.Mute
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val stText = if (!st.known) "-" else if (st.run) "RUN" else "STOP"
                    val sysText = if (!st.known) "-" else if (st.trip) "TRIP" else "AMAN"
                    Text(
                        "STATUS: $stText · SISTEM: $sysText",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (st.isActiveTrip) WtpColors.Bad else if (st.isActiveRun) WtpColors.Ok else WtpColors.Mute
                    )
                }
            }
        }

        // Selected zone popup
        zones.firstOrNull { it.id == selectedZoneId }?.let { z ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.95f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 58.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp).width(220.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(z.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = WtpColors.Ink)
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Tutup",
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { selectedZoneId = null },
                            tint = WtpColors.Mute
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    if (z.keys.isEmpty()) {
                        Text("Tidak ada pompa yang dipantau di area ini.", fontSize = 12.sp, color = WtpColors.Mute)
                    } else {
                        z.keys.forEach { k ->
                            val st = pumps[k] ?: PumpState()
                            val label = if (!st.known) "-" else if (st.trip) "TRIP" else if (st.run) "RUN" else "STOP"
                            val c = if (st.isActiveTrip) WtpColors.Bad else if (st.isActiveRun) WtpColors.Ok else WtpColors.Off
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPumpKey = k
                                        selectedZoneId = null
                                    }
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(PlantCatalog.PUMPS[k]?.shortName ?: k, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = WtpColors.Ink)
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c)
                            }
                        }
                    }
                }
            }
        }

        // Bottom scrollable zone selector bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ZonePill(
                label = "Semua area",
                selected = selectedZoneId == null,
                dotColor = WtpColors.Blue
            ) { applyPreset("miring") }

            zones.forEach { z ->
                val tripCount = z.keys.count { pumps[it]?.isActiveTrip == true }
                val runCount = z.keys.count { pumps[it]?.isActiveRun == true }
                val dot = when {
                    tripCount > 0 -> WtpColors.Bad
                    runCount > 0 -> WtpColors.Ok
                    else -> Color(0xFF9AA7BB)
                }
                ZonePill(
                    label = z.short,
                    selected = selectedZoneId == z.id,
                    dotColor = dot
                ) {
                    selectedZoneId = z.id
                    selectedPumpKey = null
                    targetX = z.cx
                    targetZ = z.cz
                    zoom = z.camZoom
                    az = z.camAz
                    pol = z.camPol
                }
            }
        }
    }
}

@Composable
private fun OverlayChip(
    label: String,
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) WtpColors.Blue else Color.White.copy(alpha = 0.94f),
        shadowElevation = 2.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (active) Color.White else WtpColors.Ink, modifier = Modifier.size(14.dp))
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) Color.White else WtpColors.Ink
            )
        }
    }
}

@Composable
private fun ZonePill(
    label: String,
    selected: Boolean,
    dotColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = if (selected) WtpColors.BlueLight else Color.White.copy(alpha = 0.95f),
        shadowElevation = 2.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) WtpColors.Blue else WtpColors.Ink
            )
        }
    }
}
