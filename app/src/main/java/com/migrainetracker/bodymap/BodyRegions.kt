package com.migrainetracker.bodymap

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class Pt(val x: Float, val y: Float)

data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    fun contains(p: Pt) = p.x >= l && p.x < r && p.y >= t && p.y < b
    fun mirrored(width: Float) = Box(width - r, t, width - l, b)
}

/** A selectable area: the part of its layer's outline that falls inside [box]. */
data class Area(val regionId: String, val box: Box)

/** A closed outline (head, neck, torso, ear) and the selectable areas inside it. */
data class Layer(val outline: List<Pt>, val areas: List<Area>)

enum class ViewKind(val label: String, val hint: String) {
    FRONT("Front", "Facing you: your right side is on the left of the picture"),
    BACK("Back", "From behind: your left side is on the left of the picture"),
    LEFT("Left", "Your left side (face pointing left)"),
    RIGHT("Right", "Your right side (face pointing right)"),
}

data class BodyView(
    val kind: ViewKind,
    /** Drawn bottom to top; hit-testing runs top to bottom. */
    val layers: List<Layer>,
    /** Open decorative polylines (eyes, nose, spine...). */
    val details: List<List<Pt>>,
) {
    fun hitTest(p: Pt): String? {
        for (layer in layers.asReversed()) {
            if (!pointInPolygon(p, layer.outline)) continue
            layer.areas.firstOrNull { it.box.contains(p) }?.let { return it.regionId }
        }
        return null
    }
}

enum class BodyArea(val label: String) { HEAD("Head"), NECK("Neck"), SHOULDERS_BACK("Shoulders & back") }

enum class Side(val label: String) { LEFT("Left"), RIGHT("Right"), CENTER("Center / both") }

object BodyRegions {
    const val WIDTH = 100f
    const val HEIGHT = 170f

    val labels: Map<String, String> = linkedMapOf(
        "right_top_head" to "Right top of head",
        "left_top_head" to "Left top of head",
        "right_forehead" to "Right forehead",
        "left_forehead" to "Left forehead",
        "right_temple" to "Right temple",
        "left_temple" to "Left temple",
        "right_eye" to "Behind right eye",
        "left_eye" to "Behind left eye",
        "right_cheek" to "Right cheek / sinus",
        "left_cheek" to "Left cheek / sinus",
        "right_jaw" to "Right jaw / TMJ",
        "left_jaw" to "Left jaw / TMJ",
        "right_ear" to "Right ear",
        "left_ear" to "Left ear",
        "right_back_head" to "Right back of head",
        "left_back_head" to "Left back of head",
        "right_base_skull" to "Right base of skull",
        "left_base_skull" to "Left base of skull",
        "right_front_neck" to "Right front of neck",
        "left_front_neck" to "Left front of neck",
        "right_back_neck" to "Right back of neck",
        "left_back_neck" to "Left back of neck",
        "right_shoulder" to "Right shoulder",
        "left_shoulder" to "Left shoulder",
        "right_trapezius" to "Right trapezius",
        "left_trapezius" to "Left trapezius",
        "upper_spine" to "Upper spine",
        "lower_spine" to "Lower spine",
        "right_upper_back" to "Right upper back",
        "left_upper_back" to "Left upper back",
        "right_lower_back" to "Right lower back",
        "left_lower_back" to "Left lower back",
    )

    fun label(id: String): String = labels[id] ?: id

    const val LEGACY_TOP_HEAD = "top_head"

    /** Converts region ids from older app versions ("top_head" became left + right halves). */
    fun upgradeIds(ids: List<String>): List<String> =
        if (LEGACY_TOP_HEAD !in ids) ids
        else ids.flatMap { if (it == LEGACY_TOP_HEAD) listOf("right_top_head", "left_top_head") else listOf(it) }.distinct()

    fun area(id: String): BodyArea = when {
        "neck" in id -> BodyArea.NECK
        listOf("shoulder", "trapezius", "back", "spine").any { it in id } && "back_head" !in id -> BodyArea.SHOULDERS_BACK
        else -> BodyArea.HEAD
    }

    fun side(id: String): Side = when {
        id.startsWith("left_") -> Side.LEFT
        id.startsWith("right_") -> Side.RIGHT
        else -> Side.CENTER
    }

