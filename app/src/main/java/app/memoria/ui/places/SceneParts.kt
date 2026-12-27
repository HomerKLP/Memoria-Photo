package app.memoria.ui.places

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One shape of a scene. [d] is SVG path data, or the words if [spacing] is set. A color is a name from [scenePalette] or "#RRGGBB".
 * [m] moves it into the scene: x' = m0 x + m2 y + m4, y' = m1 x + m3 y + m5.
 */
data class Piece(
    val d: String, val fill: String?, val stroke: String? = null, val width: Double = 1.0, val alpha: Double = 1.0, val dash: List<Double> = emptyList(),
    val round: Boolean = false, val roundJoin: Boolean = false, val evenOdd: Boolean = false, val spacing: Double? = null,
    val m: List<Double> = listOf(1.0, 0.0, 0.0, 1.0, 0.0, 0.0),
) {
    /** How much [m] makes it bigger; it never stretches. */
    val scale get() = sqrt(m[0] * m[0] + m[1] * m[1])
}

/** Pieces, back to front. */
typealias Art = List<Piece>

internal val nothing: Art = emptyList()
internal const val gold = "#E8B548"

internal fun nums(vararg n: Number) = n.map { it.toDouble() }

/** x, y, x, y, … */
internal fun pts(vararg n: Number) = nums(*n).chunked(2)

/** Half widths and heights from the ground up -> the whole outline. */
internal fun mirror(side: List<List<Double>>) = side.map { (w, h) -> listOf(-w, -h) } + side.reversed().map { (w, h) -> listOf(w, -h) }

internal fun pathOf(points: List<List<Double>>) = points.joinToString("L", "M", "Z") { (x, y) -> "$x $y" }

internal fun shape(d: String, v: String, alpha: Number = 1, evenOdd: Boolean = false): Art = listOf(Piece(d, v, alpha = alpha.toDouble(), evenOdd = evenOdd))

internal fun shape(points: List<List<Double>>, v: String, alpha: Number = 1) = shape(pathOf(points), v, alpha)

/** [round]: round ends, also on every dash. */
internal fun line(d: String, v: String, w: Number = 1.4, alpha: Number = 1, dash: String? = null, round: Boolean = true, roundJoin: Boolean = false): Art =
    listOf(Piece(d, null, v, w.toDouble(), alpha.toDouble(), dash?.split(" ")?.map { it.toDouble() }.orEmpty(), round, roundJoin))

internal fun rect(x: Number, y: Number, w: Number, h: Number, v: String, rx: Number = 0, alpha: Number = 1): Art {
    val (l, t, r, b) = listOf(x.toDouble(), y.toDouble(), x.toDouble() + w.toDouble(), y.toDouble() + h.toDouble())
    val c = rx.toDouble()
    return shape(
        if (c == 0.0) "M$l ${t}H${r}V${b}H${l}Z"
        else "M${l + c} ${t}H${r - c}A$c $c 0 0 1 $r ${t + c}V${b - c}A$c $c 0 0 1 ${r - c} ${b}H${l + c}A$c $c 0 0 1 $l ${b - c}V${t + c}A$c $c 0 0 1 ${l + c} ${t}Z",
        v, alpha,
    )
}

private fun oval(x: Number, y: Number, rx: Number, ry: Number) = (2 * rx.toDouble()).let { w -> "M${x.toDouble() - w / 2} ${y}a$rx $ry 0 1 0 $w 0a$rx $ry 0 1 0 ${-w} 0Z" }

internal fun circle(x: Number, y: Number, r: Number, v: String, ry: Number = r, alpha: Number = 1, stroke: String? = null): Art =
    listOf(Piece(oval(x, y, r, ry), v, stroke, alpha = alpha.toDouble()))

internal fun ring(x: Number, y: Number, r: Number, v: String, w: Number) = line(oval(x, y, r, r), v, w, round = false)

/** Bold words, centered on x 0. */
internal fun text(words: String, y: Number, size: Number, v: String, spacing: Number = 0): Art =
    listOf(Piece(words, v, spacing = spacing.toDouble() / size.toDouble(), m = nums(size, 0, 0, size, 0, y)))

private fun Art.moved(a: Double, b: Double, c: Double, d: Double, x: Number, y: Number) = map { p ->
    val m = p.m
    p.copy(
        m = listOf(
            a * m[0] + c * m[1], b * m[0] + d * m[1], a * m[2] + c * m[3], b * m[2] + d * m[3],
            a * m[4] + c * m[5] + x.toDouble(), b * m[4] + d * m[5] + y.toDouble(),
        ),
    )
}

