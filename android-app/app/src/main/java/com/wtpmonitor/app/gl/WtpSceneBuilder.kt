package com.wtpmonitor.app.gl

import com.wtpmonitor.app.data.Area
import com.wtpmonitor.app.data.PlantCatalog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class Pump3DHandle(
    val key: String,
    val focus: Vec3f,
    val motorMesh: GlMesh,
    val fanMesh: GlMesh?,
    val fanPivot: Vec3f?,
    val lampPos: Vec3f,
    val ledGreenPos: Vec3f?,
    val ledRedPos: Vec3f?,
    val isWell: Boolean
)

data class FlowSegment(
    val pts: List<Vec3f>,
    val cumLen: FloatArray,
    val totalLen: Float,
    val coreMesh: GlMesh,
    val activeFn: () -> Boolean
)

data class ZoneDef3D(
    val id: String,
    val area: Area?,
    val name: String,
    val short: String,
    val keys: List<String>,
    val cx: Float,
    val cz: Float,
    val w: Float,
    val d: Float,
    val colorRgb: Int,
    val camTarget: Vec3f,
    val camR: Float,
    val camAz: Float,
    val camPol: Float
)

data class LabelAnchor3D(
    val id: String,
    val text: String,
    val pos: Vec3f,
    val bgHex: Int,
    val fgHex: Int,
    val areaOnly: Area? = null
)

object PlantZones3D {
    val COMMON = listOf(
        ZoneDef3D("kantor", null, "Kantor", "Kantor", emptyList(), -4f, 30f, 18f, 12f, 0x2F86EE, Vec3f(-4f, 1.5f, 30f), 27f, 0.35f, 0.98f),
        ZoneDef3D("parkir", null, "Parkiran", "Parkir", emptyList(), 18f, 31f, 20f, 13f, 0x6B7A90, Vec3f(18f, 1.5f, 31f), 30f, 0.3f, 0.96f),
        ZoneDef3D("pos", null, "Pos Satpam", "Satpam", emptyList(), -23f, 38f, 7f, 7f, 0xD6479A, Vec3f(-23f, 1.5f, 38f), 17f, 0.3f, 0.98f),
        ZoneDef3D("panel", null, "Ruang Panel", "Panel", emptyList(), -27f, -9f, 10f, 8f, 0xE08A1E, Vec3f(-27f, 1.5f, -9f), 19f, 0.35f, 0.98f),
        ZoneDef3D("chem", null, "Gudang Chemical", "Chemical", emptyList(), -28f, 12f, 12f, 10f, 0x12A98A, Vec3f(-28f, 1.5f, 12f), 22f, 0.35f, 0.98f)
    )

    val UTL = listOf(
        ZoneDef3D("sumur", Area.UTL, "Area Sumur", "Sumur", listOf("SUM1", "SUM2", "SUM3", "SUM4"), -4.5f, -3f, 14.5f, 7f, 0x2F86EE, Vec3f(-4.5f, 1.2f, -3f), 18f, 0.38f, 0.96f),
        ZoneDef3D("dist", Area.UTL, "Tanki Distribusi", "Distribusi", listOf("DIS1", "DIS2"), 10.5f, -3f, 15.5f, 8.8f, 0x12A98A, Vec3f(10f, 1.5f, -3f), 19f, 0.55f, 0.95f),
        ZoneDef3D("uv", Area.UTL, "Area WTP UV", "WTP UV", listOf("UV1", "UV2"), 1.5f, 9f, 22f, 7.6f, 0x6A5BE2, Vec3f(1f, 1.5f, 9f), 22f, 0.32f, 0.96f)
    ) + COMMON

    val WWT = listOf(
        ZoneDef3D("inf", Area.WWT, "Influent & Screening", "Influent", listOf("INF1", "INF2"), -4.5f, -38f, 19f, 9f, 0x2F86EE, Vec3f(-4.5f, 1.3f, -38f), 22f, 0.32f, 0.96f),
        ZoneDef3D("pit", Area.WWT, "Primary & Pump Pit", "Primary · Pit", listOf("PIT1", "PIT2"), 11.5f, -38f, 13f, 9f, 0x12A98A, Vec3f(11.5f, 1.5f, -38f), 19f, 0.3f, 0.96f),
        ZoneDef3D("eq", Area.WWT, "Bak Ekualisasi", "Ekualisasi", emptyList(), 22f, -38f, 6.5f, 6f, 0xE08A1E, Vec3f(22f, 1.2f, -38f), 14f, 0.32f, 0.96f),
        ZoneDef3D("bio", Area.WWT, "Biologis / Aerasi", "Aerasi", emptyList(), -5f, -26f, 12f, 7f, 0x6A5BE2, Vec3f(-5f, 1.2f, -26f), 19f, 0.32f, 0.96f),
        ZoneDef3D("sec", Area.WWT, "Secondary & RAS", "Secondary", listOf("SEC1", "SEC2"), 5f, -24f, 10f, 10f, 0xD6479A, Vec3f(5f, 1.6f, -24f), 18f, 0.28f, 0.96f),
        ZoneDef3D("eff", Area.WWT, "Effluent & Sungai", "Effluent", emptyList(), 19f, -26f, 14f, 8f, 0x12A98A, Vec3f(19f, 1.2f, -25f), 21f, -0.1f, 1.0f)
    ) + COMMON

    fun forArea(area: Area): List<ZoneDef3D> = if (area == Area.WWT) WWT else UTL
}

data class StreetLampPos(val x: Float, val z: Float)

data class FishAnim(val baseZ: Float, val offX: Float, val speed: Float, val phase: Float, val scale: Float)

data class WtpScene(
    val skyDome: GlMesh,
    val ground: GlMesh,
    val concrete: GlMesh,
    val paveMatte: GlMesh,
    val steel: GlMesh,
    val factoryWall: GlMesh,
    val windows: GlMesh,
    val riverMud: GlMesh,
    val riverWater: GlMesh,
    val riverFoam: GlMesh,
    val basinWater: GlMesh,
    val trunksRocks: GlMesh,
    val foliage: GlMesh,
    val pipesWater: GlMesh,
    val pipesWaste: GlMesh,
    val lampBulbs: GlMesh,
    val uvPanel: GlMesh,
    val rotaryDrum: GlMesh,
    val clarifierArm1: GlMesh,
    val clarifierArm2: GlMesh,
    val pumpStatic: GlMesh,
    val pumpHandles: List<Pump3DHandle>,
    val unitSphere: GlMesh,
    val unitRing: GlMesh,
    val unitQuad: GlMesh,
    val flowRingMesh: GlMesh,
    val selRingMesh: GlMesh,
    val flows: List<FlowSegment>,
    val truckBody: GlMesh,
    val truckDecal: GlMesh,
    val truckWheel: GlMesh,
    val birdMesh: GlMesh,
    val duckMesh: GlMesh,
    val fishMesh: GlMesh,
    val workerBody: GlMesh,
    val opBodyUtl: GlMesh,
    val opBodyWwt: GlMesh,
    val ghostMesh: GlMesh,
    val flagRedMesh: GlMesh,
    val flagWhiteMesh: GlMesh,
    val lampPositions: List<StreetLampPos>,
    val fishList: List<FishAnim>,
    val labelAnchors: List<LabelAnchor3D>,
    val riverOutfallX: Float,
    val riverOutfallZ: Float,
    val aerationBubbles: List<Vec3f>,
    val outfallJet: GlMesh
) {
    fun dispose() {
        listOf(
            skyDome, ground, concrete, paveMatte, steel, factoryWall, windows,
            riverMud, riverWater, riverFoam, basinWater, trunksRocks, foliage,
            pipesWater, pipesWaste, lampBulbs, uvPanel, rotaryDrum,
            clarifierArm1, clarifierArm2, pumpStatic, unitSphere, unitRing,
            unitQuad, flowRingMesh, selRingMesh, truckBody, truckDecal,
            truckWheel, birdMesh, duckMesh, fishMesh, workerBody, opBodyUtl,
            opBodyWwt, ghostMesh, flagRedMesh, flagWhiteMesh, outfallJet
        ).forEach { it.dispose() }
        pumpHandles.forEach {
            it.motorMesh.dispose()
            it.fanMesh?.dispose()
        }
        flows.forEach { it.coreMesh.dispose() }
    }
}

object WtpSceneBuilder {

    fun riverCenterX(z: Float): Float = 31f + 3f * sin(z / 14f)