    private const val A = -1000f // effectively "unbounded" box edge
    private const val Z = 1000f

    private val headFront = ellipse(50f, 32f, 21f, 27f)
    private val earFrontL = ellipse(28.5f, 34f, 3.2f, 7f) // viewer-left ear
    private val earFrontR = ellipse(71.5f, 34f, 3.2f, 7f)
    private val neckFront = listOf(Pt(40f, 54f), Pt(60f, 54f), Pt(61f, 76f), Pt(39f, 76f))
    private val torsoFront = listOf(
        Pt(39f, 74f), Pt(61f, 74f), Pt(84f, 80f), Pt(93f, 92f), Pt(90f, HEIGHT),
        Pt(10f, HEIGHT), Pt(7f, 92f), Pt(16f, 80f),
    )

    private val front = BodyView(
        ViewKind.FRONT,
        layers = listOf(
            Layer(torsoFront, listOf(
                Area("right_shoulder", Box(A, 74f, 36f, 100f)),
                Area("left_shoulder", Box(64f, 74f, Z, 100f)),
            )),
            Layer(neckFront, listOf(
                Area("right_front_neck", Box(A, A, 50f, Z)),
                Area("left_front_neck", Box(50f, A, Z, Z)),
            )),
            Layer(headFront, listOf(
                Area("right_top_head", Box(A, A, 50f, 14f)),
                Area("left_top_head", Box(50f, A, Z, 14f)),
                Area("right_temple", Box(A, 14f, 38f, 36f)),
                Area("left_temple", Box(62f, 14f, Z, 36f)),
                Area("right_forehead", Box(38f, 14f, 50f, 26f)),
                Area("left_forehead", Box(50f, 14f, 62f, 26f)),
                Area("right_eye", Box(38f, 26f, 50f, 36f)),
                Area("left_eye", Box(50f, 26f, 62f, 36f)),
                Area("right_cheek", Box(A, 36f, 50f, 47f)),
                Area("left_cheek", Box(50f, 36f, Z, 47f)),
                Area("right_jaw", Box(A, 47f, 50f, Z)),
                Area("left_jaw", Box(50f, 47f, Z, Z)),
            )),
            Layer(earFrontL, listOf(Area("right_ear", Box(A, A, Z, Z)))),
            Layer(earFrontR, listOf(Area("left_ear", Box(A, A, Z, Z)))),
        ),
        details = listOf(
            listOf(Pt(40f, 30f), Pt(46f, 30f)),
            listOf(Pt(54f, 30f), Pt(60f, 30f)),
            listOf(Pt(50f, 33f), Pt(48f, 41f), Pt(51f, 41f)),
            listOf(Pt(45f, 48f), Pt(50f, 49f), Pt(55f, 48f)),
        ),
    )

    private val back = BodyView(
        ViewKind.BACK,
        layers = listOf(
            Layer(torsoFront, listOf(
                Area("left_shoulder", Box(A, 74f, 30f, 96f)),
                Area("left_trapezius", Box(30f, 74f, 50f, 96f)),
                Area("right_trapezius", Box(50f, 74f, 70f, 96f)),
                Area("right_shoulder", Box(70f, 74f, Z, 96f)),
                Area("left_upper_back", Box(A, 96f, 45f, 130f)),
                Area("upper_spine", Box(45f, 96f, 55f, 130f)),
                Area("right_upper_back", Box(55f, 96f, Z, 130f)),
                Area("left_lower_back", Box(A, 130f, 45f, Z)),
                Area("lower_spine", Box(45f, 130f, 55f, Z)),
                Area("right_lower_back", Box(55f, 130f, Z, Z)),
            )),
            Layer(neckFront, listOf(
                Area("left_back_neck", Box(A, A, 50f, Z)),
                Area("right_back_neck", Box(50f, A, Z, Z)),
            )),
            Layer(headFront, listOf(
                Area("left_top_head", Box(A, A, 50f, 16f)),
                Area("right_top_head", Box(50f, A, Z, 16f)),
                Area("left_back_head", Box(A, 16f, 50f, 40f)),
                Area("right_back_head", Box(50f, 16f, Z, 40f)),
                Area("left_base_skull", Box(A, 40f, 50f, Z)),
                Area("right_base_skull", Box(50f, 40f, Z, Z)),
            )),
            Layer(earFrontL, listOf(Area("left_ear", Box(A, A, Z, Z)))),
            Layer(earFrontR, listOf(Area("right_ear", Box(A, A, Z, Z)))),
        ),
        details = listOf(
            listOf(Pt(50f, 78f), Pt(50f, HEIGHT - 2f)),
            listOf(Pt(28f, 104f), Pt(36f, 116f), Pt(42f, 104f)),
            listOf(Pt(72f, 104f), Pt(64f, 116f), Pt(58f, 104f)),
        ),
    )