internal fun at(x: Number, y: Number, s: Number, art: Art) = art.moved(s.toDouble(), 0.0, 0.0, s.toDouble(), x, y)

/** [degrees] clockwise. */
internal fun turned(x: Number, y: Number, degrees: Number, art: Art): Art {
    val a = degrees.toDouble() * PI / 180
    return art.moved(cos(a), sin(a), -sin(a), cos(a), x, y)
}

/** [k] -1 mirrors it left to right, 1 leaves it. */
internal fun flipped(x: Number, y: Number, k: Number, art: Art) = art.moved(k.toDouble(), 0.0, 0.0, 1.0, x, y)

/** A thin line around everything that has none. */
internal fun outlined(v: String, w: Number, art: Art) = art.map { if (it.stroke == null) it.copy(stroke = v, width = w.toDouble()) else it }

/** Other colors for some names. What is a "#RRGGBB" already stays. */
internal fun Art.recolored(vararg names: Pair<String, String>): Art {
    val to = names.toMap()
    return map { it.copy(fill = to[it.fill] ?: it.fill, stroke = to[it.stroke] ?: it.stroke) }
}

internal fun arch(x: Number, y: Number, w: Number, h: Number, v: String = "l5"): Art {
    val (cx, b, r, up) = nums(x, y, w, h)
    return shape("M${cx - r} ${b}V${b - up + r}A$r $r 0 0 1 ${cx + r} ${b - up + r}V${b}Z", v)
}

internal fun dome(x: Number, y: Number, w: Number, up: Number, v: String = "tw"): Art {
    val (cx, b, r, h) = nums(x, y, w, up)
    return shape("M${cx - r} ${b}C${cx - r} ${b - h * .6} ${cx - r * .6} ${b - h} $cx ${b - h}C${cx + r * .6} ${b - h} ${cx + r} ${b - h * .6} ${cx + r} ${b}Z", v)
}

internal fun onion(x: Number, y: Number, w: Number, v: String = "tw"): Art {
    val (cx, b, r) = nums(x, y, w)
    return shape(
        "M${cx - r * .6} ${b}C${cx - r * 1.5} ${b - r} ${cx - r * .9} ${b - r * 1.8} $cx ${b - r * 2.9}C${cx + r * .9} ${b - r * 1.8} ${cx + r * 1.5} ${b - r} ${cx + r * .6} ${b}Z",
        v,
    )
}

/** A column of lit windows. */
internal fun lit(x: Number, y1: Number, y2: Number, w: Number = 2.6) = line("M$x ${y1}V$y2", "hi", w, alpha = .75, dash = "3 6")

/** On top of a wall. */
internal fun teeth(x: Number, y: Number, w: Number): Art {
    val n = (w.toDouble() / 6).roundToInt()
    return (0 until n).flatMap { i -> rect(x.toDouble() + i * w.toDouble() / n + 1, y.toDouble() - 4, 3.6, 5, "tw") }
}

/** Eiffel Tower: 324 m drawn 174 high; the legs follow the real curve closely enough. */
internal fun eiffel(): Art {
    fun half(h: Double) = 33 * exp(-h / 51) + .8
    fun steps(a: Int, b: Int, n: Int) = List(n + 1) { a + (b - a) * it.toDouble() / n }
    fun hole(a: Int, b: Int, t: Int) = pathOf(mirror(steps(a, b, 4).map { listOf(max(.2, half(it) - t), it) }))
    val out = pathOf(mirror(steps(0, 158, 12).map { listOf(half(it), it) } + pts(.7, 160, .6, 174)))
    val arch = pathOf(List(13) { listOf(-19 * cos(PI * it / 12), -23 * sin(PI * it / 12)) })
    val cross = pts(36, 57, 66, 80, 80, 94, 94, 108, 108, 122).joinToString("") { (a, b) -> "M${-half(a)} ${-a}L${half(b)} ${-b}M${half(a)} ${-a}L${-half(b)} ${-b}" }
    return shape(out + arch + hole(36, 56, 6) + hole(66, 92, 4), "tw", evenOdd = true) + line(cross, "tw", 1, round = false) +
        rect(-21.5, -34, 43, 5, "tw") + rect(-12.5, -63, 25, 4, "tw") + rect(-4, -149, 8, 3, "tw") + line("M-21 -31.5H21M-12 -61H12", "hs", 1, round = false)
}