    fun build(isPumpOn: (String) -> Boolean): WtpScene {
        val rng = Random(12345)
        val WD = -10f
        val Z1 = -28f + WD   // -38f
        val ZC = -21.5f + WD // -31.5f
        val Z2 = -16f + WD   // -26f

        val groundB = MeshBuilder()
        val concB = MeshBuilder()
        val matteB = MeshBuilder()
        val steelB = MeshBuilder()
        val wallB = MeshBuilder()
        val winB = MeshBuilder()
        val mudB = MeshBuilder()
        val rWaterB = MeshBuilder()
        val foamB = MeshBuilder()
        val bWaterB = MeshBuilder()
        val woodB = MeshBuilder()
        val leafB = MeshBuilder()
        val pipeWB = MeshBuilder()
        val pipeWasteB = MeshBuilder()
        val lampB = MeshBuilder()
        val pumpStaticB = MeshBuilder()

        // 1. Sky dome unit sphere
        val skyB = MeshBuilder().sphere(1f, rings = 20, sectors = 28)

        // 2. Lush meadow ground
        groundB.planeXZ(620f, 520f, 0f, -0.08f, 0f, 0xFFFFFF, uRep = 34f, vRep = 28f)

        // Helper for bordered concrete pads
        fun pad(cx: Float, cz: Float, w: Float, d: Float, borderHex: Int) {
            concB.box(w, 0.12f, d, cx, 0.0f, cz, 0xDCDAD2, tile = 4f)
            matteB.box(w, 0.14f, 0.18f, cx, 0.01f, cz - d / 2f, borderHex)
            matteB.box(w, 0.14f, 0.18f, cx, 0.01f, cz + d / 2f, borderHex)
            matteB.box(0.18f, 0.14f, d, cx - w / 2f, 0.01f, cz, borderHex)
            matteB.box(0.18f, 0.14f, d, cx + w / 2f, 0.01f, cz, borderHex)
        }

        // Pads
        pad(-4.75f, -3f, 13.8f, 6.6f, 0x5B87C5)
        pad(10.75f, -3f, 15.5f, 8.6f, 0x4F9A7A)
        pad(1.5f, 9f, 22f, 7.4f, 0x7A74B8)
        pad(5.5f, Z1 + 1f, 40f, 9f, 0x5B87C5)
        pad(4f, Z2 + 1.25f, 31f, 12.7f, 0x4F9A7A)
        pad(-22.5f, Z1, 11.5f, 9.5f, 0x8D8A80)
        pad(-4f, 30f, 18f, 12f, 0x5B87C5)
        pad(18f, 31f, 20f, 13f, 0x8D8A80)
        pad(-23f, 38f, 6f, 6f, 0xC0392B)
        pad(-27f, -9f, 10f, 8f, 0xE8B21C)
        pad(-28f, 12f, 12f, 10f, 0x2E8B57)

        // Asphalt roads + dashed markings
        matteB.box(68f, 0.06f, 3.0f, -12f, -0.04f, 2.6f, 0x3D4045)
        matteB.box(3.0f, 0.06f, 84f, -17f, -0.04f, 2f, 0x3D4045)
        matteB.box(16f, 0.06f, 3.0f, -8f, -0.03f, 40f, 0x3D4045)
        var rxLine = -44f
        while (rxLine < 20f) {
            matteB.box(1.3f, 0.02f, 0.12f, rxLine, 0.0f, 2.6f, 0xE8E6DA)
            rxLine += 3f
        }

        // Perimeter fence
        var fx = -48f
        while (fx <= 24f) {
            steelB.cylinder(0.05f, 0.05f, 1.3f, fx, 0.55f, -47f, 6, 0xB9C0C8, caps = false)
            if (fx < -19.5f || fx > -14.5f) {
                steelB.cylinder(0.05f, 0.05f, 1.3f, fx, 0.55f, 45f, 6, 0xB9C0C8, caps = false)
            }
            fx += 3.2f
        }
        var fz = -47f
        while (fz <= 45f) {
            steelB.cylinder(0.05f, 0.05f, 1.3f, -48f, 0.55f, fz, 6, 0xB9C0C8, caps = false)
            fz += 3.2f
        }
        listOf(0.65f, 1.15f).forEach { y ->
            steelB.box(72f, 0.04f, 0.04f, -12f, y, -47f, 0xB9C0C8)
            steelB.box(28.5f, 0.04f, 0.04f, -33.75f, y, 45f, 0xB9C0C8)
            steelB.box(38.5f, 0.04f, 0.04f, 4.75f, y, 45f, 0xB9C0C8)
            steelB.box(0.04f, 0.04f, 92f, -48f, y, -1f, 0xB9C0C8)
        }

        // Street lamp poles (21 poles)
        val lampPositions = listOf(
            StreetLampPos(-16f, 1f), StreetLampPos(-4f, 1f), StreetLampPos(10f, 1f),
            StreetLampPos(20f, -7f), StreetLampPos(-14f, -22f), StreetLampPos(14f, -43f),
            StreetLampPos(-12f, 15f), StreetLampPos(14f, 15f), StreetLampPos(-6f, -44f),
            StreetLampPos(6f, -44f), StreetLampPos(20f, -44f), StreetLampPos(-6f, -32.5f),
            StreetLampPos(6f, -32.5f), StreetLampPos(20f, -32.5f), StreetLampPos(-19.5f, 30f),
            StreetLampPos(-15f, 21f), StreetLampPos(6f, 23f), StreetLampPos(30f, 38f),
            StreetLampPos(-21f, -4f), StreetLampPos(-21f, 16f), StreetLampPos(-34f, 38f)
        )
        lampPositions.forEach { lp ->
            matteB.cylinder(0.07f, 0.1f, 4.4f, lp.x, 2.2f, lp.z, 8, 0x30353D)
            matteB.box(0.7f, 0.14f, 0.3f, lp.x + 0.25f, 4.4f, lp.z, 0x30353D)
            lampB.box(0.45f, 0.06f, 0.24f, lp.x + 0.35f, 4.31f, lp.z, 0xFFF4D0)
        }

        // Trees (broadleaf & conifers surrounding the plant)
        var treeCount = 0
        var tries = 0
        while (treeCount < 115 && tries < 1000) {
            tries++
            val tx = -88f + rng.nextFloat() * 165f
            val tz = -92f + rng.nextFloat() * 165f
            if (tx > -51f && tx < 42f && tz > -51f && tz < 48f) continue
            val sc = 0.8f + rng.nextFloat() * 0.85f
            val isConifer = rng.nextFloat() < 0.25f
            if (isConifer) {
                woodB.cylinder(0.08f * sc, 0.16f * sc, 4.8f * sc, tx, 2.4f * sc, tz, 6, 0x6A5340)
                for (i in 0 until 5) {
                    val u = i / 5f
                    val r = (1.55f - u * 1.1f) * sc
                    val y = (1.6f + u * 3.4f) * sc
                    leafB.cylinder(0.05f, r, 1.45f * sc, tx, y, tz, 9, 0x2E5832)
                }
            } else {
                val th = (2.1f + rng.nextFloat() * 0.6f) * sc
                val colHex = when (treeCount % 3) {
                    0 -> 0x4A7A33
                    1 -> 0x5A8A38
                    else -> 0x35622C
                }
                val topHex = 0x709C44
                woodB.cylinder(0.12f * sc, 0.22f * sc, th, tx, th * 0.5f, tz, 7, 0x6A5340)
                val ccY = th + 1.15f * sc
                leafB.sphere(1.45f * sc, tx, ccY, tz, sy = 0.85f, rings = 7, sectors = 10, rgb = colHex, organicSeed = treeCount * 1.7f, topTintHex = topHex)
                for (b in 0 until 4) {
                    val ang = b * 1.57f + rng.nextFloat() * 0.8f
                    val dist = 0.9f * sc
                    leafB.sphere(0.95f * sc, tx + cos(ang) * dist, ccY + (rng.nextFloat() - 0.3f) * 0.7f * sc, tz + sin(ang) * dist, sy = 0.82f, rings = 6, sectors = 8, rgb = colHex, organicSeed = (treeCount + b) * 2.1f, topTintHex = topHex)
                }
            }
            treeCount++
        }

        // Helper for cylindrical tanks
        fun buildTank(cx: Float, cz: Float, r: Float, h: Float, railing: Boolean, solid: Boolean) {
            concB.cylinder(r + 0.3f, r + 0.35f, 0.2f, cx, 0.1f, cz, 28, 0xDCDAD2)
            if (solid) {
                steelB.cylinder(r, r, h, cx, 0.2f + h * 0.5f, cz, 32, 0xDFE3E6)
                steelB.cylinder(r * 0.14f, r, 0.45f, cx, 0.2f + h + 0.22f, cz, 32, 0xD2D8DE)
                steelB.cylinder(0.25f, 0.25f, 0.25f, cx, 0.2f + h + 0.55f, cz, 12, 0xB9C0C8)
                var ry = 1.2f
                while (ry < h) {
                    steelB.torus(r + 0.015f, 0.024f, cx, 0.2f + ry, cz, 32, 6, 0xB9C0C8)
                    ry += 1.2f
                }
                // Ladder
                val la = 2.3f
                val lx = cx + cos(la) * (r + 0.18f)
                val lz = cz + sin(la) * (r + 0.18f)
                val perpX = -sin(la) * 0.24f
                val perpZ = cos(la) * 0.24f
                matteB.cylinder(0.03f, 0.03f, h + 0.7f, lx + perpX, 0.2f + (h + 0.7f) * 0.5f, lz + perpZ, 6, 0xE8B21C)
                matteB.cylinder(0.03f, 0.03f, h + 0.7f, lx - perpX, 0.2f + (h + 0.7f) * 0.5f, lz - perpZ, 6, 0xE8B21C)
                var ly = 0.5f
                while (ly < h + 0.6f) {
                    matteB.segment(Vec3f(lx - perpX, ly, lz - perpZ), Vec3f(lx + perpX, ly, lz + perpZ), 0.022f, 6, 0xE8B21C)
                    ly += 0.35f
                }
            } else {
                steelB.cylinder(r, r, h, cx, 0.2f + h * 0.5f, cz, 24, 0xC9D5DF)
                bWaterB.disc(r - 0.08f, cx, 0.2f + h * 0.9f, cz, 24, 0x2F7F9E)
            }
            steelB.torus(r + 0.02f, 0.06f, cx, 0.2f + h, cz, 32, 6, 0xB9C0C8)
            if (railing) steelB.railingCircle(cx, cz, r - 0.08f, 0.2f + h, 20, 0xE8B21C)
        }

        // Helper for concrete basins
        fun buildBasin(cx: Float, cz: Float, w: Float, d: Float, h: Float, waterHex: Int) {
            concB.box(w, 0.1f, d, cx, 0.05f, cz, 0xC4C2BA, tile = 3f)
            concB.box(w, h, 0.3f, cx, h * 0.5f, cz - d * 0.5f + 0.15f, 0xD2D0C8, tile = 3f)
            concB.box(w, h, 0.3f, cx, h * 0.5f, cz + d * 0.5f - 0.15f, 0xD2D0C8, tile = 3f)
            concB.box(0.3f, h, d - 0.6f, cx - w * 0.5f + 0.15f, h * 0.5f, cz, 0xD2D0C8, tile = 3f)
            concB.box(0.3f, h, d - 0.6f, cx + w * 0.5f - 0.15f, h * 0.5f, cz, 0xD2D0C8, tile = 3f)
            concB.box(w + 0.14f, 0.1f, 0.42f, cx, h + 0.03f, cz - d * 0.5f + 0.15f, 0xDFDDD6)
            concB.box(w + 0.14f, 0.1f, 0.42f, cx, h + 0.03f, cz + d * 0.5f - 0.15f, 0xDFDDD6)
            // Back yellow safety railing
            val n = (w / 1.4f).toInt().coerceAtLeast(2)
            for (i in 0..n) {
                val px = cx - w * 0.5f + 0.15f + i * (w - 0.3f) / n
                matteB.cylinder(0.025f, 0.025f, 0.7f, px, h + 0.4f, cz - d * 0.5f + 0.15f, 6, 0xE8B21C, caps = false)
            }
            matteB.box(w - 0.3f, 0.04f, 0.04f, cx, h + 0.74f, cz - d * 0.5f + 0.15f, 0xE8B21C)
            matteB.box(w - 0.3f, 0.03f, 0.03f, cx, h + 0.44f, cz - d * 0.5f + 0.15f, 0xE8B21C)
            bWaterB.planeXZ(w - 0.6f, d - 0.6f, cx, h * 0.74f, cz, waterHex, uRep = (w / 4f), vRep = (d / 4f))
        }

        // Helper for clarifier tank (static shell + water)
        fun buildClarifierStatic(cx: Float, cz: Float, r: Float, waterHex: Int) {
            steelB.cylinder(r, r, 1.2f, cx, 3.0f, cz, 32, 0xBFC6CE)
            steelB.cylinder(r, r * 0.15f, 1.5f, cx, 1.65f, cz, 32, 0xAAB2BC)
            bWaterB.disc(r - 0.05f, cx, 3.61f, cz, 32, waterHex)
            listOf(30f, 150f, 270f).forEach { deg ->
                val a = deg * (PI.toFloat() / 180f)
                matteB.cylinder(0.08f, 0.08f, 1.1f, cx + cos(a) * r * 0.7f, 0.55f, cz + sin(a) * r * 0.7f, 8, 0x30353D)
            }
            steelB.torus(r, 0.07f, cx, 3.6f, cz, 32, 6, 0xB9C0C8)
            steelB.torus(r - 0.22f, 0.05f, cx, 3.4f, cz, 32, 6, 0xB9C0C8)
            matteB.railingCircle(cx, cz, r + 0.02f, 3.6f, 22, 0xE8B21C)
            matteB.cylinder(0.14f, 0.14f, 0.9f, cx, 3.85f, cz, 10, 0x30353D)
        }

        fun buildClarifierArm(r: Float): GlMesh {
            val b = MeshBuilder()
            b.box(r * 2f - 0.1f, 0.12f, 0.44f, 0f, 0f, 0f, 0x30353D)
            listOf(-0.22f, 0.22f).forEach { dz ->
                b.box(r * 2f - 0.1f, 0.035f, 0.035f, 0f, 0.5f, dz, 0xE8B21C)
                for (i in -3..3) {
                    b.cylinder(0.02f, 0.02f, 0.5f, i * r * 0.3f, 0.25f, dz, 6, 0xE8B21C, caps = false)
                }
            }
            b.cylinder(0.25f, 0.25f, 0.3f, 0f, 0.15f, 0f, 14, 0x30353D)
            b.box(0.08f, 0.75f, 0.5f, r * 0.55f, -0.375f, 0f, 0x30353D)
            b.box(0.08f, 0.75f, 0.5f, -r * 0.55f, -0.375f, 0f, 0x30353D)
            return b.build()
        }

        // Helper for horizontal pump static base + dynamic motor + spinning fan
        val pumpHandles = mutableListOf<Pump3DHandle>()
        fun buildHPump(key: String, x: Float, z: Float) {
            pumpStaticB.box(3.4f, 0.12f, 1.25f, x + 0.9f, 0.12f, z, 0xC6C4BC)
            pumpStaticB.box(3.1f, 0.1f, 0.9f, x + 0.9f, 0.22f, z, 0x30353D)
            pumpStaticB.box(0.45f, 0.25f, 0.55f, x, 0.34f, z, 0x30353D)
            pumpStaticB.box(1.0f, 0.18f, 0.6f, x + 1.35f, 0.34f, z, 0x30353D)
            pumpStaticB.cylinder(0.27f, 0.27f, 0.09f, x - 0.52f, 0.75f, z, 14, 0xB9C0C8, axis = 'x')
            pumpStaticB.cylinder(0.25f, 0.25f, 0.08f, x, 1.62f, z, 14, 0xB9C0C8)
            pumpStaticB.cylinder(0.12f, 0.12f, 0.45f, x + 0.45f, 0.75f, z, 10, 0xB9C0C8, axis = 'x')
            pumpStaticB.box(0.34f, 0.34f, 0.42f, x + 0.45f, 0.78f, z, 0xE8B21C)
            pumpStaticB.cylinder(0.45f, 0.45f, 0.1f, x + 0.68f, 0.75f, z, 14, 0x30353D, axis = 'x')
            pumpStaticB.cylinder(0.45f, 0.45f, 0.1f, x + 2.0f, 0.75f, z, 14, 0x30353D, axis = 'x')
            pumpStaticB.box(0.42f, 0.24f, 0.38f, x + 1.3f, 1.27f, z, 0x30353D)
            // Red valve handwheel
            pumpStaticB.torus(0.2f, 0.03f, x, 1.42f, z + 0.42f, 14, 6, 0xC0392B, axis = 'z')

            // Dynamic tinted motor + volute
            val mb = MeshBuilder()
            mb.cylinder(0.5f, 0.5f, 0.36f, x, 0.75f, z, 16, 0xFFFFFF, axis = 'x')
            mb.torus(0.44f, 0.14f, x, 0.75f, z, 16, 6, 0xFFFFFF, axis = 'x')
            mb.cylinder(0.17f, 0.17f, 0.35f, x - 0.35f, 0.75f, z, 10, 0xFFFFFF, axis = 'x')
            mb.cylinder(0.16f, 0.16f, 0.6f, x, 1.3f, z, 10, 0xFFFFFF)
            mb.cylinder(0.4f, 0.4f, 1.3f, x + 1.35f, 0.75f, z, 16, 0xFFFFFF, axis = 'x')
            // Cooling fins around motor
            for (i in 0 until 10) {
                val a = i * (2f * PI.toFloat() / 10f)
                mb.box(1.05f, 0.05f, 0.08f, x + 1.33f, 0.75f + sin(a) * 0.43f, z + cos(a) * 0.43f, 0xFFFFFF)
            }

            // Spinning fan wheel around local origin
            val fb = MeshBuilder()
            fb.cylinder(0.1f, 0.1f, 0.14f, 0f, 0f, 0f, 10, 0x30353D, axis = 'x')
            for (i in 0 until 6) {
                val a = i * (PI.toFloat() / 3f)
                fb.segment(
                    Vec3f(0f, -sin(a) * 0.36f, -cos(a) * 0.36f),
                    Vec3f(0f, sin(a) * 0.36f, cos(a) * 0.36f),
                    0.045f, 6, 0xD2D8DE, caps = true
                )
            }

            pumpHandles.add(
                Pump3DHandle(
                    key = key,
                    focus = Vec3f(x + 0.9f, 1.0f, z),
                    motorMesh = mb.build(),
                    fanMesh = fb.build(),
                    fanPivot = Vec3f(x + 2.22f, 0.75f, z),
                    lampPos = Vec3f(x + 1.3f, 1.56f, z),
                    ledGreenPos = null,
                    ledRedPos = null,
                    isWell = false
                )
            )
        }

        // 3. AREA SUMUR (SUM1..SUM4)
        val sumX = listOf(-10f, -6.6f, -3.2f, 0.2f)
        sumX.forEachIndexed { idx, x ->
            val key = "SUM${idx + 1}"
            val z = -3f
            concB.box(2.4f, 1.2f, 0.3f, x, 0.6f, z - 1.05f, 0xD0CEC6)
            concB.box(2.4f, 1.2f, 0.3f, x, 0.6f, z + 1.05f, 0xD0CEC6)
            concB.box(0.3f, 1.2f, 1.8f, x - 1.05f, 0.6f, z, 0xD0CEC6)
            concB.box(0.3f, 1.2f, 1.8f, x + 1.05f, 0.6f, z, 0xD0CEC6)
            bWaterB.planeXZ(1.8f, 1.8f, x, 0.52f, z, 0x2F7F9E)
            steelB.torus(0.28f, 0.04f, x, 1.68f, z, 14, 6, 0xB9C0C8)
            for (k in 0 until 3) {
                steelB.cylinder(0.38f, 0.38f, 0.05f, x, 0.55f + k * 0.34f, z, 14, 0xB9C0C8)
            }
            // Control panel cabinet
            steelB.box(0.62f, 1.3f, 0.4f, x + 1.75f, 0.65f, z, 0x9AA3AC)
            matteB.box(0.5f, 0.5f, 0.02f, x + 1.75f, 0.95f, z + 0.21f, 0x30353D)

            val mb = MeshBuilder().cylinder(0.34f, 0.34f, 1.2f, x, 0.85f, z, 14, 0xFFFFFF)
            pumpHandles.add(
                Pump3DHandle(
                    key = key,
                    focus = Vec3f(x, 1.0f, z),
                    motorMesh = mb.build(),
                    fanMesh = null,
                    fanPivot = null,
                    lampPos = Vec3f(x, 2.08f, z),
                    ledGreenPos = Vec3f(x + 1.63f, 0.55f, z + 0.22f),
                    ledRedPos = Vec3f(x + 1.87f, 0.55f, z + 0.22f),
                    isWell = true
                )
            )
        }

        // 4. DISTRIBUSI & WTP UV
        buildTank(6f, -3f, 2.4f, 5.0f, railing = true, solid = true)
        buildHPump("DIS1", 10.5f, -5.2f)
        buildHPump("DIS2", 10.5f, -0.8f)

        buildTank(-6f, 9f, 1.9f, 3.6f, railing = true, solid = true)
        buildHPump("UV1", -1.2f, 7.6f)
        buildHPump("UV2", -1.2f, 10.4f)

        // Filter UV vessel
        concB.cylinder(0.9f, 0.9f, 0.16f, 6f, 0.08f, 9f, 18, 0xD2D0C8)
        steelB.cylinder(0.75f, 0.75f, 2.4f, 6f, 1.35f, 9f, 20, 0xC6CDD4)
        steelB.sphere(0.75f, 6f, 2.55f, 9f, sy = 0.85f, rings = 8, sectors = 14, rgb = 0xC6CDD4)
        val uvPanel = MeshBuilder().box(0.52f, 1.42f, 0.08f, 6f, 1.4f, 9.76f, 0x6C63FF).build()

        // 5. AREA WWT
        buildBasin(-9f, Z1, 4.2f, 3.2f, 1.5f, 0x6B5A3A)
        // Panel control influent
        steelB.box(0.7f, 1.3f, 0.4f, -9f, 0.65f, Z1 - 2.5f, 0x9AA3AC)
        matteB.box(0.5f, 0.5f, 0.02f, -9f, 0.95f, Z1 - 2.29f, 0x30353D)
        buildHPump("INF1", -3.8f, Z1 - 1.6f)
        buildHPump("INF2", -3.8f, Z1 + 1.6f)

        // Rotary screen static legs + dynamic drum
        matteB.box(0.24f, 0.85f, 1.6f, 1.9f, 0.42f, Z1, 0x30353D)
        matteB.box(0.24f, 0.85f, 1.6f, 4.1f, 0.42f, Z1, 0x30353D)
        val rotB = MeshBuilder()
        rotB.cylinder(0.9f, 0.9f, 3.0f, 0f, 0f, 0f, 20, 0xB9C0C8, axis = 'x')
        for (i in 0 until 8) {
            val a = i * (2f * PI.toFloat() / 8f)
            rotB.segment(Vec3f(-1.52f, sin(a) * 0.94f, cos(a) * 0.94f), Vec3f(1.52f, sin(a) * 0.94f, cos(a) * 0.94f), 0.04f, 6, 0x30353D)
        }
        listOf(-1.45f, -0.5f, 0.5f, 1.45f).forEach { dx ->
            rotB.torus(0.95f, 0.045f, dx, 0f, 0f, 22, 6, 0xD2D8DE, axis = 'x')
        }
        val rotaryDrum = rotB.build()

        buildClarifierStatic(7.5f, Z1, 1.9f, 0x6B5A3A)
        val clarArm1 = buildClarifierArm(1.9f)
        buildBasin(12f, Z1, 3.0f, 4.2f, 1.8f, 0x6B5A3A)
        buildHPump("PIT1", 15.5f, Z1 - 1.6f)
        buildHPump("PIT2", 15.5f, Z1 + 1.6f)
        buildBasin(22f, Z1, 4.2f, 3.2f, 1.5f, 0x6B5A3A)

        // Biological aeration basin + bubbles
        buildBasin(-5f, Z2, 10f, 5f, 1.6f, 0x5A3F22)
        val bubbles = mutableListOf<Vec3f>()
        for (i in 0 until 36) {
            val bx = -8.6f + (i % 5) * 1.8f + (rng.nextFloat() - 0.5f) * 1.1f
            val bz = Z2 + (if (i % 2 == 0) 1.0f else -1.0f) + (rng.nextFloat() - 0.5f) * 0.9f
            bubbles.add(Vec3f(bx, 1.28f + rng.nextFloat() * 0.14f, bz))
        }

        buildClarifierStatic(7f, Z2, 2.3f, 0x4C6650)
        val clarArm2 = buildClarifierArm(2.3f)
        buildTank(12.5f, Z2, 1.1f, 2.6f, railing = false, solid = false)
        concB.box(2.2f, 1.0f, 1.6f, 17.2f, 0.5f, Z2, 0xC6C4BC)

        // RAS pumps
        buildHPump("SEC1", 1.5f, -12.2f + WD)
        buildHPump("SEC2", 1.5f, -10.2f + WD)

        // 6. PT INDOFOOD FORTUNA MAKMUR FACTORY
        wallB.box(8f, 4f, 6f, -22.5f, 2f, Z1, 0xECE8DE, tile = 2f)
        matteB.box(8.4f, 0.3f, 6.4f, -22.5f, 4.15f, Z1, 0x4A5568)
        matteB.box(8.05f, 0.5f, 6.05f, -22.5f, 3.5f, Z1, 0x0B5FD1)
        listOf(-3f, -1.6f, -0.2f, 1.2f).forEach { wx ->
            winB.box(0.9f, 0.8f, 0.08f, -22.5f + wx, 2.2f, Z1 + 3.04f, 0x33475E)
        }
        matteB.box(1.8f, 2.4f, 0.08f, -19.7f, 1.2f, Z1 + 3.04f, 0x9AA7BB)
        listOf(-2.4f, 0f, 2.4f).forEach { hx ->
            steelB.box(1.2f, 0.5f, 1.0f, -22.5f + hx, 4.55f, Z1 + 1f, 0x9AA3AC)
        }
        steelB.cylinder(0.35f, 0.45f, 3.0f, -25.3f, 5.8f, Z1 - 1.5f, 12, 0xB9C0C8)
        steelB.cylinder(1.0f, 1.0f, 4.5f, -28.1f, 2.25f, Z1 - 1.4f, 18, 0xDFE3E6)
        steelB.cylinder(1.0f, 1.0f, 4.5f, -28.1f, 2.25f, Z1 + 1.4f, 18, 0xDFE3E6)
        matteB.cylinder(1.02f, 1.02f, 0.14f, -28.1f, 4.5f, Z1 - 1.4f, 18, 0x0B5FD1)
        matteB.cylinder(1.02f, 1.02f, 0.14f, -28.1f, 4.5f, Z1 + 1.4f, 18, 0x0B5FD1)

        // 7. SUPPORTING FACILITIES
        // Kantor 2 lantai
        wallB.box(13f, 5.6f, 7f, -4f, 2.8f, 29f, 0xECE8DE, tile = 2.5f)
        matteB.box(13.5f, 0.3f, 7.5f, -4f, 5.75f, 29f, 0x4A5568)
        matteB.box(13.05f, 0.35f, 7.05f, -4f, 5.15f, 29f, 0x0B5FD1)
        listOf(1.5f, 3.9f).forEach { wy ->
            listOf(-5f, -3.3f, -1.6f, 1.6f, 3.3f, 5f).forEach { wx ->
                winB.box(1.1f, 0.9f, 0.08f, -4f + wx, wy, 32.54f, 0x33475E)
                winB.box(1.1f, 0.9f, 0.08f, -4f + wx, wy, 25.46f, 0x33475E)
            }
        }
        matteB.box(1.5f, 2.3f, 0.1f, -4f, 1.15f, 32.54f, 0x6B7688)
        matteB.box(3f, 0.15f, 1.4f, -4f, 2.6f, 33.1f, 0x4A5568)
        steelB.cylinder(0.07f, 0.07f, 2.5f, -5.3f, 1.25f, 33.65f, 8, 0xB9C0C8)
        steelB.cylinder(0.07f, 0.07f, 2.5f, -2.7f, 1.25f, 33.65f, 8, 0xB9C0C8)

        // Parkiran + 6 cars
        matteB.box(19f, 0.03f, 12f, 18f, 0.08f, 31f, 0x3D4045)
        for (i in 0..7) {
            matteB.box(0.1f, 0.02f, 3.8f, 8.9f + i * 2.6f, 0.1f, 27f, 0xE8E6DA)
            matteB.box(0.1f, 0.02f, 3.8f, 8.9f + i * 2.6f, 0.1f, 35f, 0xE8E6DA)
        }
        listOf(
            Triple(10.2f, 27f, 0x1D5FB4), Triple(12.8f, 27f, 0xD9DEE3),
            Triple(18f, 27f, 0xC0392B), Triple(23.2f, 27f, 0x30353D),
            Triple(15.4f, 35f, 0xE8B21C), Triple(20.6f, 35f, 0x2E8B57)
        ).forEach { (cx, cz, col) ->
            matteB.box(1.7f, 0.6f, 3.2f, cx, 0.65f, cz, col)
            winB.box(1.55f, 0.6f, 1.6f, cx, 1.25f, cz - 0.2f, 0x24384E)
            matteB.box(1.6f, 0.1f, 1.65f, cx, 1.6f, cz - 0.2f, col)
            listOf(-0.85f, 0.85f).forEach { dx ->
                listOf(-1f, 1f).forEach { dz ->
                    matteB.cylinder(0.36f, 0.36f, 0.24f, cx + dx, 0.4f, cz + dz, 10, 0x1E2024, axis = 'x')
                }
            }
        }

        // Pos Satpam + barrier gate
        wallB.box(3.4f, 2.8f, 3.4f, -23f, 1.4f, 38f, 0xECE8DE, tile = 2f)
        matteB.box(3.9f, 0.26f, 3.9f, -23f, 2.93f, 38f, 0x4A5568)
        winB.box(2.2f, 1.1f, 0.08f, -23f, 1.7f, 39.74f, 0x33475E)
        matteB.cylinder(0.16f, 0.16f, 2f, -19f, 1f, 43.6f, 8, 0x30353D)
        matteB.cylinder(0.16f, 0.16f, 2f, -15f, 1f, 43.6f, 8, 0x30353D)
        for (i in 0 until 6) {
            matteB.box(0.6f, 0.14f, 0.14f, -18.55f + i * 0.6f, 1.15f, 43.6f, if (i % 2 == 0) 0xD62839 else 0xF4F4EE)
        }

        // Ruang Panel
        wallB.box(7f, 3.4f, 5f, -27f, 1.7f, -9f, 0xECE8DE, tile = 2f)
        matteB.box(7.5f, 0.28f, 5.5f, -27f, 3.55f, -9f, 0x4A5568)
        listOf(-1.9f, -0.6f, 0.7f).forEach { dx ->
            steelB.box(1.1f, 2.2f, 0.08f, -27f + dx, 1.1f, -6.47f, 0x9AA3AC)
        }
        matteB.box(1.1f, 0.8f, 0.1f, -24.6f, 1.8f, -6.47f, 0xE8B21C)

        // Gudang Chemical + drums
        wallB.box(7.5f, 3.8f, 6f, -29f, 1.9f, 11f, 0xECE8DE, tile = 2f)
        matteB.box(8f, 0.28f, 6.5f, -29f, 3.95f, 11f, 0x4A5568)
        matteB.box(2.4f, 2.8f, 0.08f, -30.4f, 1.4f, 14.04f, 0x6B7688)
        listOf(
            Triple(-24.2f, 10f, 0x0B5FD1), Triple(-24.2f, 11.4f, 0x0B5FD1),
            Triple(-24.2f, 12.8f, 0x2E8B57), Triple(-24.2f, 14.2f, 0x2E8B57),
            Triple(-25.6f, 15.2f, 0xE8B21C), Triple(-27f, 15.2f, 0xE8B21C)
        ).forEach { (dx, dz, col) ->
            matteB.cylinder(0.55f, 0.55f, 1.3f, dx, 0.75f, dz, 14, col)
            matteB.torus(0.56f, 0.04f, dx, 1.1f, dz, 16, 5, 0x30353D)
        }

        // Flagpole at (-13.5, 0, -6)
        steelB.cylinder(0.06f, 0.09f, 7f, -13.5f, 3.5f, -6f, 8, 0xB9C0C8)
        matteB.sphere(0.14f, -13.5f, 7.05f, -6f, rings = 6, sectors = 8, rgb = 0xE8B21C)

        // 8. CURVED RIVER + BANKS + ROCKS + BRIDGE + DOCK + BANANA TREES
        val rCenters = mutableListOf<Pair<Float, Float>>()
        var z = -62f
        while (z <= 46f) {
            rCenters.add(riverCenterX(z) to z)
            z += 2.2f
        }
        mudB.riverStrip(rCenters, 0.02f, 4.5f, 2f, 6f, 0x8A7656, 0x5E4E3B)
        rWaterB.riverStrip(rCenters, 0.06f, 3.4f, 2f, 5f, 0x3A7485, 0x163F56)
        foamB.riverStrip(rCenters, 0.08f, 3.3f, 1f, 2.5f, 0xFFFFFF, 0xFFFFFF, -1.06f, -0.84f)
        foamB.riverStrip(rCenters, 0.08f, 3.3f, 1f, 2.5f, 0xFFFFFF, 0xFFFFFF, 0.84f, 1.06f)

        // River rocks
        repeat(34) {
            val p = rCenters[rng.nextInt(rCenters.size)]
            val side = if (rng.nextBoolean()) -1f else 1f
            val rx = p.first + side * (2.6f + rng.nextFloat() * 1.9f)
            val rs = 0.25f + rng.nextFloat() * 0.45f
            woodB.sphere(rs, rx, rs * 0.2f, p.second, sy = 0.58f, sz = 0.85f, rings = 5, sectors = 7, rgb = 0x80827E, organicSeed = it * 1.9f)
        }

        // Banana plants along banks
        for (i in 0 until 14) {
            val pz = -50f + i * 6.8f
            if (kotlin.math.abs(pz - 10f) < 4.5f) continue
            val side = if (i % 2 == 0) 1f else -1f
            val bx = riverCenterX(pz) + side * (5.2f + rng.nextFloat() * 1.6f)
            val bh = 2.1f + rng.nextFloat() * 0.5f
            leafB.cylinder(0.11f, 0.17f, bh, bx, bh * 0.5f, pz, 7, 0x628A38)
            for (k in 0 until 6) {
                val a = k * (2f * PI.toFloat() / 6f) + i * 0.5f
                val tipX = bx + cos(a) * 1.85f
                val tipZ = pz + sin(a) * 1.85f
                leafB.segment(Vec3f(bx, bh, pz), Vec3f(tipX, bh - 0.35f, tipZ), 0.16f, 5, 0x4C8628, caps = true)
            }
        }

        // Wooden arched bridge at z = 10
        val brX = riverCenterX(10f)
        for (i in 0..20) {
            val u = i / 20f
            val bx = brX - 5.2f + u * 10.4f
            val by = 0.35f + sin(u * PI.toFloat()) * 0.85f
            woodB.box(0.45f, 0.12f, 1.9f, bx, by, 10f, 0x7A5530)
            if (i % 4 == 0) {
                woodB.cylinder(0.07f, 0.07f, 0.88f, bx, by + 0.45f, 9.1f, 6, 0x7A5530)
                woodB.cylinder(0.07f, 0.07f, 0.88f, bx, by + 0.45f, 10.9f, 6, 0x7A5530)
            }
        }
        for (i in 0 until 20 step 4) {
            val u0 = i / 20f; val u1 = (i + 4) / 20f
            val x0 = brX - 5.2f + u0 * 10.4f; val y0 = 1.2f + sin(u0 * PI.toFloat()) * 0.85f
            val x1 = brX - 5.2f + u1 * 10.4f; val y1 = 1.2f + sin(u1 * PI.toFloat()) * 0.85f
            woodB.segment(Vec3f(x0, y0, 9.1f), Vec3f(x1, y1, 9.1f), 0.055f, 6, 0x7A5530)
            woodB.segment(Vec3f(x0, y0, 10.9f), Vec3f(x1, y1, 10.9f), 0.055f, 6, 0x7A5530)
        }

        // Angler wooden dock at z = -6
        val angX = riverCenterX(-6f) - 3.6f
        woodB.box(1.2f, 0.35f, 1.1f, angX, 0.17f, -6f, 0x7A5530)

        // Outfall concrete headwall at river bank for Z2 (-26)
        val outEdgeX = riverCenterX(Z2) - (3.2f + 0.5f * sin(Z2 / 9f))
        concB.box(0.5f, 1.4f, 2.2f, outEdgeX - 1.1f, 0.65f, Z2, 0xB9B7AE)
        val outJet = MeshBuilder().segment(
            Vec3f(outEdgeX + 0.15f, 0.8f, Z2),
            Vec3f(outEdgeX + 1.25f, 0.08f, Z2),
            0.13f, 8, 0xCFEFFF, caps = true
        ).build()

        // 9. ALL PROCESS PIPES + FLOW SEGMENTS
        val flows = mutableListOf<FlowSegment>()
        fun addPipe(pts: List<Vec3f>, r: Float, isWaste: Boolean, activeFn: () -> Boolean) {
            val targetB = if (isWaste) pipeWasteB else pipeWB
            val rgb = if (isWaste) 0x56685A else 0x1D5FB4
            targetB.pipePolyline(pts, r, rgb)

            val coreB = MeshBuilder().pipePolyline(pts, r * 0.58f, 0x45B2FF, withFlanges = false, withSupports = false)
            val cum = FloatArray(pts.size)
            for (i in 1 until pts.size) {
                cum[i] = cum[i - 1] + (pts[i] - pts[i - 1]).length()
            }
            flows.add(FlowSegment(pts, cum, cum.last().coerceAtLeast(0.1f), coreB.build(), activeFn))
        }

        val infOn = { isPumpOn("INF1") || isPumpOn("INF2") }
        val pitOn = { isPumpOn("PIT1") || isPumpOn("PIT2") }
        val secOn = { isPumpOn("SEC1") || isPumpOn("SEC2") }
        val sumOn = { listOf("SUM1", "SUM2", "SUM3", "SUM4").any(isPumpOn) }
        val disOn = { isPumpOn("DIS1") || isPumpOn("DIS2") }
        val uvOn = { isPumpOn("UV1") || isPumpOn("UV2") }

        // Sumur pipes
        sumX.forEachIndexed { idx, x ->
            val key = "SUM${idx + 1}"
            addPipe(listOf(Vec3f(x, 1.65f, -3f), Vec3f(x, 2.4f, -3f)), 0.11f, false) { isPumpOn(key) }
        }
        addPipe(listOf(Vec3f(-10f, 2.4f, -3f), Vec3f(3.6f, 2.4f, -3f)), 0.16f, false, sumOn)

        // Distribusi pipes
        addPipe(listOf(Vec3f(8.4f, 0.75f, -3f), Vec3f(9.2f, 0.75f, -3f), Vec3f(9.2f, 0.75f, -5.2f), Vec3f(10.0f, 0.75f, -5.2f)), 0.15f, false) { isPumpOn("DIS1") }
        addPipe(listOf(Vec3f(8.4f, 0.75f, -3f), Vec3f(9.2f, 0.75f, -3f), Vec3f(9.2f, 0.75f, -0.8f), Vec3f(10.0f, 0.75f, -0.8f)), 0.15f, false) { isPumpOn("DIS2") }
        addPipe(listOf(Vec3f(10.5f, 1.65f, -5.2f), Vec3f(10.5f, 2f, -5.2f), Vec3f(14.2f, 2f, -5.2f)), 0.15f, false) { isPumpOn("DIS1") }
        addPipe(listOf(Vec3f(10.5f, 1.65f, -0.8f), Vec3f(10.5f, 2f, -0.8f), Vec3f(14.2f, 2f, -0.8f)), 0.15f, false) { isPumpOn("DIS2") }
        addPipe(listOf(Vec3f(14.2f, 2f, -5.8f), Vec3f(14.2f, 2f, -0.2f)), 0.15f, false, disOn)
        listOf(-5.8f, -3f, -0.2f).forEach { oz ->
            addPipe(listOf(Vec3f(14.2f, 2f, oz), Vec3f(16.5f, 2f, oz)), 0.15f, false, disOn)
        }

        // UV pipes
        addPipe(listOf(Vec3f(-9f, 0.75f, 9f), Vec3f(-7.9f, 0.75f, 9f)), 0.15f, false) { isPumpOn("SUM2") }
        addPipe(listOf(Vec3f(-4.1f, 0.75f, 9f), Vec3f(-3.2f, 0.75f, 9f), Vec3f(-3.2f, 0.75f, 7.6f), Vec3f(-1.7f, 0.75f, 7.6f)), 0.15f, false) { isPumpOn("UV1") }
        addPipe(listOf(Vec3f(-4.1f, 0.75f, 9f), Vec3f(-3.2f, 0.75f, 9f), Vec3f(-3.2f, 0.75f, 10.4f), Vec3f(-1.7f, 0.75f, 10.4f)), 0.15f, false) { isPumpOn("UV2") }
        addPipe(listOf(Vec3f(-1.2f, 1.65f, 7.6f), Vec3f(-1.2f, 2f, 7.6f), Vec3f(3.4f, 2f, 7.6f)), 0.15f, false) { isPumpOn("UV1") }
        addPipe(listOf(Vec3f(-1.2f, 1.65f, 10.4f), Vec3f(-1.2f, 2f, 10.4f), Vec3f(3.4f, 2f, 10.4f)), 0.15f, false) { isPumpOn("UV2") }
        addPipe(listOf(Vec3f(3.4f, 2f, 7.6f), Vec3f(3.4f, 2f, 10.4f)), 0.15f, false, uvOn)
        addPipe(listOf(Vec3f(3.4f, 2f, 9f), Vec3f(5.2f, 2f, 9f)), 0.15f, false, uvOn)
        addPipe(listOf(Vec3f(6.75f, 1f, 9f), Vec3f(9f, 1f, 9f), Vec3f(9f, 1f, 7.4f), Vec3f(11f, 1f, 7.4f)), 0.15f, false, uvOn)
        addPipe(listOf(Vec3f(9f, 1f, 9f), Vec3f(9f, 1f, 10.6f), Vec3f(11f, 1f, 10.6f)), 0.15f, false, uvOn)

        // WWT pipes
        addPipe(listOf(Vec3f(-17.5f, 0.75f, Z1), Vec3f(-11.1f, 0.75f, Z1)), 0.15f, true, infOn)
        addPipe(listOf(Vec3f(-6.9f, 0.75f, Z1), Vec3f(-6.1f, 0.75f, Z1), Vec3f(-6.1f, 0.75f, Z1 - 1.6f), Vec3f(-4.3f, 0.75f, Z1 - 1.6f)), 0.15f, true) { isPumpOn("INF1") }
        addPipe(listOf(Vec3f(-6.9f, 0.75f, Z1), Vec3f(-6.1f, 0.75f, Z1), Vec3f(-6.1f, 0.75f, Z1 + 1.6f), Vec3f(-4.3f, 0.75f, Z1 + 1.6f)), 0.15f, true) { isPumpOn("INF2") }
        addPipe(listOf(Vec3f(-3.8f, 1.65f, Z1 - 1.6f), Vec3f(-3.8f, 2f, Z1 - 1.6f), Vec3f(-0.6f, 2f, Z1 - 1.6f)), 0.15f, true) { isPumpOn("INF1") }
        addPipe(listOf(Vec3f(-3.8f, 1.65f, Z1 + 1.6f), Vec3f(-3.8f, 2f, Z1 + 1.6f), Vec3f(-0.6f, 2f, Z1 + 1.6f)), 0.15f, true) { isPumpOn("INF2") }
        addPipe(listOf(Vec3f(-0.6f, 2f, Z1 - 1.6f), Vec3f(-0.6f, 2f, Z1 + 1.6f)), 0.15f, true, infOn)
        addPipe(listOf(Vec3f(-0.6f, 2f, Z1), Vec3f(1.5f, 2f, Z1)), 0.15f, true, infOn)
        addPipe(listOf(Vec3f(4.5f, 1.2f, Z1), Vec3f(4.5f, 0.5f, Z1), Vec3f(7.5f, 0.5f, Z1), Vec3f(7.5f, 0.95f, Z1)), 0.15f, true, infOn)
        addPipe(listOf(Vec3f(9.4f, 3f, Z1), Vec3f(10.2f, 3f, Z1), Vec3f(10.2f, 0.9f, Z1), Vec3f(10.6f, 0.9f, Z1)), 0.15f, true, infOn)
        addPipe(listOf(Vec3f(13.5f, 0.75f, Z1), Vec3f(14.2f, 0.75f, Z1), Vec3f(14.2f, 0.75f, Z1 - 1.6f), Vec3f(15f, 0.75f, Z1 - 1.6f)), 0.15f, true) { isPumpOn("PIT1") }
        addPipe(listOf(Vec3f(13.5f, 0.75f, Z1), Vec3f(14.2f, 0.75f, Z1), Vec3f(14.2f, 0.75f, Z1 + 1.6f), Vec3f(15f, 0.75f, Z1 + 1.6f)), 0.15f, true) { isPumpOn("PIT2") }
        addPipe(listOf(Vec3f(15.5f, 1.65f, Z1 - 1.6f), Vec3f(15.5f, 2f, Z1 - 1.6f), Vec3f(18.7f, 2f, Z1 - 1.6f)), 0.15f, true) { isPumpOn("PIT1") }
        addPipe(listOf(Vec3f(15.5f, 1.65f, Z1 + 1.6f), Vec3f(15.5f, 2f, Z1 + 1.6f), Vec3f(18.7f, 2f, Z1 + 1.6f)), 0.15f, true) { isPumpOn("PIT2") }
        addPipe(listOf(Vec3f(18.7f, 2f, Z1 - 1.6f), Vec3f(18.7f, 2f, Z1 + 1.6f)), 0.15f, true, pitOn)
        addPipe(listOf(Vec3f(18.7f, 2f, Z1), Vec3f(22f, 2f, Z1), Vec3f(22f, 1.2f, Z1)), 0.15f, true, pitOn)
        addPipe(listOf(Vec3f(22f, 0.7f, Z1 + 1.5f), Vec3f(22f, 0.7f, ZC), Vec3f(-10.8f, 0.7f, ZC), Vec3f(-10.8f, 0.7f, Z2), Vec3f(-9.8f, 0.7f, Z2)), 0.15f, true, pitOn)
        addPipe(listOf(Vec3f(-0.2f, 1f, Z2), Vec3f(1f, 1f, Z2), Vec3f(1f, 3f, Z2), Vec3f(4.7f, 3f, Z2)), 0.15f, true, pitOn)
        addPipe(listOf(Vec3f(9.3f, 3f, Z2), Vec3f(10.4f, 3f, Z2), Vec3f(10.4f, 2f, Z2), Vec3f(11.4f, 2f, Z2)), 0.15f, true, pitOn)
        addPipe(listOf(Vec3f(13.6f, 0.9f, Z2), Vec3f(16f, 0.9f, Z2)), 0.15f, true, pitOn)
        addPipe(listOf(Vec3f(18.3f, 0.8f, Z2), Vec3f(outEdgeX + 0.15f, 0.8f, Z2)), 0.15f, true, pitOn)

        // RAS recycle pipes
        val rA = -12.2f + WD; val rB = -10.2f + WD
        addPipe(listOf(Vec3f(7f, 0.9f, Z2), Vec3f(7f, 0.75f, -14.4f + WD), Vec3f(0.4f, 0.75f, -14.4f + WD), Vec3f(0.4f, 0.75f, rA), Vec3f(1f, 0.75f, rA)), 0.15f, true) { isPumpOn("SEC1") }
        addPipe(listOf(Vec3f(7f, 0.9f, Z2), Vec3f(7f, 0.75f, -14.4f + WD), Vec3f(0.4f, 0.75f, -14.4f + WD), Vec3f(0.4f, 0.75f, rB), Vec3f(1f, 0.75f, rB)), 0.15f, true) { isPumpOn("SEC2") }
        addPipe(listOf(Vec3f(1.5f, 1.65f, rA), Vec3f(1.5f, 2f, rA), Vec3f(4.9f, 2f, rA)), 0.15f, true) { isPumpOn("SEC1") }
        addPipe(listOf(Vec3f(1.5f, 1.65f, rB), Vec3f(1.5f, 2f, rB), Vec3f(4.9f, 2f, rB)), 0.15f, true) { isPumpOn("SEC2") }
        addPipe(listOf(Vec3f(4.9f, 2f, rA), Vec3f(4.9f, 2f, rB)), 0.15f, true, secOn)
        addPipe(listOf(Vec3f(4.9f, 2f, -11.2f + WD), Vec3f(4.9f, 2f, -9f + WD), Vec3f(-5f, 2f, -9f + WD), Vec3f(-5f, 1.3f, -13.2f + WD)), 0.15f, true, secOn)

        // 10. LIVING DYNAMIC MESHES (Truck, Birds, Ducks, Fish, People, Ghosts, Flag)
        val truckB = MeshBuilder()
        truckB.box(4.4f, 0.15f, 0.9f, -0.05f, 0.58f, 0f, 0x1B1D21)
        truckB.box(1.22f, 1.25f, 1.36f, 1.56f, 1.44f, 0f, 0xC3141B)
        truckB.box(0.08f, 0.56f, 1.2f, 2.18f, 1.64f, 0f, 0x1B2A38) // windshield
        truckB.box(0.2f, 0.2f, 1.5f, 2.27f, 0.7f, 0f, 0xDDE2E6) // chrome bumper
        truckB.box(0.08f, 0.14f, 0.24f, 2.21f, 0.98f, 0.5f, 0xFFF5D6) // headlight L
        truckB.box(0.08f, 0.14f, 0.24f, 2.21f, 0.98f, -0.5f, 0xFFF5D6) // headlight R
        truckB.cylinder(0.65f, 0.65f, 2.8f, -0.6f, 1.32f, 0f, 18, 0xDFE3E6, axis = 'x')
        truckB.sphere(0.65f, 0.8f, 1.32f, 0f, sx = 0.25f, rings = 6, sectors = 12, rgb = 0xDFE3E6)
        truckB.sphere(0.65f, -2.0f, 1.32f, 0f, sx = 0.25f, rings = 6, sectors = 12, rgb = 0xDFE3E6)
        val truckBody = truckB.build()

        // Side decal planes with PPLI logo
        val decB = MeshBuilder()
        // +Z side
        val d0 = decB.addVertex(-1.55f, 1.04f, 0.675f, 0f, 0f, 1f, 0f, 1f)
        val d1 = decB.addVertex(0.35f, 1.04f, 0.675f, 0f, 0f, 1f, 1f, 1f)
        val d2 = decB.addVertex(0.35f, 1.62f, 0.675f, 0f, 0f, 1f, 1f, 0f)
        val d3 = decB.addVertex(-1.55f, 1.62f, 0.675f, 0f, 0f, 1f, 0f, 0f)
        decB.addQuad(d0, d1, d2, d3)
        // -Z side
        val e0 = decB.addVertex(0.35f, 1.04f, -0.675f, 0f, 0f, -1f, 0f, 1f)
        val e1 = decB.addVertex(-1.55f, 1.04f, -0.675f, 0f, 0f, -1f, 1f, 1f)
        val e2 = decB.addVertex(-1.55f, 1.62f, -0.675f, 0f, 0f, -1f, 1f, 0f)
        val e3 = decB.addVertex(0.35f, 1.62f, -0.675f, 0f, 0f, -1f, 0f, 0f)
        decB.addQuad(e0, e1, e2, e3)
        val truckDecal = decB.build()

        val truckWheel = MeshBuilder().torus(0.28f, 0.11f, 0f, 0f, 0f, 14, 6, 0x151618, axis = 'z').cylinder(0.18f, 0.18f, 0.24f, 0f, 0f, 0f, 10, 0xCFD4DA, axis = 'z').build()

        // Simple sleek soaring bird
        val birdB = MeshBuilder()
        birdB.sphere(0.14f, 0f, 0f, 0f, sx = 2.0f, sy = 0.7f, sz = 0.75f, rings = 5, sectors = 7, rgb = 0xF6F6F0)
        birdB.segment(Vec3f(0.05f, 0.04f, 0f), Vec3f(-0.1f, 0.16f, 0.72f), 0.08f, 5, 0xF6F6F0, caps = true)
        birdB.segment(Vec3f(0.05f, 0.04f, 0f), Vec3f(-0.1f, 0.16f, -0.72f), 0.08f, 5, 0xF6F6F0, caps = true)
        val birdMesh = birdB.build()

        // Duck
        val duckB = MeshBuilder()
        duckB.sphere(0.25f, 0f, 0.08f, 0f, sx = 1.35f, sy = 0.75f, sz = 0.9f, rings = 6, sectors = 8, rgb = 0xF4F4EE)
        duckB.sphere(0.14f, 0.28f, 0.34f, 0f, rings = 5, sectors = 8, rgb = 0xF4F4EE)
        duckB.box(0.16f, 0.07f, 0.1f, 0.42f, 0.33f, 0f, 0xF08A1D)
        val duckMesh = duckB.build()

        // Fish
        val fishB = MeshBuilder()
        fishB.sphere(0.18f, 0f, 0f, 0f, sx = 2.1f, sy = 0.85f, sz = 0.48f, rings = 5, sectors = 8, rgb = 0xFF7A1A)
        fishB.box(0.22f, 0.26f, 0.04f, -0.4f, 0f, 0f, 0xFF8A2E)
        val fishMesh = fishB.build()

        fun buildHuman(vestHex: Int, helmetHex: Int): GlMesh {
            val hb = MeshBuilder()
            // Legs
            hb.cylinder(0.08f, 0.06f, 0.82f, 0f, 0.42f, -0.1f, 8, 0x34405A)
            hb.cylinder(0.08f, 0.06f, 0.82f, 0f, 0.42f, 0.1f, 8, 0x34405A)
            // Torso vest
            hb.cylinder(0.18f, 0.15f, 0.64f, 0f, 1.15f, 0f, 10, vestHex)
            hb.cylinder(0.185f, 0.185f, 0.06f, 0f, 1.18f, 0f, 10, 0xE6ECEF) // reflective stripe
            // Arms
            hb.cylinder(0.055f, 0.045f, 0.56f, 0f, 1.12f, -0.24f, 7, 0xE8E6DF)
            hb.cylinder(0.055f, 0.045f, 0.56f, 0f, 1.12f, 0.24f, 7, 0xE8E6DF)
            // Head + helmet
            hb.sphere(0.13f, 0f, 1.62f, 0f, rings = 6, sectors = 8, rgb = 0xC68E65)
            hb.sphere(0.15f, 0f, 1.68f, 0f, sy = 0.85f, rings = 6, sectors = 10, rgb = helmetHex)
            return hb.build()
        }

        val workerBody = buildHuman(0xB6E22B, 0xF08A1D)
        val opBodyUtl = buildHuman(0x2F86EE, 0xF4F4EE)
        val opBodyWwt = buildHuman(0xE8731C, 0xF2C200)

        // Ghost
        val ghostB = MeshBuilder()
        ghostB.cylinder(0.24f, 0.55f, 1.35f, 0f, 0.7f, 0f, 12, 0xE6F6FF)
        ghostB.sphere(0.28f, 0f, 1.4f, 0f, rings = 7, sectors = 10, rgb = 0xE6F6FF)
        val ghostMesh = ghostB.build()

        // Indonesian flag (Merah Putih)
        val flagRedMesh = MeshBuilder().box(2.0f, 0.65f, 0.04f, 1.04f, 6.55f, 0f, 0xD1232A).build()
        val flagWhiteMesh = MeshBuilder().box(2.0f, 0.65f, 0.04f, 1.04f, 5.9f, 0f, 0xF4F4EE).build()

        val fishList = (0 until 10).map { i ->
            FishAnim(
                baseZ = -34f + rng.nextFloat() * 38f,
                offX = (rng.nextFloat() - 0.5f) * 3.4f,
                speed = (0.6f + rng.nextFloat() * 0.9f) * (if (i % 2 == 0) 1f else -1f),
                phase = rng.nextFloat() * 6.28f,
                scale = 0.7f + rng.nextFloat() * 0.5f
            )
        }

        val unitSphere = MeshBuilder().sphere(1f, rings = 8, sectors = 12).build()
        val unitRing = MeshBuilder().ring(0.36f, 0.52f, 0f, 0f, 0f, 22).build()
        val unitQuad = MeshBuilder().planeXZ(1f, 1f).build()
        val flowRingMesh = MeshBuilder().cylinder(0.19f, 0.19f, 0.14f, 0f, 0f, 0f, 12, 0x8CE8FF, caps = false).build()
        val selRingMesh = MeshBuilder().torus(1.5f, 0.08f, 0f, 0.08f, 0f, 28, 6, 0xFFB703).build()

        val labels = listOf(
            LabelAnchor3D("l_sum", "Area Sumur", Vec3f(-4.8f, 3.6f, -3f), 0x0B5FD1, 0xFFFFFF, Area.UTL),
            LabelAnchor3D("l_dis", "Tanki Distribusi", Vec3f(6f, 6.6f, -3f), 0x12896B, 0xFFFFFF, Area.UTL),
            LabelAnchor3D("l_uv", "Filter UV", Vec3f(6f, 4.3f, 9f), 0x4B45A8, 0xFFFFFF, Area.UTL),
            LabelAnchor3D("l_indofood", "PT Indofood", Vec3f(-22.5f, 5.8f, Z1), 0x0B2A5C, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_inf", "Bak Influent", Vec3f(-9f, 3.1f, Z1), 0x1D63D6, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_rot", "Rotary Screen", Vec3f(3f, 3.9f, Z1), 0x334B6D, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_pri", "Primary Tank", Vec3f(7.5f, 5.1f, Z1), 0x12896B, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_eq", "Bak Ekualisasi", Vec3f(22f, 3.1f, Z1), 0xB26A00, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_aer", "Bak Aerasi", Vec3f(-5f, 3.1f, Z2), 0x6A5BE2, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_sec", "Secondary Tank", Vec3f(7f, 5.3f, Z2), 0x12896B, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_eff", "Effluent", Vec3f(12.5f, 4.5f, Z2), 0x1D63D6, 0xFFFFFF, Area.WWT),
            LabelAnchor3D("l_river", "Sungai", Vec3f(31f, 3.0f, Z2), 0x0B5FD1, 0xFFFFFF, null),
            LabelAnchor3D("l_kantor", "Kantor", Vec3f(-4f, 7.6f, 29f), 0x334B6D, 0xFFFFFF, null)
        )

        return WtpScene(
            skyDome = skyB.build(),
            ground = groundB.build(),
            concrete = concB.build(),
            paveMatte = matteB.build(),
            steel = steelB.build(),
            factoryWall = wallB.build(),
            windows = winB.build(),
            riverMud = mudB.build(),
            riverWater = rWaterB.build(),
            riverFoam = foamB.build(),
            basinWater = bWaterB.build(),
            trunksRocks = woodB.build(),
            foliage = leafB.build(),
            pipesWater = pipeWB.build(),
            pipesWaste = pipeWasteB.build(),
            lampBulbs = lampB.build(),
            uvPanel = uvPanel,
            rotaryDrum = rotaryDrum,
            clarifierArm1 = clarArm1,
            clarifierArm2 = clarArm2,
            pumpStatic = pumpStaticB.build(),
            pumpHandles = pumpHandles,
            unitSphere = unitSphere,
            unitRing = unitRing,
            unitQuad = unitQuad,
            flowRingMesh = flowRingMesh,
            selRingMesh = selRingMesh,
            flows = flows,
            truckBody = truckBody,
            truckDecal = truckDecal,
            truckWheel = truckWheel,
            birdMesh = birdMesh,
            duckMesh = duckMesh,
            fishMesh = fishMesh,
            workerBody = workerBody,
            opBodyUtl = opBodyUtl,
            opBodyWwt = opBodyWwt,
            ghostMesh = ghostMesh,
            flagRedMesh = flagRedMesh,
            flagWhiteMesh = flagWhiteMesh,
            lampPositions = lampPositions,
            fishList = fishList,
            labelAnchors = labels,
            riverOutfallX = outEdgeX + 1.25f,
            riverOutfallZ = Z2,
            aerationBubbles = bubbles,
            outfallJet = outJet
        )
    }

    fun samplePump(key: String): Pair<Float, Float>? = when (key) {
        "SUM1" -> -10f to -3f
        "SUM2" -> -6.6f to -3f
        "SUM3" -> -3.2f to -3f
        "SUM4" -> 0.2f to -3f
        "DIS1" -> 11.4f to -5.2f
        "DIS2" -> 11.4f to -0.8f
        "UV1" -> -0.3f to 7.6f
        "UV2" -> -0.3f to 10.4f
        "INF1" -> -2.9f to -39.6f
        "INF2" -> -2.9f to -36.4f
        "PIT1" -> 16.4f to -39.6f
        "PIT2" -> 16.4f to -36.4f
        "SEC1" -> 2.4f to -22.2f
        "SEC2" -> 2.4f to -20.2f
        else -> null
    }
}