    // Left profile: face points to the left of the picture.
    private val headSide = ellipse(52f, 32f, 24f, 27f)
    private val earSide = ellipse(54f, 36f, 4.5f, 7.5f)
    private val neckSide = listOf(Pt(44f, 54f), Pt(66f, 54f), Pt(68f, 78f), Pt(42f, 78f))
    private val torsoSide = listOf(
        Pt(40f, 76f), Pt(70f, 76f), Pt(76f, 92f), Pt(74f, HEIGHT), Pt(36f, HEIGHT), Pt(34f, 92f),
    )

    private val left = BodyView(
        ViewKind.LEFT,
        layers = listOf(
            Layer(torsoSide, listOf(
                Area("left_shoulder", Box(A, 76f, Z, 96f)),
                Area("left_upper_back", Box(58f, 96f, Z, 130f)),
                Area("left_lower_back", Box(58f, 130f, Z, Z)),
            )),
            Layer(neckSide, listOf(
                Area("left_front_neck", Box(A, A, 55f, Z)),
                Area("left_back_neck", Box(55f, A, Z, Z)),
            )),
            Layer(headSide, listOf(
                Area("left_top_head", Box(A, A, Z, 14f)),
                Area("left_forehead", Box(A, 14f, 42f, 28f)),
                Area("left_eye", Box(A, 28f, 42f, 38f)),
                Area("left_cheek", Box(A, 38f, 44f, 50f)),
                Area("left_jaw", Box(A, 50f, 60f, Z)),
                Area("left_jaw", Box(44f, 38f, 60f, 50f)),
                Area("left_temple", Box(42f, 14f, 62f, 38f)),
                Area("left_back_head", Box(62f, 14f, Z, 40f)),
                Area("left_base_skull", Box(60f, 40f, Z, Z)),
            )),
            Layer(earSide, listOf(Area("left_ear", Box(A, A, Z, Z)))),
        ),
        details = listOf(
            listOf(Pt(28.5f, 27f), Pt(23f, 40f), Pt(29f, 42f)),
            listOf(Pt(32f, 31f), Pt(37f, 31f)),
            listOf(Pt(30f, 48f), Pt(35f, 48f)),
        ),
    )

    private val right = left.mirrored(ViewKind.RIGHT)

    val views: Map<ViewKind, BodyView> = mapOf(
        ViewKind.FRONT to front,
        ViewKind.BACK to back,
        ViewKind.LEFT to left,
        ViewKind.RIGHT to right,
    )

    fun view(kind: ViewKind): BodyView = views.getValue(kind)

    private fun BodyView.mirrored(kind: ViewKind): BodyView {
        fun List<Pt>.m() = map { Pt(WIDTH - it.x, it.y) }
        fun swap(id: String) = when {
            id.startsWith("left_") -> "right_" + id.removePrefix("left_")
            id.startsWith("right_") -> "left_" + id.removePrefix("right_")
            else -> id
        }
        return BodyView(
            kind,
            layers.map { l -> Layer(l.outline.m(), l.areas.map { Area(swap(it.regionId), it.box.mirrored(WIDTH)) }) },
            details.map { it.m() },
        )
    }
}

fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 56): List<Pt> =
    (0 until n).map { i ->
        val a = 2 * PI * i / n
        Pt(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat())
    }

fun pointInPolygon(p: Pt, poly: List<Pt>): Boolean {
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
        val a = poly[i]
        val b = poly[j]
        if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
        j = i
    }
    return inside
}