/** Wat Arun's prang: stepped base, ribbed tower, thin crown. */
internal fun prang() =
    shape(mirror(pts(34, 0, 34, 8, 29, 8, 27, 20, 23, 20, 21, 33, 17, 33, 15, 46, 11.5, 46, 11, 70, 9.4, 92, 6.6, 108, 3.4, 117, 1.3, 121, 1.1, 130, 0, 142)), "tw") +
        pts(8, 29, 20, 23, 33, 17, 46, 11.5, 56, 11, 66, 11, 76, 10.4, 86, 9.6, 96, 8.4, 105, 6.8).flatMap { (h, w) -> line("M${-w} ${-h}H$w", "hs", 1.6, round = false) } +
        shape("M-3.5 -46v-9a3.5 4.5 0 0 1 7 0v9zM-4 -20v-7a4 5 0 0 1 8 0v7z", "hi")

/** Thai hall: three stacked gables with curled ends. */
internal fun thaiHall() = pts(0, 1, 15, .74, 28, .48).flatMap { (h, k) ->
    shape("M${-44 * k} ${-24 - h}q${24 * k} -2 ${44 * k} -24q${20 * k} 22 ${44 * k} 24l3 -5l-1 9H${-44 * k - 2}l-1 -9z", "tw") +
        line("M${-36 * k} ${-25 - h}q${20 * k} -2 ${36 * k} -18q${16 * k} 16 ${36 * k} 18", "hs", 1.6, round = false)
} + shape("M0 -74q-3 -8 1 -14q0 8 2 14z", "tw") + rect(-34, -22, 68, 22, "tw") + nums(-26, -13, 0, 13, 26).flatMap { x -> rect(x - 2.5, -17, 5, 17, "hi", alpha = .8) }

/** Snow peak: a lit side, a shaded side, and a ragged snow line. */
internal fun peak(x: Number, y: Number, w: Number, s: Double): Art {
    val h = 200 - y.toDouble()
    fun side(v: String, vararg n: Number) = shape(pts(*n).map { (dx, dy) -> listOf(x.toDouble() + w.toDouble() * dx, y.toDouble() + h * dy) }, v)
    return side("l1", 0, 0, -.3, .36, -.42, .42, -1, 1, 1, 1, .52, .5, .38, .43) +
        side("l2", 0, 0, .38, .43, .52, .5, 1, 1, .1, 1, .2, .6, .02, .32) +
        side(
            "hi", 0, 0, -.3 * s / .36, s, -.17, s * .82, -.11, s * 1.2, -.02, s * .9, .05, s * 1.35, .13, s * .95, .22, s * 1.12, .38 * s / .43, s,
        ) +
        side("hs", 0, 0, .38 * s / .43, s, .22, s * 1.12, .13, s * .95, .05, s * 1.35, .02, s * .8)
}

internal fun spruce(x: Number, y: Number, h: Number, v: String) = shape(
    mirror(pts(1.2, 0, 1.2, .1, 6, .1, 3.4, .36, 4.8, .36, 2.6, .6, 3.6, .6, 1.6, .82, 2, .82, .1, 1).map { (w, k) -> listOf(w * h.toDouble() / 34, k * h.toDouble()) })
        .map { (a, b) -> listOf(x.toDouble() + a, y.toDouble() + b) },
    v,
)

internal fun palm(x: Double, y: Double, h: Double, lean: Double) =
    line("M$x ${y}q${-lean * .2} ${-h * .6} $lean ${-h}", "l5", 3.4) + at(
        x + lean, y - h, h / 70,
        pts(-34, 8, -30, -12, -14, -24, 12, -24, 30, -12, 35, 8, -18, 22, 19, 22)
            .flatMap { (a, b) -> shape("M0 0Q${a * .5} ${b * .5 - 14} $a ${b}Q${a * .5} ${b * .5 - 4} 0 0Z", "l5") },
    )

/** A round tree; the trunk ends under the ground. */
internal fun puff(x: Double, y: Double, r: Double) = circle(x, y, r, "l5") + circle(x - r * .8, y + r * .5, r * .75, "l5") +
    circle(x + r * .8, y + r * .5, r * .8, "l5") + rect(x - 1.5, y, 3, 234 - y, "l5")
