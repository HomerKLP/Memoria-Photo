package app.memoria.ui.places

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A place's own building or thing: it stands on 0, 0 and grows up. [w] half its width, [h] its height, [color] only if everyone knows it.
 * [far]: on a hill behind the town. [wide]: a bridge as long as the scene.
 */
internal class Landmark(val w: Int = 0, val h: Int, val far: Boolean = false, val wide: Boolean = false, val color: String? = null, val draw: () -> Art)

private fun sq(x: Double) = x * x

/** The Golden Gate is this one in red. */
private fun suspensionBridge(): Art {
    val a = 92.0
    val b = 264.0
    val top = 100.0
    val deck = 14.0
    fun cable(x: Double) = when { // three hanging curves
        x < a -> deck + (top - deck) * sq(x + 60) / sq(a + 60)
        x > b -> deck + (top - deck) * sq(420 - x) / sq(420 - b)
        else -> 24 + (top - 24) * sq((x - (a + b) / 2) / ((b - a) / 2))
    }
    val xs = List(61) { i -> i * 6.0 }
    return line(xs.joinToString("L", "M") { x -> "$x ${-cable(x)}" }, "tw", 2.4) +
        xs.filterIndexed { i, x -> i % 2 != 0 && abs(x - a) > 5 && abs(x - b) > 5 }.flatMap { x -> line("M$x ${-cable(x)}V${-deck}", "tw", 1, alpha = .7) } +
        nums(a, b).flatMap { x ->
            shape(pts(x - 6, 8, x - 4, -top - 4, x + 4, -top - 4, x + 6, 8), "tw") + line("M${x - 5} ${-top + 14}H${x + 5}M${x - 5} -54H${x + 5}", "hs", 1.6)
        } + rect(0, -deck - 1, 360, 5, "tw") + line("M0 ${-deck - 1}H360", "hs", 1)
}

/** By tag. */
internal val landmarks: Map<String, Landmark> = mapOf(
    "eiffel_tower" to Landmark(w = 36, h = 174) {
        eiffel()
    },
    "sacre_coeur" to Landmark(w = 24, h = 60) {
        at(0, -12, 1.2, shape("M-20 10V-12H20V10ZM-7 -12C-9 -26 -4 -33 0 -40C4 -33 9 -26 7 -12ZM-17 -12C-18 -20 -15 -23 -13 -27C-11 -23 -8 -20 -9 -12ZM9 -12C8 -20 11 -23 13 -27C15 -23 18 -20 17 -12Z", "tw"))
    },
    "wat_arun" to Landmark(w = 56, h = 142) {
        at(-42, 0, .42, prang()) + at(42, 0, .42, prang()) + prang()
    },
    "thai_hall" to Landmark(w = 44, h = 88) {
        thaiHall()
    },
    "duomo" to Landmark(w = 60, h = 138) {
        fun spike(x: Double, y: Double, h: Double) = shape(pts(x - 2.6, y, x, y - h, x + 2.6, y), "tw") + circle(x, y - h, 1.1, "hi")
        shape(pts(-9, -60, -4, -108, 0, -136, 4, -108, 9, -60), "tw") + circle(0, -137, 2, "hi") +
            listOf(nums(14, 100), nums(24, 92)).flatMap { (x, h) -> spike(-x, -58.0, h - 58) + spike(x, -58.0, h - 58) } +
            shape(mirror(pts(58, 0, 58, 44, 38, 58, 18, 72, 0, 82)), "tw") +
            listOf(nums(58, 44), nums(38, 58), nums(18, 72)).flatMap { (x, h) -> nums(-x, x).flatMap { a -> rect(a - 3, -h - 4, 6, h + 4, "tw") +
                spike(a, -h - 4, 18.0) + line("M$a -2V${-h}", "hs", 1.2) } } +
            line("M-58 -44L-38 -58L-18 -72L0 -82L18 -72L38 -58L58 -44", "hs", 1.6) +
            listOf(nums(-48, 13), nums(-28, 16), nums(0, 22), nums(28, 16), nums(48, 13)).flatMap { (x, h) -> shape("M${x - 5} 0V${-h}Q$x ${-h - 8} ${x + 5} ${-h}V0Z", "l5") } +
            listOf(nums(-28, 36), nums(0, 44), nums(28, 36)).flatMap { (x, y) -> shape("M${x - 4} ${-y + 8}V${-y - 4}Q$x ${-y - 11} ${x + 4} ${-y - 4}V${-y + 8}Z", "hi") }
    },
    "hollywood_sign" to Landmark(w = 60, h = 62, far = true) {
        at(0, -8, 1, shape("M-250 10C-190 -30 -120 -34 -70 -36S-20 -66 30 -64S110 -36 150 -44V60H-250Z", "l2") +
            shape("M-250 24C-150 -6 -80 -10 -20 -22S80 -30 150 -8V60H-250Z", "l3", alpha = .55) +
            nums(-42, -25, -8, 9, 26, 42).flatMap { x -> line("M$x -38V-30", "l4", 1.2) } + text("HOLLYWOOD", -38, 14, "#FFFFFF", spacing = 1))
    },
    "kok_tobe" to Landmark(w = 40, h = 134, far = true) {
        // the wooded hill, the cable car up from the town, and the tower with its two decks and striped mast
        val woods = listOf(
            nums(-74, -20, 13), nums(-64, -25, 17), nums(-55, -29, 14), nums(-45, -34, 19), nums(-36, -38, 15), nums(-27, -41, 18), nums(-18, -43, 13),
            nums(20, -44, 14), nums(29, -43, 19), nums(38, -41, 15), nums(48, -38, 18), nums(58, -36, 13), nums(69, -33, 16), nums(80, -30, 12),
        )
        shape("M-250 6C-200 -8 -150 -4 -110 -12C-76 -20 -46 -46 2 -47C46 -47 80 -28 140 -20V60H-250Z", "l3") +
            shape("M2 -47C46 -47 80 -28 140 -20V60H52C58 20 34 -20 2 -47Z", "l4", alpha = .3) + woods.flatMap { (x, y, h) -> spruce(x, y + 4, h, "l4") } +
            line("M-10 -52Q-90 -34 -190 4", "l5", 1) + line("M-74 -34v5", "l5", 1) + rect(-79, -30, 10, 7, "#C9564E", rx = 2) +
            shape("M-15 -44V-50Q-15 -53 -11 -53H11Q15 -53 15 -50V-44Z", "l5") + line("M-11 -48.5H11", "hi", 2, dash = "2 3", round = false) +
            shape(pts(-6.5, -52, -3, -72, -2.3, -98, 2.3, -98, 3, -72, 6.5, -52), "tw") + line("M-1 -56L-.6 -96", "hs", .8, alpha = .7) +
            shape(pts(-3, -76, -7.5, -81, -7.5, -85, -5, -87, 5, -87, 7.5, -85, 7.5, -81, 3, -76), "tw") + line("M-6.5 -83H6.5", "hi", 1.8, dash = "1.8 1.4", round = false) +
            shape(pts(-2.3, -97, -5, -100, -5, -103, -2, -105, 2, -105, 5, -103, 5, -100, 2.3, -97), "tw") + line("M-4 -101.5H4", "hi", 1.4, dash = "1.4 1.2", round = false) +
            line("M0 -104V-134", "#F4F1EA", 1.8, round = false) + line("M0 -104V-134", "#D05440", 1.8, dash = "5 5", round = false)
    },
    "city_gates" to Landmark(w = 66, h = 116) {
        fun tower(x: Double, mark: Art) = at(x, 0, 1, rect(-19, -80, 38, 80, "tw") + rect(-14, -96, 28, 17, "tw") + rect(-9, -106, 18, 11, "tw") +
            shape(pts(-9, -106, 0, -116, 9, -106), "tw") + line("M-19 -80H19M-14 -96H14M-19 -20H19", "hs", 1.6) +
            nums(-17, 17).flatMap { a -> shape(pts(a - 2, -80, a, -90, a + 2, -80), "tw") } +
            nums(-13, -4.5, 4, 12).flatMap { a -> nums(72, 60, 48, 36, 14).flatMapIndexed { i, y -> rect(a - 1.5, -y, 3.4, 6.5, "hi", rx = .6, alpha = if ((i * 3 + a.roundToInt()) % 4 != 0) .85 else .3) } } + mark)
        nums(-1, 1).flatMap { s -> rect(if (s < 0) -72 else 52, -42, 20, 42, "tw") + line("M${s * 53} -42H${s * 71}", "hs", 1.6) } +
            tower(-33.0, circle(0, -88, 6, "hi") + line("M0 -88V-92M0 -88H2.8", "l5", 1.2)) + tower(33.0, circle(0, -88, 4.5, "hs"))
    },
    "national_library" to Landmark(w = 32, h = 80) {
        rect(-26, -10, 52, 10, "tw") +
            at(0, -44, 1, shape(pts(-14, -34, 14, -34, 32, -14, 32, 12, 14, 34, -14, 34, -32, 12, -32, -14), "tw") +
                shape(pts(-14, -34, 14, -34, 10, -12, -10, -12), "hs") + shape(pts(-10, -12, 10, -12, 10, 12, -10, 12), "hi", alpha = .7) +
                line("M-14 -34L-10 -12L-32 -14M14 -34L10 -12L32 -14M-14 34L-10 12L-32 12M14 34L10 12L32 12M-10 -12V12M10 -12V12M-10 12H10", "hs", 1.2))
    },
    "blue_mosque" to Landmark(w = 70, h = 136) {
        fun minaret(x: Double, h: Double) = shape(pts(x - 3.2, 0, x - 2.4, -h, x + 2.4, -h, x + 3.2, 0), "tw") +
            line(nums(.46, .68).joinToString("") { k -> "M${x - 4} ${-h * k}h8" }, "hs") + shape(pts(x - 3.2, -h, x, -h - 14, x + 3.2, -h), "tw")
        fun domeWithTip(x: Double, y: Double, r: Double, h: Double) = shape("M${x - r} ${y}C${x - r} ${y - h * .55} ${x - r * .62} ${y - h} $x ${y - h}C${x + r * .62} ${y - h} ${x + r} ${y - h * .55} ${x + r} ${y}Z", "tw") +
            line("M$x ${y - h}v-7", "hi") + line("M${x - r} ${y}H${x + r}", "hs")
        minaret(-66.0, 108.0) + minaret(-46.0, 122.0) + minaret(46.0, 122.0) + minaret(66.0, 108.0) + rect(-60, -16, 120, 16, "tw") +
            rect(-48, -38, 96, 38, "tw") + rect(-38, -48, 76, 11, "tw") + domeWithTip(0.0, -48.0, 40.0, 34.0) + domeWithTip(-38.0, -24.0, 20.0, 14.0) +
            domeWithTip(38.0, -24.0, 20.0, 14.0) + nums(-34, -20, 20, 34).flatMap { x -> shape("M${x - 3} -8V-18Q$x -24 ${x + 3} -18V-8Z", "hi") } +
            shape("M-7 0V-14Q0 -24 7 -14V0Z", "l5")
    },
    "galata_tower" to Landmark(w = 14, h = 78) {
        shape(pts(-10, 0, -8, -34, -10, -36, -10, -52, 10, -52, 10, -36, 8, -34, 10, 0), "tw") + shape(pts(-11, -52, 0, -78, 11, -52), "l4") +
            nums(-5, 0, 5).flatMap { x -> rect(x - 1.2, -48, 2.4, 7, "hi") } + line("M-10 -36H10", "hs")
    },
    "tokyo_tower" to Landmark(w = 30, h = 180, color = "#DE5648") {
        val side = listOf(nums(23, 0), nums(18, 22), nums(13, 48), nums(9, 78), nums(6.5, 104), nums(4.6, 124), nums(2.6, 140), nums(1.4, 152), nums(1, 180))
        shape(pathOf(mirror(side)) + pathOf(mirror(pts(14, 0, 12, 16, 8, 34))), "tw", evenOdd = true) +
            line("M-13 -48L9 -78M13 -48L-9 -78M-9 -78L6.5 -104M9 -78L-6.5 -104M-6.5 -104L4.6 -124M6.5 -104L-4.6 -124M-9 -78H9M-6.5 -104H6.5", "#FFF0D8", 1, alpha = .6, round = false) +
            rect(-15, -68, 30, 9, "tw", rx = 1.5) + rect(-7.5, -129, 15, 7, "tw", rx = 1.2) + line("M-13 -63.5H13M-6 -125.5H6", "#FFF0D8", 3, round = false)
    },
    "statue_of_liberty" to Landmark(w = 30, h = 122, color = "#6FA997") {
        shape("M-44 2Q0 -12 44 2Z", "l5") +
            at(0, -36, 1.2, shape(pts(-16, 30, -12, 12, 12, 12, 16, 30), "l4") + shape(pts(-9, 12, -7, -3, 7, -3, 9, 12), "l3") +
                shape(pts(-9, -3, -7, -22, -8, -38, -5, -52, 0, -56, 5, -52, 8, -38, 7, -22, 9, -3), "tw") +
                line("M-5 -6C-4 -20 -2 -34 3 -46M2 -5C3 -16 4 -24 4 -32", "l4", 1.2, alpha = .5) + circle(0, -60, 5, "tw") +
                nums(-75, -50, -25, 0, 25, 50, 75).flatMap { a -> turned(0, -61.5, a, shape("M-1.3 -4L0 -10.5L1.3 -4Z", "tw")) } +
                line("M-5 -62Q0 -64.5 5 -62", "tw", 1.5) + line("M6 -48L12 -62L13 -72", "tw", 3.6) + shape("M10 -73h6l1 -3h-8z", "tw") +
                shape("M13 -86q5 6 0 10q-5 -4 0 -10z", "#FFC861") + line("M-6 -46L-11 -38", "tw", 3.6) +
                turned(-12, -40, -12, rect(-4, -6, 8, 12, "tw", rx = 1)))
    },
    "empire_state" to Landmark(w = 16, h = 156) {
        shape(mirror(pts(15, 0, 15, 22, 11, 26, 11, 40, 8, 44, 8, 84, 6, 88, 5, 104, 2, 110, 2, 126, .8, 130, .8, 156)), "tw") +
            nums(-5, 0, 5).flatMap { x -> line("M$x -8V-80", "hi", 1.4, alpha = .7, dash = "4 5") }
    },
    "beehive" to Landmark(w = 60, h = 104) {
        rect(-62, -15, 124, 15, "tw") + line("M-56 -7H56", "hi", 3, alpha = .7, dash = "4 4") +
            shape(mirror(pts(34, 14, 41, 20, 41, 40, 38, 54, 32, 66, 23, 74, 15, 77, 15, 84, 5, 86, 5, 90, .8, 90, .8, 106)), "tw") +
            listOf(nums(23, 38), nums(32, 38), nums(41, 37), nums(50, 35), nums(59, 31), nums(67, 25)).flatMap { (y, w) -> line("M${-w} ${-y}Q0 ${-y + 5} $w ${-y}", "hi", 4, alpha = .75, dash = "2.6 2.2", round = false) }
    },
    "funicular" to Landmark(w = 50, h = 62) {
        shape("M-58 2C-30 -6 10 -40 32 -56Q48 -60 60 2Z", "l3") + line("M-46 -4L30 -52", "hs", 2.4) +
            turned(-6, -30, -32, rect(-14, -13, 28, 12, "#C9564E", rx = 2.5) + line("M-10 -8H10", "#FFE9B2", 4.5, dash = "5 2.5", round = false))
    },
    "suspension_bridge" to Landmark(h = 104, wide = true) {
        suspensionBridge()
    },
    "grand_dome" to Landmark(w = 50, h = 118) {
        rect(-50, -5, 100, 5, "tw") + rect(-46, -34, 92, 32, "tw") + shape(pts(-24, -33, 0, -47, 24, -33), "tw") + rect(-21, -64, 42, 30, "tw") +
            shape("M-24 -63C-24 -84 -13 -97 0 -99C13 -97 24 -84 24 -63Z", "tw") + rect(-4, -108, 8, 11, "tw") + shape("M-5 -107Q0 -116 5 -107Z", "tw") +
            line("M0 -110V-119", "tw") + line("M-46 -34H46M-24 -63H24M-50 -5H50", "hs", 1.6) +
            line("M-12 -66C-12 -82 -7 -93 -3 -97M12 -66C12 -82 7 -93 3 -97M0 -66V-97", "hs", 1) +
            nums(-40, -31, 31, 40).flatMap { x -> rect(x - 1.8, -27, 3.6, 13, "hi", rx = 1, alpha = .8) } +
            nums(-15, -5, 5, 15).flatMap { x -> rect(x - 1.8, -57, 3.6, 13, "hi", rx = 1.8) } +
            line("M-20 -7V-31M-12 -7V-31M-4 -7V-31M4 -7V-31M12 -7V-31M20 -7V-31", "hs", 2.4)
    },
    "church_spire" to Landmark(w = 26, h = 132) {
        shape(pts(2, 0, 2, -30, 10, -42, 26, -42, 32, -28, 32, 0), "tw") + shape(pts(4, -30, 11, -44, 27, -44, 34, -28), "l4") + rect(-12, -68, 22, 68, "tw") +
            shape(pts(-14, -67, -8, -78, -6, -88, -1, -131, 4, -88, 6, -78, 12, -67), "l4") + circle(-1, -57, 4.5, "hi") +
            line("M-1 -57V-60M-1 -57H1.2", "l5", 1) + line("M-12 -46H10M-12 -24H10", "hs") +
            nums(-7, 1).flatMap { x -> shape("M$x -29V-38q2.5 -5 5 0V-29Z", "hi") } +
            nums(16, 24).flatMap { x -> shape("M${x - 2} -8V-20q2 -4 4 0V-8Z", "hi") } + shape("M-5 0V-11Q-1 -17 3 -11V0Z", "l5")
    },
    "ferris_wheel" to Landmark(w = 50, h = 108) {
        val spots = List(16) { i -> nums(cos(PI * i / 8), sin(PI * i / 8)) }
        val R = 44
        val y = -58
        ring(0, y, R, "tw", 3) + ring(0, y, R - 6, "tw", 1) + line(spots.joinToString("") { (a, b) -> "M0 ${y}L${a * R} ${y + b * R}" }, "tw", .8) +
            line("M0 ${y}L-22 0M0 ${y}L22 0", "tw", 4) + rect(-30, -4, 60, 5, "tw") +
            circle(0, y, 5, "tw") + spots.flatMapIndexed { i, (a, b) -> circle(a * (R + 2), y + b * (R + 2), 3.4, if (i % 2 != 0) "hi" else "hs", stroke = "tw") }
    },
    "gothic_cathedral" to Landmark(w = 38, h = 136) {
        fun tower(x: Double) = at(x, 0, 1, rect(-10, -76, 20, 76, "tw") + shape(pts(-8, -75, -3, -108, 0, -134, 3, -108, 8, -75), "tw") +
            line("M-10 -76H10M-10 -50H10M-10 -28H10", "hs", 1.3) + nums(-9, 9).flatMap { a -> shape(pts(a - 2.4, -74, a, -90, a + 2.4, -74), "tw") } +
            line("M-4.5 -96H4.5M-3 -108H3", "hs", 1) +
            nums(-4.5, 4.5).flatMap { a -> shape("M${a - 2} -54V-67l2 -5l2 5V-54Z", "hi") + shape("M${a - 1.6} -32V-42l1.6 -4l1.6 4V-32Z", "hi", alpha = .6) } +
            shape("M-4.5 0V-13L0 -20L4.5 -13V0Z", "l5"))
        shape(pts(-16, 0, -16, -56, 0, -78, 16, -56, 16, 0), "tw") + line("M-14 -58L0 -78L14 -58", "hs", 1.4) + circle(0, -46, 8, "hi") +
            line("M0 -54V-38M-8 -46H8M-5.7 -51.7L5.7 -40.3M5.7 -51.7L-5.7 -40.3", "tw", 1) + shape("M-7 0V-17L0 -28L7 -17V0Z", "l5") + tower(-24.0) +
            tower(24.0)
    },
    "hill_castle" to Landmark(w = 66, h = 118) {
        fun wall(x: Double, w: Double, y: Double, h: Double) = rect(x, y, w, h, "tw") +
            (0 until ceil(w / 6).toInt()).flatMap { i -> rect(x + i * 6, y - 3.5, 3.4, 4, "tw") }
        fun slit(x: Double, y: Double) = rect(x - 1.2, y, 2.4, 6, "hi", rx = 1)
        shape("M-78 2C-66 -14 -58 -22 -48 -40L-40 -46H40L50 -34C58 -20 68 -12 78 2Z", "r3") +
            shape("M8 -46H40L50 -34C58 -20 68 -12 78 2H30C36 -14 20 -26 8 -46Z", "l3", alpha = .5) + wall(-40.0, 78.0, -60.0, 16.0) +
            wall(-14.0, 22.0, -90.0, 34.0) + rect(-32, -74, 14, 18, "tw") + shape(pts(-34, -73, -25, -90, -16, -73), "l4") + rect(20, -80, 14, 24, "tw") +
            shape(pts(18, -79, 27, -100, 36, -79), "l4") + line("M-3 -93V-115", "tw", 1.4) + shape(pts(-2.4, -115, 11, -111, -2.4, -107), "#D9604C") +
            slit(-8.0, -82.0) + slit(2.0, -82.0) + slit(-3.0, -70.0) + slit(-25.0, -68.0) + slit(27.0, -74.0) + line("M-40 -46H38", "hs", 1.4) +
            shape("M-8 -44V-52Q-3 -58 2 -52V-44Z", "l5")
    },
    "tv_tower" to Landmark(w = 12, h = 164) {
        shape(pts(-9, 0, -4, -26, -2.6, -98, 2.6, -98, 4, -26, 9, 0), "tw") + circle(0, -106, 11, "tw") +
            line("M-10.4 -104H10.4M-9.5 -110H9.5", "hi", 2, dash = "2 2") + shape(pts(-4, -115, -2.4, -126, 2.4, -126, 4, -115), "tw") +
            line("M0 -126V-164", "tw", 2) + line("M0 -132V-138M0 -146V-152", "hs", 2.2) + rect(-15, -7, 30, 7, "tw")
    },
    "twin_tower_church" to Landmark(w = 32, h = 124) {
        shape(pts(-14, 0, -14, -46, 0, -66, 14, -46, 14, 0), "tw") + rect(-30, -84, 19, 84, "tw") + rect(11, -66, 19, 66, "tw") +
            shape(pts(-31, -83, -25, -92, -20.5, -122, -16, -92, -10, -83), "l4") +
            nums(-29, -12).flatMap { x -> shape(pts(x - 2, -83, x, -98, x + 2, -83), "l4") } + shape("M9 -65Q11 -80 20.5 -84Q30 -80 32 -65Z", "l4") +
            line("M20.5 -83V-94", "l4", 1.6) + line("M-30 -62H-11M-30 -38H-11M11 -44H30M11 -24H30", "hs", 1.3) +
            listOf(nums(-25, -68), nums(-16, -68), nums(-25, -44), nums(-16, -44), nums(16, -50), nums(25, -50), nums(16, -29), nums(25, -29)).flatMap { (x, y) -> shape("M${x - 2} ${y}v-8q2 -4 4 0v8Z", "hi") } +
            circle(0, -42, 5, "hi") + shape("M-6 0V-16Q0 -24 6 -16V0Z", "l5")
    },
    "minaret" to Landmark(w = 16, h = 128) {
        rect(-15, -8, 30, 8, "tw") + rect(-12, -80, 24, 80, "tw") + nums(-12, -5.5, 1, 7.5).flatMap { x -> rect(x, -85, 4.5, 6, "tw") } +
            rect(-7, -102, 14, 20, "tw") + shape("M-8 -101Q-8 -113 0 -116Q8 -113 8 -101Z", "tw") + line("M0 -115V-128", "tw", 1.4) + circle(0, -119, 2, "hi") +
            circle(0, -124, 1.4, "hi") + line("M-12 -72H12M-12 -48H12M-12 -24H12", "hs", 1.4) + line("M-9 -76l3 3l3 -3l3 3l3 -3l3 3l3 -3", "hs", 1) +
            listOf(nums(-4.5, -54), nums(4.5, -54), nums(0, -30)).flatMap { (x, y) -> shape("M${x - 2.4} ${y}v-9q2.4 -5 4.8 0v9Z", "hi") } +
            shape("M-2.5 -86V-95q2.5 -4 5 0V-86Z", "l5") + shape("M-4 0V-12Q0 -18 4 -12V0Z", "l5")
    },
    "triumphal_arch" to Landmark(w = 42, h = 88) {
        shape("M-40 0V-66H40V0ZM-13 0V-34A13 14 0 0 1 13 -34V0ZM-33 0V-22A6.5 7 0 0 1 -20 -22V0ZM20 0V-22A6.5 7 0 0 1 33 -22V0Z", "tw", evenOdd = true) +
            rect(-44, -70, 88, 5, "tw") + rect(-28, -82, 56, 13, "tw") + rect(-20, -88, 40, 7, "tw") + line("M-44 -65H44M-28 -82H28", "hs", 1.6) +
            line("M-13 -34A13 14 0 0 1 13 -34", "hs", 1.8) + line("M-36.5 -4V-60M-16.5 -4V-60M16.5 -4V-60M36.5 -4V-60", "hs", 1.4) +
            nums(-26.5, 26.5).flatMap { x -> ring(x, -45, 4.5, "hs", 1.4) } + rect(-16, -78, 32, 5, "hi", alpha = .6)
    },
    "arch_bridge" to Landmark(h = 104, wide = true) {
        fun lo(x: Double) = 88 * (1 - sq((x - 180) / 122)) - 6
        fun up(x: Double) = 72 * (1 - sq((x - 180) / 122)) + 32
        val xs = List(21) { i -> 60.0 + i * 12 }
        fun run(f: (Double) -> Double) = xs.joinToString("L", "M") { x -> "$x ${-f(x)}" }
        line(run(::lo), "tw", 3.4) + line(run(::up), "tw", 2.6) +
            line(xs.mapIndexed { i, x -> "M$x ${-lo(x)}V${-up(x)}" + (if (i < 20) "L${x + 12} ${-lo(x + 12)}" else "") }.joinToString(""), "tw", 1.1) +
            line(xs.filter { lo(it) > 22 }.joinToString("") { x -> "M$x ${-lo(x)}V-20" }, "tw", 1.1) + rect(0, -21, 360, 6, "tw") +
            line("M0 -21H360", "hs", 1.2) +
            nums(52, 308).flatMap { x -> rect(x - 9, -52, 18, 62, "tw") + rect(x - 11, -55, 22, 5, "tw") + line("M${x - 9} -44H${x + 9}", "hs", 1.4) } +
            nums(10, 350).flatMap { x -> rect(x - 4, -18, 8, 28, "tw") }
    },
    "stalinist_tower" to Landmark(w = 44, h = 158) {
        shape(mirror(pts(42, 0, 42, 34, 27, 34, 27, 60, 15, 60, 15, 104, 10, 104, 10, 114, 6, 114, 5, 122, 1.2, 128, .6, 154)), "tw") +
            line("M-42 -34H-27M27 -34H42M-27 -60H-15M15 -60H27M-15 -104H15", "hs", 1.5) +
            listOf(nums(39, 34), nums(30, 34), nums(24, 60), nums(18, 60), nums(12.5, 104)).flatMap { (x, y) -> nums(-x, x).flatMap { a -> shape(pts(a - 2.4, -y + 1, a, -y - 11, a + 2.4, -y + 1), "tw") } } +
            nums(-36, -21, 21, 36).flatMap { x -> line("M$x -5V${if (abs(x) > 27) -30 else -55}", "hi", 3, alpha = .7, dash = "4 5") } +
            nums(-9, -3, 3, 9).flatMap { x -> line("M$x -20V-88", "hi", 2.6, alpha = .8, dash = "4 5") } + circle(0, -96, 4.5, "hi") +
            circle(0, -155, 2.2, "hi") + shape("M-7 0V-12H7V0Z", "l5")
    },
    "pagoda" to Landmark(w = 36, h = 132) {
        listOf(nums(0, 34, 21), nums(23, 30, 18), nums(45, 26, 15), nums(66, 22, 12), nums(86, 18, 9)).flatMap { (y, w, b) -> rect(-b, -y - 17, b * 2, 18, "hs") +
            line(nums(-b + 2, -b / 3, b / 3, b - 2).joinToString("") { x -> "M$x ${-y}V${-y - 14}" }, "tw", 1.6) +
            rect(-b / 3 + 1, -y - 11, b * 2 / 3 - 2, 8, "hi") +
            shape("M${-w - 3} ${-y - 17}Q${-w + 4} ${-y - 15} ${-b} ${-y - 24}L${-b + 3} ${-y - 27}H${b - 3}L$b ${-y - 24}Q${w - 4} ${-y - 15} ${w + 3} ${-y - 17}L${w - 2} ${-y - 12.5}H${-w + 2}Z", "tw") } +
            line("M0 -112V-133", "tw", 2) + line("M-3.5 -117H3.5M-3 -121H3M-2.5 -125H2.5", "tw", 1.4)
    },
    "palace_gate" to Landmark(w = 58, h = 88) {
        fun roof(y: Double, w: Double, top: Double, h: Double) = shape("M${-w - 5} ${-y - 5}Q${-w + 6} ${-y - 3} ${-top} ${-y - h}H${top}Q${w - 6} ${-y - 3} ${w + 5} ${-y - 5}L${w - 1} ${-y + 1}H${-w + 1}Z", "l4") +
            line("M${-w + 1} ${-y + 1}H${w - 1}", "hs", 1.6)
        shape(pts(-56, 0, -53, -34, 53, -34, 56, 0), "tw") + line("M-53 -34H53M-54 -28H54", "hs", 1.4) +
            listOf(nums(-30, 6, 15), nums(0, 8, 19), nums(30, 6, 15)).flatMap { (x, w, h) -> shape("M${x - w} 0V${-h}Q$x ${-h - w - 2} ${x + w} ${-h}V0Z", "l5") } +
            rect(-42, -48, 84, 14, "hi") + line(nums(-40, -28, -16, -5, 5, 16, 28, 40).joinToString("") { x -> "M$x -35V-48" }, "tw", 2.6) +
            roof(48.0, 50.0, 36.0, 14.0) + rect(-32, -70, 64, 9, "hi") +
            line(nums(-30, -18, -6, 6, 18, 30).joinToString("") { x -> "M$x -62V-70" }, "tw", 2.4) + roof(70.0, 40.0, 24.0, 16.0) + line("M-25 -86H25", "l4", 3)
    },
    "cable_car" to Landmark(w = 12, h = 112, far = true) {
        fun car(x: Double, y: Double) = line("M$x ${y}v9", "l5", 1.4) + rect(x - 10, y + 8, 20, 14, "#C9564E", rx = 3.5) +
            line("M${x - 7} ${y + 13}h14", "#FFE9B2", 4.5, dash = "4 1", round = false)
        shape(pts(-8, 0, -2, -98, 2, -98, 8, 0), "l4") + line("M-6 -20L4 -40M6 -20L-4 -40M-4 -48L3 -66M4 -48L-3 -66", "hs", 1) + rect(-9, -101, 18, 4, "l4") +
            line("M-260 -22Q-120 -44 0 -100Q70 -122 150 -164", "l5", 1.4) + car(-104.0, -58.0) + car(66.0, -122.0)
    },
    "big_ben" to Landmark(w = 15, h = 158) {
        rect(-14, -6, 28, 6, "tw") + rect(-10, -104, 20, 104, "tw") + rect(-12.5, -124, 25, 21, "tw") + rect(-9, -132, 18, 9, "tw") +
            shape(pts(-11, -131, -4, -145, -2.5, -150, 0, -160, 2.5, -150, 4, -145, 11, -131), "l4") + line("M-5 -8V-100M0 -8V-100M5 -8V-100", "hs", 1) +
            line("M-12 -103H12M-12 -124H12M-10 -70H10M-10 -38H10", "hs", 1.5) + circle(0, -113.5, 8, "hi") +
            line("M0 -113.5V-119M0 -113.5L3.6 -111", "l5", 1.3) + nums(-5, 0, 5).flatMap { x -> arch(x, -125, 1.4, 5, "hi") }
    },
    "colosseum" to Landmark(w = 62, h = 72) {
        shape("M-62 0V-40Q-40 -46 -16 -46L-10 -54L-4 -52L2 -66Q34 -72 62 -60V0Z", "tw") + line("M-62 -21H62M-62 -41Q-38 -46 -14 -45L0 -44H62", "hs", 1.5) +
            nums(-52, -39, -26, -13, 0, 13, 26, 39, 52).flatMapIndexed { i, x -> arch(x, -2, 4, 15) + arch(x, -24, 3.8, 13, if (i % 3 != 0) "l5" else "hi") } +
            nums(13, 26, 39, 52).flatMap { x -> arch(x, -47, 3, 10) }
    },
    "campanile" to Landmark(w = 13, h = 146) {
        rect(-12, -5, 24, 5, "tw") + rect(-9, -92, 18, 92, "tw") + line("M-4.5 -8V-88M0 -8V-88M4.5 -8V-88", "hs", 1.2) + rect(-11, -110, 22, 18, "tw") +
            nums(-6, 0, 6).flatMap { x -> arch(x, -94, 2, 12, "hi") } + rect(-8.5, -121, 17, 12, "tw") + line("M-11 -92H11M-11 -110H11", "hs", 1.5) +
            shape(pts(-9.5, -120, 0, -146, 9.5, -120), "l4") + circle(0, -146, 1.8, gold)
    },
    "brunelleschi_dome" to Landmark(w = 54, h = 116) {
        rect(-26, -40, 78, 40, "tw") + shape(pts(-26, -39, -14, -52, 40, -52, 54, -39), "l4") + rect(-54, -84, 15, 84, "tw") +
            line("M-54 -64H-39M-54 -42H-39M-54 -20H-39", "hs", 1.4) + nums(-46.5).flatMap { x -> arch(x, -68, 2.6, 11, "hi") + arch(x, -46, 2.2, 10, "hi") } +
            rect(-55.5, -87, 18, 4, "tw") + rect(-16, -66, 52, 27, "tw") + shape("M-18 -65C-17 -88 -4 -102 10 -105C24 -102 37 -88 38 -65Z", "#C5674C") +
            line("M-6 -66C-5 -86 2 -98 8 -104M26 -66C25 -86 18 -98 12 -104M10 -66V-104M-18 -65H38", "hi", 1.4) + rect(6, -114, 8, 11, "tw") +
            line("M10 -111V-107", "hi", 2) + shape(pts(4, -113, 10, -122, 16, -113), "l4") + nums(-6, 10, 26).flatMap { x -> circle(x, -55, 4, "hi") } +
            nums(-16, 2, 20, 40).flatMap { x -> arch(x, -4, 4, 20) }
    },
    "sagrada_familia" to Landmark(w = 38, h = 158) {
        fun spire(x: Double, h: Double, w: Double = 7.0) = shape("M${x - w} -36C${x - w + 1} ${-h * .7} ${x - 2} ${-h + 6} $x ${-h}C${x + 2} ${-h + 6} ${x + w - 1} ${-h * .7} ${x + w} -36Z", "tw") +
            line("M${x - 2} -56V${-h * .8}M${x + 2} -56V${-h * .8}", "hi", 1.4, alpha = .8, dash = "1 4") + circle(x, -h, 2.4, "hi")
        spire(0.0, 158.0, 9.0) + spire(-27.0, 112.0) + spire(27.0, 112.0) + spire(-12.0, 134.0) + spire(12.0, 134.0) +
            shape(pts(-37, 0, -37, -34, -27, -52, -18, -40, 0, -66, 18, -40, 27, -52, 37, -34, 37, 0), "tw") +
            line("M-37 -34L-27 -52L-18 -40L0 -66L18 -40L27 -52L37 -34", "hs", 1.4) + circle(0, -42, 5, "hi") +
            listOf(nums(-26, 5, 22), nums(0, 7, 30), nums(26, 5, 22)).flatMap { (x, w, h) -> shape("M${x - w} 0V${-h * .5}Q${x - w * .6} ${-h * .8} $x ${-h}Q${x + w * .6} ${-h * .8} ${x + w} ${-h * .5}V0Z", "l5") }
    },
    "belem_tower" to Landmark(w = 44, h = 100) {
        shape(pts(-44, 0, -40, -24, 24, -24, 24, 0), "tw") + teeth(-40, -24, 62) + rect(-4, -78, 32, 78, "tw") + rect(-7, -82, 38, 6, "tw") +
            teeth(-7, -82, 38) + rect(3, -94, 18, 13, "tw") + teeth(3, -94, 18) +
            listOf(nums(-41, -24), nums(-7, -78), nums(31, -78), nums(31, -40), nums(-7, -40)).flatMap { (x, y) -> rect(x - 3.5, y - 7, 7, 12, "tw") +
                dome(x, y - 6, 4, 6) } +
            line("M-40 -10H24M-4 -52H28", "hs", 1.4) + nums(2, 12, 22).flatMap { x -> arch(x, -54, 3, 12, "hi") } + rect(-2, -54, 28, 3, "hs") +
            nums(6, 18).flatMap { x -> arch(x, -30, 2.4, 10, "hi") } + nums(-32, -20, -9).flatMap { x -> rect(x - 1.5, -18, 3, 5, "hi") } + arch(12, 0, 4, 14) +
            line("M12 -94V-106", "tw")
    },
    "brandenburg_gate" to Landmark(w = 52, h = 88) {
        rect(-52, -4, 104, 5, "tw") +
            nums(-46, -29, -11.5, 11.5, 29, 46).flatMap { x -> rect(x - 4, -48, 8, 46, "tw") + rect(x - 5.5, -50, 11, 4, "tw") + line("M$x -6V-44", "hs", 1) } +
            rect(-52, -60, 104, 11, "tw") + rect(-38, -68, 76, 9, "tw") + line("M-52 -49H52M-52 -60H52", "hs", 1.4) +
            line("M-34 -64H34", "hi", 2.4, alpha = .6, dash = "4 5") + rect(-13, -71, 26, 4, "tw") +
            nums(-11, -4.5, 4.5, 11).flatMap { x -> at(x, -70, 1, shape("M-3 0V-6Q-3 -9 1 -9L2 -13L5 -10L3 -7V0H1.5V-4H-1V0Z", "tw")) } +
            line("M0 -71V-86M-3 -84H3", "tw", 1.6) + circle(0, -88, 1.8, "hi")
    },
    "windmill" to Landmark(w = 26, h = 112) {
        shape(pts(-20, 0, -11, -58, 11, -58, 20, 0), "tw") + shape("M-13 -57Q-11 -72 2 -72Q13 -70 13 -57Z", "l4") + rect(-24, -24, 48, 3, "l4") +
            line("M-22 -24V-30H22V-24", "l4", 1.2) + arch(0, 0, 4.5, 15) +
            listOf(nums(-5, -38), nums(6, -38), nums(0, -50)).flatMap { (x, y) -> rect(x - 2, y, 4, 6, "hi") } +
            nums(22, 112, 202, 292).flatMap { a -> turned(0, -62, a, rect(1, -46, 9, 34, "hs", alpha = .8) + line("M0 0V-48", "l5", 2) +
                line("M1 -46H10V-12H1M1 -37H10M1 -29H10M1 -20H10M5.5 -46V-12", "l5", .9)) } +
            circle(0, -62, 3, "l5")
    },
    "atomium" to Landmark(w = 48, h = 120) {
        val c = nums(0, -62)
        val top = nums(0, -109)
        val low = nums(0, -15)
        val up = listOf(nums(-38, -84), nums(10, -78), nums(38, -88))
        val down = listOf(nums(-38, -36), nums(-10, -46), nums(38, -40))
        fun tube(a: List<Double>, b: List<Double>, w: Double = 3.0) = line("M${a[0]} ${a[1]}L${b[0]} ${b[1]}", "tw", w)
        fun ball(at: List<Double>, k: Double) = at.let { (x, y) -> circle(x, y, k, "tw") +
            line("M${x - k * .6} ${y - k * .5}Q$x ${y - k * 1.1} ${x + k * .6} ${y - k * .5}", "hs", 1.6, round = false) +
            line("M${x - k * .6} ${y + 2}H${x + k * .6}", "hi", 2, dash = "1.5 3") }
        line("M-38 -36L-30 0M38 -40L30 0", "tw", 2.4) +
            rect(-14, -6, 28, 6, "tw") + up.flatMap { a -> tube(a, top) + tube(a, c) } + down.flatMap { a -> tube(a, low) + tube(a, c) } +
            tube(up[0], down[0]) + tube(up[2], down[2]) + tube(up[1], down[2]) + tube(up[0], down[1]) + tube(top, low, 4.0) +
            (up + down + listOf(top, low)).flatMap { a -> ball(a, 10.0) } + ball(c, 11.5)
    },
    "little_mermaid" to Landmark(w = 46, h = 70, color = "#4F8A7C") {
        // on her rock: the arm she leans on, the tail with its fin up, the body, the hair, the head, the arm in her lap
        val skin = "#74AE9C"
        val hair = "#35655B"
        shape("M-46 2L-41 -12L-30 -22L-14 -27L14 -26L31 -19L41 -8L48 2Z", "l4") + shape("M14 -26L31 -19L41 -8L48 2H12L20 -11Z", "l5", alpha = .6) +
            shape("M-46 2L-41 -12L-30 -22L-26 -11L-32 2Z", "l5", alpha = .3) +
            at(-5, -3, .78, line("M-8 -61Q-16 -49 -19 -30", skin, 2.6) +
                shape("M-13.5 -38C-11 -44 -2 -45 4 -44C13 -43 19 -38 25 -34C31 -31 36 -34 38.5 -41L42 -39.5C41 -30 35 -24.5 27 -25.5C17 -27 9 -30 -3 -30C-12 -30 -15 -33 -13.5 -38Z", "tw") +
                shape("M38.5 -39.5C34 -43 29 -48 28 -55C35 -55 40 -51 41.5 -46C45 -51 50 -55 58 -54C56 -47 50 -41 42 -38Z", "tw") +
                line("M40 -41L33 -50M41 -42L43 -47M42 -41L52 -50", "l5", .9, alpha = .4) + line("M-3 -37q2.5 3 5 0q2.5 3 5 0q2.5 3 5 0M12 -33q2.5 3 5 0q2.5 3 5 0", skin, 1, alpha = .8) +
                shape("M-5 -67C-10 -64 -11.5 -59 -10.5 -54C-9.5 -49 -12 -45 -13 -39C-8 -38 -1 -39 4 -43C0 -45 -2.5 -49 -1.5 -53C-.5 -56 0 -59 -1.5 -62V-67Z", skin) +
                shape("M-5.5 -68C-7.5 -75 -3 -80 1.5 -79C5 -78 6 -75.5 5.6 -73.5L7.2 -71.2L5.6 -70.5L5.2 -67.6C3.5 -65.8 .5 -65.8 -1.5 -65.5Z", skin) +
                shape("M5 -78C1 -84 -8 -83 -10 -75C-11 -68 -16 -64 -15 -55C-15 -50 -13 -47 -10 -46C-12 -53 -7.5 -56 -6.5 -62C-6 -67 -4 -70 -1 -72C3 -74 5 -75 5 -78Z", hair) +
                line("M-4.5 -60Q-2 -51 3 -48.5L11 -43", skin, 2.6, roundJoin = true) + line("M-5.5 -58Q-3.5 -50.5 1.5 -47.5", hair, .7, alpha = .6))
    },
    "city_hall_tower" to Landmark(w = 50, h = 142, color = "#A65A4E") {
        rect(-50, -38, 66, 38, "tw") + shape(pts(-52, -37, -46, -48, 16, -48, 16, -37), "l4") +
            nums(-42, -30, -18, -6, 6).flatMap { x -> arch(x, 0, 4, 15) + rect(x - 1.8, -30, 3.6, 8, "hi") } +
            shape(pts(14, 0, 16, -104, 38, -104, 40, 0), "tw") + line("M15 -84H39M15 -30H40", "hs", 1.3) +
            nums(21, 27, 33).flatMap { x -> arch(x, -88, 2, 10, "hi") } +
            listOf(nums(23, -66), nums(31, -66), nums(27, -48)).flatMap { (x, y) -> rect(x - 1.4, y, 2.8, 7, "hi") } +
            line("M20 -104V-116M27 -104V-116M34 -104V-116", "tw", 2.6) + shape("M16 -115Q20 -124 25 -126V-132H29V-126Q34 -124 38 -115Z", "l4") +
            line("M27 -132V-142", "l4") + nums(-5, 0, 5).flatMap { a -> circle(27 + a, if (a != 0.0) -139 else -143, 2, gold) }
    },
    "oslo_opera" to Landmark(w = 72, h = 56, color = "#F3F0E6") {
        rect(6, -56, 38, 30, "tw") + line("M12 -52V-32M18 -52V-32M24 -52V-32M30 -52V-32M36 -52V-32", "l1", 1.2) +
            shape(pts(-78, 2, 4, -38, 58, -38, 58, -30, 78, 2), "tw") + shape(pts(-34, 0, -2, -27, 46, -27, 46, 0), "l3") +
            line("M-20 -8V-2M-10 -18V-2M0 -25V-2M10 -25V-2M20 -25V-2M30 -25V-2M40 -25V-2", "hi", 3, alpha = .85) +
            shape(pts(-78, 2, 4, -38, 10, -38, -54, 2), "l1", alpha = .55)
    },
    "hallgrimskirkja" to Landmark(w = 46, h = 136) {
        List(10) { i -> 9 - i }.flatMap { i -> val h = 14 + 80 * exp(-i * .3)
        val x = 8 + i * 4
        nums(-1, 1).flatMap { k -> shape(pts(k * (x - 4), 0, k * (x - 4), -h - 4, k * (x - 2), -h - 7, k * x, -h, k * x, 0), "tw") +
            line("M${k * x} 0V${-h}", "hs", .8) } } +
            shape(pts(-8, 0, -8, -104, -5, -112, 0, -128, 5, -112, 8, -104, 8, 0), "tw") + line("M-8 -104L0 -128L8 -104M-3 -30V-108M3 -30V-108", "hs", 1) +
            line("M0 -128V-137M-2.5 -133.5H2.5", "tw", 1.4) + nums(-98, -84, -70, -54).flatMap { y -> arch(0, y + 8, 1.8, 9, "hi") } + arch(0, 0, 5, 22) +
            arch(0, -26, 3, 10, "hi")
    },
    "harp_bridge" to Landmark(h = 108, wide = true) {
        val curve = List(17) { i ->
            val t = i / 16.0
            val u = 1 - t
            listOf(u * u * u * 236 + 3 * u * u * t * 238 + 3 * u * t * t * 250 + t * t * t * 284, -(3 * u * u * t * 46 + 3 * u * t * t * 84 + t * t * t * 106))
        }
        curve.drop(3).flatMapIndexed { i, (x, y) -> line("M$x ${y}L${212 - i * 13} -16", "tw", .9, alpha = .8) } +
            nums(318, 326, 334).flatMap { x -> line("M284 -106L$x -16", "tw", 1.4) } +
            shape(curve.mapIndexed { i, (x, y) -> listOf(x - 5 + i * .28, y) } + curve.mapIndexed { i, (x, y) -> listOf(x + 5 - i * .28, y) }.reversed(), "tw") +
            rect(0, -18, 360, 6, "tw") + line("M0 -18H360", "hs", 1.2) + rect(226, -14, 22, 26, "tw") +
            nums(20, 340).flatMap { x -> rect(x - 5, -14, 10, 26, "tw") }
    },
    "round_tower" to Landmark(w = 40, h = 96) {
        rect(-18, -34, 36, 34, "tw") + teeth(-18, -34, 36) + arch(0, 0, 8, 22) +
            nums(-27, 27).flatMap { x -> at(x, 0, 1, rect(-12, -58, 24, 58, "tw") + rect(-14, -64, 28, 9, "tw") +
                shape(pts(-16, -63, 0, -96, 16, -63), "#C4614A") + line("M-14 -55H14M-12 -28H12", "hs", 1.3) +
                nums(-6, 6).flatMap { a -> rect(a - 1.4, -48, 2.8, 8, "hi") } + rect(-1.4, -22, 2.8, 8, "hi") + line("M0 -96V-104", "tw", 1.2) +
                shape(pts(0, -104, 7, -101.5, 0, -99), "tw")) }
    },
    "golden_domes" to Landmark(w = 48, h = 116) {
        fun top(x: Double, y: Double, k: Double, h: Double) = rect(x - k * .75, y - h, k * 1.5, h + 2, "tw") +
            line(nums(-.35, .35).joinToString("") { a -> "M${x + a * k} ${y - 3}V${y - h + 4}" }, "hi", 1.8) + onion(x, y - h, k, gold) +
            line("M$x ${y - h - k * 2.8}v-8M${x - 2.5} ${y - h - k * 2.8 - 5}h5", "#E8B548", 1.3)
        top(-38.0, -36.0, 6.0, 10.0) + top(38.0, -36.0, 6.0, 10.0) + top(-21.0, -44.0, 8.0, 14.0) + top(21.0, -44.0, 8.0, 14.0) + top(0.0, -50.0, 12.0, 20.0) +
            rect(-46, -38, 92, 38, "tw") + nums(-34.5, -11.5, 11.5, 34.5).flatMap { x -> arch(x, -36, 11.5, 13, "tw") } +
            line("M-46 -34A11.5 11.5 0 0 1 -23 -34A11.5 11.5 0 0 1 0 -34A11.5 11.5 0 0 1 23 -34A11.5 11.5 0 0 1 46 -34", "hs", 1.4) +
            nums(-34.5, -11.5, 11.5, 34.5).flatMap { x -> arch(x, -14, 2.6, 14, "hi") } + arch(0, 0, 5, 12) + nums(-30, 30).flatMap { x -> arch(x, 0, 3.6, 10) }
    },
    "st_basils" to Landmark(w = 46, h = 140, color = "#B4574B") {
        fun tower(x: Double, y: Double, k: Double, c: String, w: Double = k * .8) = rect(x - w, y, w * 2, -y, "tw") +
            line("M${x - w} ${y + 2}h${w * 2}M${x - w} ${y + 12}h${w * 2}", "hi", 1.4) + arch(x, y + 24, w * .35, 9, "hi") + onion(x, y, k, c) +
            line("M${x - k * .8} ${y - k * .6}Q${x - k * .3} ${y - k * 1.6} $x ${y - k * 2.7}M${x + k * .8} ${y - k * .6}Q${x + k * .3} ${y - k * 1.6} $x ${y - k * 2.7}M$x ${y}V${y - k * 2.7}", "hi", 1, alpha = .7) +
            line("M$x ${y - k * 2.8}v-6", "hi", 1.2)
        rect(-10, -66, 20, 66, "tw") + shape(pts(-12, -64, 0, -118, 12, -64), "tw") + line("M-12 -64H12M-9 -78H9M-6 -92H6M-3.5 -104H3.5", "hi", 1.3) +
            onion(0, -116, 5, gold) + line("M0 -130V-138", "hi", 1.2) + tower(-17.0, -58.0, 9.0, "#4F93A0") + tower(18.0, -62.0, 9.0, "#5C9A6B") +
            tower(-34.0, -40.0, 9.0, "#D9A441") + tower(35.0, -42.0, 9.0, "#4C78A8") + tower(0.0, -40.0, 8.0, "#C9843F") + rect(-46, -16, 92, 16, "tw") +
            line("M-46 -16H46", "hi", 1.4) + nums(-36, -24, -12, 0, 12, 24, 36).flatMap { x -> arch(x, 0, 3.6, 11) }
    },
    "drawbridge" to Landmark(h = 84, wide = true) {
        nums(0, 1).flatMap { k -> flipped(if (k != 0.0) 360 else 0, 0, if (k != 0.0) -1 else 1, shape(pts(104, -14, 112, -24, 160, -84, 165, -80, 126, -10), "tw") +
            line("M112 -20L158 -78M118 -14L120 -30M126 -24L129 -41M136 -36L139 -54M146 -50L149 -66", "hs", 1.2) + rect(0, -22, 116, 7, "tw") +
            line("M0 -22H116", "hs", 1.2) + shape("M0 -16H100V10H92Q88 -10 70 -10T48 10H40Q36 -10 18 -10T-4 10Z", "tw") + rect(98, -30, 26, 42, "tw") +
            rect(95, -33, 32, 4, "tw") + nums(22, 66).flatMap { x -> line("M$x -22v-14", "tw", 1.6) + circle(x, -38, 2.6, "hi") }) }
    },
    "parthenon" to Landmark(w = 74, h = 104) {
        shape("M-90 2C-82 -14 -74 -20 -68 -40L-58 -46H56L68 -36C76 -20 82 -12 92 2Z", "r3") +
            shape("M10 -46H56L68 -36C76 -20 82 -12 92 2H40C44 -14 26 -26 10 -46Z", "l3", alpha = .45) + rect(-50, -50, 100, 5, "tw") +
            rect(-47, -54, 94, 5, "tw") +
            nums(-41, -29.3, -17.6, -5.9, 5.9, 17.6, 29.3, 41).flatMap { x -> rect(x - 3, -80, 6, 27, "tw") + line("M$x -55V-78", "hs", .9) } +
            rect(-47, -87, 94, 8, "tw") + shape(pts(-50, -86, 0, -104, 50, -86), "tw") + line("M-47 -87H47M-40 -88L0 -101L40 -88", "hs", 1.3) +
            line("M-44 -83H44", "hi", 2, alpha = .7, dash = "2 5")
    },
    "caucasus_church" to Landmark(w = 34, h = 116) {
        shape(pts(-34, 0, -34, -30, -22, -40, 22, -40, 34, -30, 34, 0), "tw") + shape(pts(-16, 0, -16, -42, 0, -58, 16, -42, 16, 0), "tw") +
            line("M-34 -30L-22 -40M34 -30L22 -40M-16 -42L0 -58L16 -42", "hs", 1.6) + rect(-10, -80, 20, 32, "tw") +
            shape(pts(-13, -79, 0, -108, 13, -79), "l4") + line("M-10 -79H10", "hs", 1.4) + line("M0 -108V-117M-3 -113.5H3", "l4", 1.5) +
            nums(-5, 0, 5).flatMap { x -> arch(x, -61, 1.5, 14, "hi") } + arch(0, -28, 2.4, 12, "hi") +
            nums(-25, 25).flatMap { x -> arch(x, -12, 2, 11, "hi") } + arch(0, 0, 5, 16)
    },
    "flame_towers" to Landmark(w = 52, h = 150) {
        fun flame(x: Double, w: Double, h: Double, k: Double, v: String) = flipped(x, 0, k, shape("M${-w} 0C${-w * 1.5} ${-h * .42} ${-w * .5} ${-h * .72} ${w * .5} ${-h}C${w * .7} ${-h * .8} ${w * 1.6} ${-h * .4} $w 0Z", v) +
            (0 until floor(h / 9).toInt() - 3).flatMap { i ->
                val t = (i * 9 + 8) / h
                line("M${-w * (1.05 - t * .9)} ${-t * h}H${w * (1.05 - t * .45)}", "hi", 1.5, alpha = if (i % 2 != 0) .35 else .65)
            })
        flame(0.0, 17.0, 150.0, 1.0, "l4") + flame(-32.0, 15.0, 118.0, 1.0, "tw") + flame(33.0, 15.0, 126.0, -1.0, "tw")
    },
    "baiterek" to Landmark(w = 22, h = 132) {
        line("M-12 0C-4 -30 -4 -60 -18 -100M12 0C4 -30 4 -60 18 -100M-6 0C-2 -40 -2 -70 -8 -102M6 0C2 -40 2 -70 8 -102M0 0V-102", "tw", 2.4) +
            line("M-8 -18H8M-5.5 -34H5.5M-5 -50H5M-7 -66H7M-11 -82H11", "tw", 1.8) + rect(-22, -5, 44, 5, "tw") + circle(0, -113, 17, gold) +
            line("M-16 -118Q0 -110 16 -118M-17 -110Q0 -102 17 -110M-7 -128Q-11 -113 -7 -98M7 -128Q11 -113 7 -98", "#FFF1C4", 1.2, alpha = .8, round = false)
    },
    "khan_shatyr" to Landmark(w = 50, h = 112) {
        shape("M-52 0C-34 -14 -8 -44 8 -100C16 -48 34 -16 52 0Z", "tw") + line("M8 -100V-114", "tw", 2.4) +
            line("M8 -100C-2 -56 -18 -22 -30 0M8 -100C4 -56 -2 -24 -8 0M8 -100C12 -56 14 -24 16 0M8 -100C18 -50 26 -20 36 0", "hs", 1.3) +
            line("M-38 -10H38M-22 -26H24", "hi", 1.6, alpha = .5)
    },
    "registan" to Landmark(w = 72, h = 100) {
        fun tower(x: Double) = shape(pts(x - 5, 0, x - 3.6, -84, x + 3.6, -84, x + 5, 0), "tw") + rect(x - 6, -90, 12, 7, "tw") +
            dome(x, -89, 4.5, 6, "#4B9AA0") + line(nums(20, 38, 56, 72).joinToString("") { y -> "M${x - 4} ${-y}h8" }, "hs", 1.6)
        val blue = "#4B9AA0"
        nums(-36, 36).flatMap { x -> rect(x - 12, -54, 24, 18, "tw") + dome(x, -53, 15, 24, blue) + line("M$x -76v-7", "tw") } + rect(-62, -42, 124, 42, "tw") +
            line("M-62 -42H62M-62 -22H62", "hs", 1.3) +
            nums(-52, -38, 38, 52).flatMap { x -> shape("M${x - 4.5} -24V-33Q$x -36 $x -39Q$x -36 ${x + 4.5} -33V-24Z", "l5") +
                shape("M${x - 4.5} 0V-12Q$x -15 $x -18Q$x -15 ${x + 4.5} -12V0Z", "l5") } +
            tower(-66.0) + tower(66.0) + rect(-27, -76, 54, 76, "tw") + rect(-24, -73, 48, 73, "hs", alpha = .55) + rect(-20, -69, 40, 69, "tw") +
            shape("M-15 0V-38Q-14 -50 0 -62Q14 -50 15 -38V0Z", "l5") + shape("M-6 0V-16Q-5 -22 0 -26Q5 -22 6 -16V0Z", "hi") +
            line("M-18 -66H18", "#4B9AA0", 3, dash = "3 5")
    },
    "burj_khalifa" to Landmark(w = 20, h = 182) {
        shape(pts(-19, 0, -19, -26, -15, -30, -15, -54, -11, -58, -11, -88, -8, -92, -8, -116, -5, -120, -5, -136, -2.5, -140, -2, -154, -.6, -158, -.3, -184, .3, -184, .6, -158, 2, -148, 4, -144, 4, -128, 7, -124, 7, -104, 10, -100, 10, -72, 14, -68, 14, -42, 19, -38, 19, 0), "tw") +
            line("M-11 -4V-56M-5 -4V-118M4 -4V-126M10 -4V-70", "hs", 1) + lit(-15, -6, -26) + lit(-8, -6, -84) + lit(0, -6, -134) + lit(7, -6, -98) +
            lit(14.5, -6, -36)
    },
    "burj_al_arab" to Landmark(w = 26, h = 112) {
        shape("M-32 2C-20 -6 20 -6 34 2Z", "l4") + shape("M-14 0V-102C8 -88 24 -48 22 0Z", "tw") + line("M-14 0V-114", "tw", 2.6) +
            line("M-14 -84C-4 -78 4 -70 9 -62M-14 -62C-2 -58 10 -50 16 -42M-14 -40C2 -38 14 -32 19 -26M-14 -18C4 -17 16 -14 21 -11", "hs", 1.4) +
            rect(-25, -88, 12, 2.6, "tw") + lit(-6, -8, -78) + lit(4, -6, -58)
    },
    "white_mosque" to Landmark(w = 78, h = 116, color = "#F6EEDC") {
        fun mn(x: Double) = rect(x - 4, -40, 8, 40, "tw") + rect(x - 3, -84, 6, 46, "tw") + rect(x - 5, -62, 10, 3, "tw") + rect(x - 4.5, -86, 9, 3, "tw") +
            rect(x - 2, -100, 4, 15, "tw") + onion(x, -99, 2.6) + line("M$x -106v-8", "#E8B548", 1.2)
        fun dm(x: Double, y: Double, k: Double) = rect(x - k * .8, y - 7, k * 1.6, 9, "tw") +
            shape("M${x - k * .85} ${y - 6}C${x - k * 1.25} ${y - 6 - k * .7} ${x - k * .8} ${y - 6 - k * 1.5} $x ${y - 6 - k * 1.8}C${x + k * .8} ${y - 6 - k * 1.5} ${x + k * 1.25} ${y - 6 - k * .7} ${x + k * .85} ${y - 6}Z", "tw") +
            line("M${x - k * .8} ${y - 6}h${k * 1.6}", "l1", 1.4) + line("M$x ${y - 6 - k * 1.7}v-9", "#E8B548", 1.5)
        outlined("l3", .9, mn(-72.0) + mn(72.0) + dm(-34.0, -34.0, 14.0) + dm(34.0, -34.0, 14.0) + dm(0.0, -44.0, 21.0) + rect(-66, -30, 132, 30, "tw") +
            rect(-24, -44, 48, 44, "tw") + line("M-66 -30H-24M24 -30H66M-24 -44H24", "l1", 1.5) +
            nums(-59, -48, -37, 37, 48, 59).flatMap { x -> arch(x, 0, 3.8, 20, "l3") } + arch(0, 0, 10, 34, "l3") + arch(0, 0, 5, 20, "hi") +
            nums(-18, 18).flatMap { x -> arch(x, -8, 2.6, 18, "l3") })
    },
    "dome_of_the_rock" to Landmark(w = 50, h = 96) {
        rect(-54, -6, 108, 6, "tw") + shape(pts(-48, -4, -48, -36, -26, -40, 26, -40, 48, -36, 48, -4), "tw") +
            shape(pts(-48, -24, -48, -36, -26, -40, 26, -40, 48, -36, 48, -24, 26, -26, -26, -26), "#4A8AA3") +
            line("M-26 -40V-6M26 -40V-6M-48 -36L-26 -40H26L48 -36", "hs", 1.4) +
            nums(-17, 0, 17).flatMap { x -> arch(x, -9, 4.4, 14, if (x != 0.0) "hi" else "l5") } + nums(-37, 37).flatMap { x -> arch(x, -9, 4, 13, "hi") } +
            rect(-20, -53, 40, 14, "#4A8AA3") + line("M-15 -46H15", "hi", 5, dash = "2 5") + dome(0, -52, 23, 32, gold) +
            line("M-10 -54C-10 -68 -6 -78 -2 -83M10 -54C10 -68 6 -78 2 -83", "hi", 1, alpha = .7) + line("M0 -83V-91", "#E8B548", 1.6) +
            shape("M2.5 -96A3.5 3.5 0 1 0 2.5 -90A4.5 4.5 0 0 1 2.5 -96Z", gold)
    },
    "petra_treasury" to Landmark(w = 90, h = 150) {
        val f = "carved"
        fun col(x: Double, y: Double, h: Double, w: Double = 3.0) = rect(x - w, y - h, w * 2, h, f) + line("M${x + w - 1} ${y}v${-h}", "l3", 1)
        shape("M-96 14C-90 -30 -84 -70 -74 -104C-66 -130 -56 -146 -36 -152C-8 -160 24 -164 60 -156C96 -150 120 -136 150 -134V14Z", "r4") +
            shape("M-96 14C-90 -30 -84 -70 -74 -104C-66 -130 -56 -146 -36 -152C-52 -110 -60 -50 -56 14Z", "l5", alpha = .35) +
            line("M66 -146C60 -100 72 -60 64 4M92 -142C86 -96 98 -50 90 6M-64 -112C-58 -80 -64 -40 -60 0", "l5", 2, alpha = .25) +
            shape(pts(-44, 2, -44, -122, 44, -122, 44, 2), "l5", alpha = .5) + rect(-40, -58, 80, 8, f) + rect(-42, -4, 84, 6, f) +
            nums(-36, -23, -10, 10, 23, 36).flatMap { x -> col(x, -3.0, 48.0) } + shape(pts(-26, -57, 0, -72, 26, -57), f) + rect(-5, -30, 10, 28, "l5") +
            rect(-40, -100, 24, 5, f) + rect(16, -100, 24, 5, f) + shape(pts(-41, -99, -16, -99, -16, -112), f) + shape(pts(41, -99, 16, -99, 16, -112), f) +
            nums(-36, -20, 20, 36).flatMap { x -> col(x, -70.0, 26.0, 2.4) } + nums(-8, 0, 8).flatMap { x -> col(x, -70.0, 30.0, 2.0) } +
            rect(-12, -104, 24, 5, f) + shape(pts(-13, -103, 0, -118, 13, -103), f) + circle(0, -120, 3.5, f)
    },
    "pyramids" to Landmark(w = 78, h = 92) {
        listOf(nums(-52, 34, 54), nums(56, 30, 46), nums(6, 54, 92)).flatMap { (x, w, h) -> shape(pts(x - w, 4, x, -h, x + w, 4), "tw") +
            shape(pts(x, -h, x + w, 4, x + w * .28, 4), "l5", alpha = .35) + line((0 until floor(h / 13).toInt()).joinToString("") { i ->
                val t = (i * 13 + 8) / (h + 4)
                "M${x - w * (1 - t)} ${4 - t * (h + 4)}H${x + w * .28 * (1 - t)}"
            }, "hs", 1, alpha = .7) }
    },
    "marina_bay_sands" to Landmark(w = 56, h = 108) {
        nums(-34, 0, 34).flatMap { x -> shape(pts(x - 12, 0, x - 7, -46, x - 7, -86, x + 7, -86, x + 7, -46, x + 12, 0), "tw") + line("M$x -2V-84", "hs", 1.4) +
            lit(x - 4, -8, -80) + lit(x + 4, -8, -80) } +
            shape("M-54 -88C-50 -98 -40 -99 -30 -99H50Q62 -98 70 -91C60 -86 48 -85 40 -85H-46Z", "tw") + line("M-46 -92H58", "hi", 2, dash = "2 5") +
            nums(-34, -20, 6, 22, 38).flatMap { x -> circle(x, -101, 3.4, "l4") }
    },
    "merlion" to Landmark(w = 26, h = 88) {
        shape("M-20 2C-14 -8 18 -8 26 2Z", "l4") +
            shape("M-12 -2C-20 -20 -8 -30 -12 -46C-18 -52 -18 -62 -12 -70C-6 -80 10 -82 16 -74L18 -70L24 -66L23 -61L15 -58C14 -54 12 -50 12 -46C18 -30 14 -14 14 -2Z", "tw") +
            shape("M-10 -8C-20 -10 -24 -20 -22 -28C-16 -26 -12 -20 -8 -14Z", "tw") +
            line("M-8 -44C-12 -52 -10 -62 -4 -68M-2 -46C-6 -54 -4 -62 2 -66M-8 -34q5 5 10 0q5 5 9 0M-8 -24q5 5 10 0q5 5 10 0M-8 -14q5 5 10 0q5 5 10 0", "hs", 1.4) +
            circle(13, -70, 1.5, "hi") + line("M23 -62C38 -62 46 -40 48 0", "hi", 3, alpha = .8)
    },
    "petronas_towers" to Landmark(w = 38, h = 172) {
        rect(-10, -72, 20, 4, "tw") + line("M-8 -54L0 -70L8 -54", "tw", 1.6) +
            nums(-22, 22).flatMap { x -> at(x, 0, 1, shape(mirror(pts(14, 0, 14, 72, 12, 74, 12, 100, 9.5, 102, 9.5, 118, 7, 120, 7, 130, 4, 134, 3, 142, 1, 146, .4, 172)), "tw") +
                line("M-14 -24H14M-14 -48H14M-12 -74H12M-12 -88H12M-9.5 -102H9.5M-7 -120H7", "hs", 1.3) +
                nums(-9, -3, 3, 9).flatMap { a -> lit(a, -6, if (abs(a) > 5) -96 else -114, 2.2) } + circle(0, -144, 3, "tw")) }
    },
    "turtle_tower" to Landmark(w = 32, h = 92) {
        at(0, 0, 1.4, shape("M-32 3C-24 -6 -14 -7 0 -7S24 -6 32 3Z", "l4") + rect(-16, -26, 32, 20, "tw") + rect(-18, -28, 36, 3, "tw") +
            rect(-12, -43, 24, 16, "tw") + rect(-14, -45, 28, 3, "tw") + rect(-7.5, -56, 15, 12, "tw") + shape("M-12 -54Q-6 -57 -4 -62H4Q6 -57 12 -54Z", "l4") +
            line("M-16 -25H16M-12 -42H12", "hs", 1.1) + nums(-10, 0, 10).flatMap { x -> arch(x, -8, 3, 13, if (x != 0.0) "l5" else "hi") } +
            nums(-6, 6).flatMap { x -> arch(x, -30, 2.6, 9, "l5") } + arch(0, -46, 2.2, 7, "hi"))
    },
    "bitexco_tower" to Landmark(w = 18, h = 164) {
        shape("M-13 0C-18 -56 -14 -116 3 -156C14 -116 18 -56 13 0Z", "tw") + line("M3 -156V-168", "tw", 1.6) +
            line("M-4 0C-8 -56 -4 -116 3 -154M6 0C8 -56 8 -112 3 -154", "hs", 1.2) + circle(17, -112, 13, "tw", ry = 3.2) + line("M8 -104L22 -110", "tw", 2) +
            line("M7 -113.5H27", "hi", 1.4, dash = "1.5 3") + lit(-10, -8, -84) + lit(1, -8, -130) + lit(10.5, -8, -84)
    },
    "angkor_wat" to Landmark(w = 84, h = 112) {
        fun bud(x: Double, y: Double, w: Double, h: Double) = rect(x - w, y, w * 2, -y, "tw") +
            shape("M${x - w} ${y}C${x - w * 1.25} ${y - h * .45} ${x - w * .55} ${y - h * .8} $x ${y - h}C${x + w * .55} ${y - h * .8} ${x + w * 1.25} ${y - h * .45} ${x + w} ${y}Z", "tw") +
            nums(.12, .3, .47, .63, .78).flatMap { k -> line("M${x - w * (1.08 - k * .85)} ${y - h * k}H${x + w * (1.08 - k * .85)}", "hs", 1.2) } +
            arch(x, y + 14, w * .32, 13, "hi")
        bud(-64.0, -28.0, 9.0, 36.0) + bud(64.0, -28.0, 9.0, 36.0) + bud(-32.0, -36.0, 11.0, 46.0) + bud(32.0, -36.0, 11.0, 46.0) +
            bud(0.0, -44.0, 14.0, 68.0) + rect(-50, -30, 100, 30, "tw") + rect(-84, -17, 168, 17, "tw") + line("M-84 -17H84M-50 -30H50", "hs", 1.4) +
            nums(-76, -68, -60, -52, -44, -36, -28, -20, 20, 28, 36, 44, 52, 60, 68, 76).flatMap { x -> rect(x - 2, -12, 4, 10, "l5") } +
            shape(pts(-12, 2, -9, -24, 9, -24, 12, 2), "hs", alpha = .8) + shape(pts(-12, -22, 0, -34, 12, -22), "tw") + rect(-4, -20, 8, 18, "l5")
    },
    "bank_of_china" to Landmark(w = 18, h = 168) {
        shape(pts(-16, 0, -16, -84, 0, -104, 0, -122, 16, -146, 16, 0), "tw") + line("M6 -132V-168M11 -139V-168", "tw", 1.6) +
            line("M-16 0L16 -34L-16 -68L0 -86M16 0L-16 -34L16 -68L0 -86L16 -104M-16 -84L0 -104M0 -86V-122M0 -122L16 -104M-16 -34H16M-16 -68H16", "hs", 1.4) +
            lit(-11, -8, -76, 2) + lit(11, -8, -118, 2)
    },
    "oriental_pearl" to Landmark(w = 26, h = 172, color = "#B0567F") {
        line("M-26 0L-3 -42M26 0L3 -42M-6 0V-104M0 0V-104M6 0V-104", "tw", 3.6) + circle(0, -46, 17, "tw") + circle(0, -108, 12, "tw") +
            circle(0, -130, 5, "tw") + line("M-16 -48H16M-14 -40H14M-11 -109H11", "hi", 2, dash = "2 4") +
            line("M-11 -56Q0 -64 11 -56M-7 -115Q0 -121 7 -115", "hs", 1.4) + rect(-3, -128, 6, 14, "tw") + line("M0 -132V-150", "tw", 2.6) +
            line("M0 -150V-172", "tw", 1.3) + rect(-7, -80, 14, 4, "tw") + nums(-11, 11).flatMap { x -> circle(x, -4, 5, "tw") }
    },
    "shanghai_tower" to Landmark(w = 15, h = 162) {
        shape("M-14 0C-16 -60 -12 -116 -7 -156L7 -162C12 -116 16 -60 14 0Z", "tw") +
            line("M-14 -6C-6 -50 8 -90 9 -158M-3 0C6 -40 14 -70 13 -110M-15 -50C-10 -90 0 -120 1 -159", "hs", 1.4) + lit(-8, -10, -110, 2) +
            lit(7, -10, -110, 2)
    },
    "temple_of_heaven" to Landmark(w = 52, h = 122, color = "#B4493F") {
        fun roof(y: Double, w: Double, top: Double, h: Double) = shape("M${-w - 2} ${y}Q${-w * .7} ${y - h * .45} ${-top} ${y - h}H${top}Q${w * .7} ${y - h * .45} ${w + 2} ${y}Z", "#3D6C98") +
            line("M${-w - 1} ${y}H${w + 1}", "hi", 1.8) +
            line(nums(-.5, 0, .5).joinToString("") { k -> "M${k * w * 1.3} ${y - 2}L${k * top * 1.2} ${y - h}" }, "hi", .8, alpha = .5)
        listOf(nums(52, 0), nums(44, 8), nums(36, 16)).flatMap { (w, y) -> rect(-w, -y - 8, w * 2, 8, "hi") + line("M${-w} ${-y - 8}H$w", "hs", 1.4) } +
            rect(-7, -24, 14, 24, "hs") + rect(-25, -50, 50, 26, "tw") +
            nums(-17, -6, 6, 17).flatMap { x -> rect(x - 3.6, -44, 7.2, 20, if (x * x > 40) "hi" else "l5", alpha = .85) } + roof(-49.0, 34.0, 22.0, 14.0) +
            rect(-19, -70, 38, 8, "tw") + roof(-69.0, 27.0, 16.0, 13.0) + rect(-13, -89, 26, 8, "tw") + roof(-88.0, 21.0, 2.0, 22.0) + circle(0, -113, 4, gold)
    },
    "taipei_101" to Landmark(w = 20, h = 180) {
        shape(mirror(pts(19, 0, 13, 46)), "tw") + (0 until 8).flatMap { i ->
            val y = -46 - i * 11
            shape(pts(-9.5, y + .5, -13, y - 11, 13, y - 11, 9.5, y + .5), "tw") + line("M-13 ${y - 10.4}H13", "hs", 1.3) +
                line("M-7 ${y - 5}H7", "hi", 2.6, alpha = .8, dash = "2 4")
        } + rect(-8, -141, 16, 8, "tw") + rect(-5, -150, 10, 10, "tw") + line("M0 -150V-180", "tw", 2) + line("M-8 -141H8", "hs", 1.3) + lit(-7, -5, -40) +
            lit(0, -5, -40) + lit(7, -5, -40)
    },
    "torii" to Landmark(w = 36, h = 66, color = "#D05440") {
        shape(pts(-26, 2, -23, -56, -17, -56, -19, 2), "tw") + shape(pts(26, 2, 23, -56, 17, -56, 19, 2), "tw") + rect(-32, -46, 64, 5, "tw") +
            rect(-3, -56, 6, 12, "tw") + shape("M-40 -66Q0 -58 40 -66L38 -57Q0 -52 -38 -57Z", "tw") + line("M-40 -66Q0 -58 40 -66", "l5", 2.6) +
            nums(-23, 23).flatMap { x -> rect(x - 5, -5, 10, 7, "l5") }
    },
    "lotus_temple" to Landmark(w = 48, h = 66) {
        fun petal(x: Double, w: Double, h: Double, a: Double, v: String = "tw") = turned(x, -6, a, shape("M${-w} 0C${-w} ${-h * .5} ${-w * .4} ${-h * .85} 0 ${-h}C${w * .4} ${-h * .85} $w ${-h * .5} $w 0Z", v) +
            line("M0 -2V${-h + 4}", "hs", 1))
        petal(-12.0, 12.0, 56.0, -12.0) + petal(12.0, 12.0, 56.0, 12.0) + petal(0.0, 13.0, 62.0, 0.0) + petal(-22.0, 13.0, 46.0, -26.0) +
            petal(22.0, 13.0, 46.0, 26.0) + petal(-13.0, 13.0, 40.0, -8.0) + petal(13.0, 13.0, 40.0, 8.0) + petal(-32.0, 11.0, 32.0, -44.0) +
            petal(32.0, 11.0, 32.0, 44.0) + petal(0.0, 12.0, 32.0, 0.0) + rect(-50, -8, 100, 8, "tw") + line("M-50 -8H50", "hs", 1.4)
    },
    "taj_mahal" to Landmark(w = 82, h = 126) {
        fun mn(x: Double) = shape(pts(x - 4, -8, x - 2.8, -84, x + 2.8, -84, x + 4, -8), "tw") +
            nums(34, 60, 84).flatMap { y -> rect(x - 5, -y - 1, 10, 2.6, "tw") } + line("M${x - 2} -91V-85M${x + 2} -91V-85", "tw", 1.4) +
            dome(x, -90, 4.5, 7) + line("M$x -96v-5", "tw", 1.2)
        fun pt(x: Double, y: Double, w: Double, h: Double, v: String) = shape("M${x - w} ${y}V${y - h * .62}Q${x - w * .8} ${y - h * .85} $x ${y - h}Q${x + w * .8} ${y - h * .85} ${x + w} ${y - h * .62}V${y}Z", v)
        mn(-78.0) + mn(78.0) + rect(-84, -9, 168, 9, "tw") + line("M-84 -9H84", "hs", 1.4) +
            nums(-25, 25).flatMap { x -> rect(x - 6, -66, 12, 10, "tw") + dome(x, -65, 9, 12) + line("M$x -76v-6", "tw", 1.3) } + rect(-15, -68, 30, 12, "tw") +
            shape("M-16 -67C-30 -82 -22 -102 0 -115C22 -102 30 -82 16 -67Z", "tw") + line("M-16 -68H16", "hs", 1.8) + line("M0 -114V-127", "tw", 1.6) +
            shape(pts(-42, -8, -42, -50, -36, -57, 36, -57, 42, -50, 42, -8), "tw") + rect(-16, -63, 32, 55, "tw") +
            line("M-16 -8V-63H16V-8M-42 -50L-36 -57H-16M42 -50L36 -57H16", "hs", 1.3) + pt(0.0, -9.0, 11.0, 46.0, "l5") + pt(0.0, -9.0, 5.0, 22.0, "hi") +
            nums(-29, 29).flatMap { x -> pt(x, -9.0, 7.0, 21.0, "l5") + pt(x, -33.0, 7.0, 19.0, "l5") }
    },
    "gateway_of_india" to Landmark(w = 42, h = 96) {
        shape("M-40 0V-60H40V0ZM-11 0V-32Q-9 -44 0 -50Q9 -44 11 -32V0ZM-32 0V-20Q-30 -27 -25 -31Q-20 -27 -18 -20V0ZM18 0V-20Q20 -27 25 -31Q30 -27 32 -20V0Z", "tw", evenOdd = true) +
            rect(-43, -64, 86, 6, "tw") + rect(-17, -72, 34, 9, "tw") + dome(0, -71, 14, 9) +
            nums(-37, -18, 18, 37).flatMap { x -> rect(x - 4.5, -80, 9, 80 - 58, "tw") + rect(x - 6, -82, 12, 3, "tw") + dome(x, -81, 5, 9) +
                line("M$x -89v-6", "tw", 1.4) + rect(x - 1.5, -77, 3, 7, "hi") } +
            line("M-40 -58H40M-40 -38H-14M14 -38H40", "hs", 1.4) + line("M-34 -48H-16M16 -48H34", "hi", 4, alpha = .7, dash = "2 5")
    },
    "golden_gate" to Landmark(h = 104, wide = true, color = "#C8523D") {
        suspensionBridge()
    },
    "vegas_sign" to Landmark(w = 46, h = 118, color = "#D9574A") {
        line("M-22 0V-100M22 0V-100", "l5", 4) + shape("M-48 -66Q-36 -92 0 -92T48 -66Q36 -34 0 -34T-48 -66Z", "tw") +
            shape("M-43 -66Q-32 -87 0 -87T43 -66Q32 -39 0 -39T-43 -66Z", "#FFF6E0") + text("Welcome to", -70, 9, "#3D6C98", spacing = .5) +
            text("LAS VEGAS", -55, 12, "#D9574A") + shape(List(16) { i ->
                val k = if (i % 2 != 0) 4.5 else if (i % 4 != 0) 9.0 else 15.0
                nums(k * sin(PI * i / 8), -106 - k * cos(PI * i / 8))
            }, gold) + (0 until 18).flatMap { i ->
                val a = PI * i / 9
                circle(45.5 * cos(a), -63 + 26.5 * sin(a), 1.5, "#FFE9A8")
            }
    },
    "willis_tower" to Landmark(w = 20, h = 172) {
        shape(pts(-19, 0, -19, -70, -12, -70, -12, -96, -6.5, -96, -6.5, -138, 6.5, -138, 6.5, -112, 12, -112, 12, -84, 19, -84, 19, 0), "tw") +
            line("M-3.5 -138V-172M3.5 -138V-166", "tw", 1.8) + line("M-19 -36H19M-12 -76H19M-6.5 -104H12M-6.5 -132H6.5", "l5", 3, alpha = .45) +
            line("M-6.5 -2V-96M6.5 -2V-112", "hs", 1) + lit(-13, -6, -66) + lit(-3, -6, -128) + lit(3, -6, -128) + lit(10, -6, -80) + lit(15.5, -6, -80)
    },
    "cn_tower" to Landmark(w = 16, h = 182) {
        shape(pts(-15, 0, -5, -36, -3.5, -108, 3.5, -108, 5, -36, 15, 0), "tw") + line("M0 0V-104", "hs", 1.3) +
            shape("M-4 -106L-13 -113Q-16 -118 -12 -122H12Q16 -118 13 -113L4 -106Z", "tw") + line("M-12 -117H12", "hi", 2.4, dash = "2 4") +
            shape(pts(-7, -122, -4, -128, 4, -128, 7, -122), "tw") + shape(pts(-2.6, -126, -1.8, -148, 1.8, -148, 2.6, -126), "tw") +
            rect(-4.5, -150, 9, 5, "tw") + line("M-3 -147.5H3", "hi", 1.4) + line("M0 -148V-182", "tw", 1.8) + line("M0 -158V-163M0 -170V-175", "hs", 2)
    },
    "angel_column" to Landmark(w = 26, h = 142) {
        listOf(nums(26, 0), nums(21, 5), nums(16, 10)).flatMap { (w, y) -> rect(-w, -y - 5, w * 2, 6, "tw") } + rect(-11, -32, 22, 18, "tw") +
            rect(-13, -34, 26, 3, "tw") + rect(-4.5, -102, 9, 70, "tw") + line("M-4.5 -52H4.5M-4.5 -72H4.5M-4.5 -92H4.5M-11 -31H11", "hs", 1.4) +
            shape(pts(-5, -101, -9, -108, 9, -108, 5, -101), "tw") + rect(-4, -112, 8, 5, "tw") + rect(-3, -27, 6, 13, "l5") +
            nums(-17, 17).flatMap { x -> circle(x, -17, 3, "hi") } + shape(pts(-3.5, -111, -1.8, -124, 1.8, -124, 3.5, -111), gold) +
            circle(0, -127, 2.6, gold) +
            shape("M-1 -122C-8 -134 -16 -136 -20 -133C-17 -126 -10 -119 -1 -117ZM1 -122C8 -134 16 -136 20 -133C17 -126 10 -119 1 -117Z", gold) +
            line("M1 -122L6 -138", "#E8B548", 1.8) + ring(6, -140, 2.6, "#E8B548", 1.4)
    },
    "christ_redeemer" to Landmark(w = 40, h = 132, far = true) {
        shape("M-150 30C-120 -8 -84 -8 -56 -32C-36 -50 -24 -76 -8 -78H8C22 -74 32 -48 56 -34C84 -18 110 -10 150 -2V60H-150Z", "l3") +
            shape("M8 -78C22 -74 32 -48 56 -34C84 -18 110 -10 150 -2V60H40C44 10 8 -30 8 -78Z", "l4", alpha = .35) +
            at(0, -77, 1.4, rect(-7, -3, 14, 4, "tw") + rect(-5, -8, 10, 6, "tw") + line("M-5 -7.6H5", "hs", .7) +
                // the robe with its wide sleeves, then the hands, the neck, the hair and the beard
                shape(
                    "M-4.4 -7.5C-4 -14 -4.4 -19 -4.8 -23.5C-9 -23 -14 -24.5 -21 -26.6L-20.6 -30C-14 -30.4 -8 -31.4 -3.4 -33.2L0 -34L3.4 -33.2" +
                        "C8 -31.4 14 -30.4 20.6 -30L21 -26.6C14 -24.5 9 -23 4.8 -23.5C4.4 -19 4 -14 4.4 -7.5Z",
                    "tw",
                ) +
                shape("M-20.5 -29.6L-24.6 -29.3Q-26 -28.6 -24.6 -27.7L-20.7 -27.2ZM20.5 -29.6L24.6 -29.3Q26 -28.6 24.6 -27.7L20.7 -27.2Z", "tw") + rect(-1.2, -35.5, 2.4, 3, "tw") +
                shape("M-2.7 -33.8C-3.3 -36 -3 -40.6 0 -40.8C3 -40.6 3.3 -36 2.7 -33.8L1.5 -34.6L0 -32.8L-1.5 -34.6Z", "tw") +
                shape("M-1.5 -38.2Q0 -39.4 1.5 -38.2L1.3 -35.9Q0 -34.6 -1.3 -35.9Z", "hs") +
                line("M-3.2 -32Q-1.5 -27 2.8 -24.5M-2.6 -22C-2.8 -17 -2.6 -13 -2.8 -9M0 -21V-9M2.6 -23C2.4 -17 2.6 -13 2.8 -9M-17 -28.6Q-10 -27.6 -5.4 -28.4M17 -28.6Q10 -27.6 5.4 -28.4", "hs", .6))
    },
    "obelisk" to Landmark(w = 14, h = 146) {
        rect(-15, -6, 30, 6, "tw") + rect(-11, -11, 22, 6, "tw") + shape(pts(-8, -10, -5.5, -130, 0, -146, 5.5, -130, 8, -10), "tw") +
            shape(pts(0, -146, 5.5, -130, 8, -10, 2, -10, 1.5, -130), "l5", alpha = .3) + line("M-5.5 -130H5.5", "hs", 1.2) + rect(-1.5, -126, 3, 5, "hi") +
            rect(-3, -24, 6, 13, "l5") + nums(-24, 24).flatMap { x -> line("M$x 0V-20", "l5", 2) + circle(x, -22, 3, "hi") }
    },
    "opera_house" to Landmark(w = 70, h = 80, color = "#FBF5E7") {
        fun sail(x: Double, w: Double, h: Double, k: Double = 1.0) = flipped(x, -14, k, shape("M0 2C${w * .08} ${-h * .5} ${w * .4} ${-h * .9} $w ${-h}C${w * .82} ${-h * .62} ${w * .86} ${-h * .25} ${w * .98} 2Z", "tw") +
            shape("M$w ${-h}C${w * .82} ${-h * .62} ${w * .86} ${-h * .25} ${w * .98} 2H${w * 1.3}C${w * 1.28} ${-h * .3} ${w * 1.18} ${-h * .65} $w ${-h}Z", "l4") +
            line("M${w * .3} 0C${w * .34} ${-h * .5} ${w * .6} ${-h * .82} ${w * .94} ${-h * .96}M${w * .62} 0C${w * .62} ${-h * .4} ${w * .72} ${-h * .75} ${w * .95} ${-h * .95}", "l1", 1.1))
        sail(72.0, 28.0, 34.0, -1.0) + sail(-70.0, 30.0, 32.0) + sail(-47.0, 36.0, 49.0) + sail(-14.0, 46.0, 66.0) +
            shape(pts(-74, 2, -68, -14, 68, -14, 74, 2), "l4") + line("M-60 -7H60", "hi", 3, alpha = .8, dash = "2 6") + line("M-68 -14H68", "hs", 1.4)
    },
    "cham_tower" to Landmark(w = 40, h = 108, color = "#B0603F") {
        val t = shape(mirror(pts(17, 0, 16, 44, 19, 47, 19, 50, 13, 54, 12, 66, 15, 69, 15, 72, 9, 76, 8, 86, 10, 88, 10, 91, 4, 96, 0, 108)), "tw") +
            line("M-17 -46H17M-13 -68H13M-8 -88H8M-10 -4V-42M10 -4V-42", "hs", 1.3, alpha = .7) + shape("M-6 0V-20Q-5 -28 0 -34Q5 -28 6 -20V0Z", "l5") +
            shape("M-3 -56V-60Q0 -66 3 -60V-56Z", "l5")
        at(-31, 0, .5, t) + at(31, 0, .62, t) + t
    },
    "big_buddha" to Landmark(w = 42, h = 108) {
        rect(-40, -8, 80, 9, "tw") + shape("M-38 -8Q-34 -18 -27 -8Q-22 -19 -16 -8Q-10 -20 -5 -8Q0 -20 5 -8Q10 -20 16 -8Q22 -19 27 -8Q34 -18 38 -8Z", "tw") +
            shape("M-36 -18C-40 -30 -24 -34 -17 -36C-24 -50 -20 -66 -7 -72H7C20 -66 24 -50 17 -36C24 -34 40 -30 36 -18C24 -12 -24 -12 -36 -18Z", "tw") +
            rect(-4.5, -78, 9, 8, "tw") + circle(0, -86, 9.5, "tw", ry = 11) + dome(0, -95, 5.5, 8) + shape(pts(-2, -102, 0, -110, 2, -102), "tw") +
            rect(-11.5, -90, 3, 11, "tw") + rect(8.5, -90, 3, 11, "tw") +
            line("M-14 -64C-4 -58 4 -52 10 -36M-34 -22C-16 -26 6 -22 26 -18M-16 -38C-12 -32 -4 -30 2 -30M16 -38C12 -34 8 -31 2 -30M-9 -92Q0 -98 9 -92M-5 -86h3M2 -86h3M-2.5 -80q2.5 1.5 5 0", "hs", 1.4)
    },
    "meru_temple" to Landmark(w = 30, h = 146) {
        rect(-26, -10, 52, 10, "tw") + rect(-20, -18, 40, 9, "tw") + line("M-26 -10H26M-20 -18H20", "hs", 1.3) +
            (0 until 7).flatMap { i -> val y = -18 - i * 16.5
        val w = 27 - i * 2.9
        rect(-w * .4, y - 9, w * .8, 10, "tw") + rect(-w * .16, y - 7, w * .32, 6, "hi") +
            shape("M${-w} ${y - 7}Q${-w * .55} ${y - 10} ${-w * .34} ${y - 18}H${w * .34}Q${w * .55} ${y - 10} $w ${y - 7}L${w * .86} ${y - 4.5}H${-w * .86}Z", "l5") } +
            line("M0 -134V-146", "l5", 1.8) + shape(pts(-3, -10, -3, -16, 3, -16, 3, -10), "l5")
    },
    "overwater_villas" to Landmark(w = 84, h = 62) {
        line("M-110 -11H160", "tw", 3) + line("M-100 -10V2M-84 -10V2M-14 -10V2M24 -10V2M94 -10V2M112 -10V2M130 -10V2", "tw", 1.8) +
            listOf(nums(-50, 1), nums(52, .86), nums(2, 1.2)).flatMap { (x, k) -> at(x, 0, k, line("M-18 -9V2M-7 -9V2M7 -9V2M18 -9V2", "l5", 2) +
                rect(-22, -13, 44, 4, "tw") + rect(-16, -28, 32, 16, "hi") + line("M-15 -13V-28M-5 -13V-28M5 -13V-28M15 -13V-28", "tw", 2) +
                rect(-4, -26, 8, 13, "tw") + shape("M-27 -26Q-10 -36 -4 -52H4Q10 -36 27 -26L24 -23H-24Z", "l5") +
                line("M-18 -30Q-6 -38 -1 -48M18 -30Q6 -38 1 -48", "l3", 1.2, alpha = .6)) }
    },
    "beach_palapa" to Landmark(w = 40, h = 92, color = "#C08F54") {
        // a thatched pavilion at the end of a pier, with lamps
        fun thatch(y: Double, w: Double, top: Double, h: Double) = shape(
            "M${-top} ${y - h}Q${-w * .45} ${y - h * .5} ${-w} ${y}" + (0 until 12).joinToString("") { "l${w / 12} ${if (it % 2 == 0) 4 else -4}" } + "l0 0" +
                (0 until 12).joinToString("") { "l${w / 12} ${if (it % 2 == 0) 4 else -4}" } + "Q${w * .45} ${y - h * .5} $top ${y - h}Z",
            "tw",
        ) + line(nums(-.62, -.3, 0, .3, .62).joinToString("") { k -> "M${top * k} ${y - h + 2}Q${w * k * .5} ${y - h * .5} ${w * k} ${y - 1}" }, "l5", .9, alpha = .35)
        line("M-34 -12H150", "l5", 3.4) + line("M-28 -10V3M-10 -10V3M10 -10V3M28 -10V3M50 -10V3M72 -10V3M94 -10V3M116 -10V3M138 -10V3", "l5", 2) +
            line("M44 -24H150M44 -13V-26M66 -13V-26M88 -13V-26M110 -13V-26M132 -13V-26", "l5", 1.3) +
            rect(-24, -44, 48, 31, "hi", alpha = .3) + line("M-27 -13V-48M-9 -13V-48M9 -13V-48M27 -13V-48", "l5", 2.4) + line("M-27 -22H-9M9 -22H27", "l5", 1.3) +
            thatch(-46.0, 42.0, 13.0, 24.0) + thatch(-67.0, 20.0, 2.0, 22.0) + line("M0 -88V-93", "l5", 1.6) +
            nums(-18, 0, 18).flatMap { x -> line("M$x -44v5", "l5", .9) + circle(x, -36, 3, "hi") }
    },
    "blue_dome_church" to Landmark(w = 44, h = 96, color = "#F7F2E6") {
        val blue = "#3E7CB1"
        rect(-28, -38, 70, 38, "tw") + shape(pts(-28, -38, -28, -40, 42, -40, 42, -38), "l2") + rect(-10, -52, 36, 14, "tw") +
            nums(-3, 8, 19).flatMap { x -> arch(x, -41, 2, 8, blue) } + dome(8, -51, 20, 25, blue) + line("M8 -75V-86M4.5 -82H11.5", "tw", 2) +
            line("M-10 -52H26", "l2", 1.6) + rect(-44, -58, 18, 58, "tw") + shape("M-44 -57V-66A9 9 0 0 1 -26 -66V-57Z", "tw") + arch(-35, -56, 4, 14, "l3") +
            circle(-35, -59, 2.6, gold) + arch(-35, -34, 3, 12, "l3") + line("M-35 -75V-84M-38 -81H-32", "tw", 1.8) + line("M-44 -30H-26", "l2", 1.4) +
            arch(8, 0, 6, 21, blue) + nums(-14, 30).flatMap { x -> rect(x - 3, -24, 6, 9, blue) }
    },
    "city_walls" to Landmark(w = 74, h = 92) {
        shape(pts(-76, 0, -74, -30, 74, -30, 76, 0), "tw") + teeth(-74, -30, 148) + rect(-62, -50, 24, 50, "tw") + teeth(-62, -50, 24) +
            shape(pts(4, 0, 8, -62, 44, -62, 48, 0), "tw") + shape(pts(4, -62, 2, -72, 50, -72, 48, -62), "tw") + teeth(2, -72, 48) +
            rect(14, -86, 24, 14, "tw") + teeth(14, -86, 24) + line("M8 -62H44M-74 -14H74M-62 -36H-38", "hs", 1.4) +
            listOf(nums(-50, -44), nums(18, -50), nums(34, -50), nums(26, -34), nums(-22, -24), nums(62, -24)).flatMap { (x, y) -> rect(x - 1.4, y, 2.8, 8, "hi") } +
            arch(-14, 0, 6, 18) + line("M26 -90V-104", "tw", 1.4) + shape(pts(26, -104, 39, -100, 26, -96), "#C9564E")
    },
    "mayan_pyramid" to Landmark(w = 60, h = 98) {
        (0 until 8).flatMap { i -> val w = 60 - i * 5.4
        val y = -i * 9
        shape(pts(-w, y, -w + 3, y - 9.5, w - 3, y - 9.5, w, y), "tw") + line("M${-w + 3} ${y - 9}H${w - 3}", "hs", 1.3) } +
            shape(pts(-11, 1, -8, -72, 8, -72, 11, 1), "l4") +
            line((0 until 14).joinToString("") { i -> "M${-10 + i * .2} ${-3 - i * 5}H${10 - i * .2}" }, "hs", 1, alpha = .7) + rect(-17, -90, 34, 19, "tw") +
            rect(-19, -95, 38, 6, "tw") + line("M-17 -89H17", "hs", 1.3) + rect(-4, -84, 8, 12, "l5") +
            nums(-11, 11).flatMap { x -> rect(x - 2, -83, 4, 6, "hi") }
    },
    "lifeguard_tower" to Landmark(w = 40, h = 96, color = "#EE9286") {
        at(0, 0, 1.3, line("M-17 6V-20M17 6V-20M-17 4L17 -18M17 4L-17 -18", "hi", 2.6) + shape(pts(20, -20, 44, 6, 40, 6, 16, -18), "hi") +
            rect(-25, -23, 50, 4, "hi") + rect(-16, -48, 32, 26, "tw") + line("M-16 -42H16M-16 -36H16M-16 -30H16", "l5", .8, alpha = .25) +
            rect(-11, -43, 12, 10, "l5", alpha = .75) + rect(5, -42, 7, 19, "hi") + shape("M-24 -47Q0 -64 24 -47Z", "#3FA0A4") +
            line("M-24 -23V-33H-16M16 -33H24V-23", "hi", 1.6) + line("M0 -55V-72", "l5", 1.4) + shape(pts(0, -72, 12, -68.5, 0, -65), "#F2C14E"))
    },
    "mole_antonelliana" to Landmark(w = 37, h = 160) {
        rect(-34, -30, 68, 30, "tw") + rect(-37, -34, 74, 5, "tw") + rect(-30, -52, 60, 19, "tw") + nums(-24, -12, 0, 12, 24).flatMap { x -> arch(x, -36, 3.2, 12, "hi") + arch(x, 0, 3.6, 20) } +
            shape("M-31 -52C-30 -78 -17 -92 -9 -101H9C17 -92 30 -78 31 -52Z", "tw") + line("M-15 -53C-14 -78 -8 -92 -4 -100M15 -53C14 -78 8 -92 4 -100M0 -53V-100M-25 -72H25", "hs", 1) +
            line("M-37 -34H37M-31 -52H31", "hs", 1.5) + rect(-9, -114, 18, 14, "tw") + rect(-11.5, -116, 23, 3, "tw") + nums(-5, 0, 5).flatMap { x -> arch(x, -102, 1.6, 10, "hi") } +
            rect(-6, -124, 12, 9, "tw") + shape(pts(-7, -123, -1.8, -138, -.8, -160, .8, -160, 1.8, -138, 7, -123), "tw") + line("M-6 -124H6M-2.4 -136H2.4M-1.8 -145H1.8", "hs", 1.2) + circle(0, -160, 1.8, gold)
    },
    "two_towers" to Landmark(w = 26, h = 150) {
        turned(-10, 0, -1.2, rect(-10, -14, 20, 14, "tw") + teeth(-10, -14, 20) + shape(pts(-7, 0, -6.2, -128, 6.2, -128, 7, 0), "tw") + rect(-8, -133, 16, 6, "tw") + teeth(-8, -133, 16) +
            rect(-4, -145, 8, 12, "tw") + line("M0 -144V-152", "tw") + line("M-8 -127H8M-10 -14H10", "hs", 1.3) + arch(0, 0, 3, 10) + arch(0, -135, 1.6, 7, "hi") +
            nums(-108, -86, -64, -42).flatMap { y -> rect(-1.3, y, 2.6, 6, "hi", rx = 1) }) +
            turned(16, 0, 4.5, shape(pts(-7.5, 0, -7, -70, 7, -70, 7.5, 0), "tw") + line("M-7 -69H7M-7.4 -16H7.4", "hs", 1.3) + nums(-56, -36).flatMap { y -> rect(-1.3, y, 2.6, 6, "hi", rx = 1) } + arch(0, 0, 3, 10))
    },
    "verona_arena" to Landmark(w = 68, h = 62) {
        shape("M-68 0V-34Q-20 -42 20 -40T68 -32V0Z", "tw") + rect(-58, -58, 42, 58, "tw") + line("M-68 -18Q0 -24 68 -17M-58 -40H-16M-58 -57H-16", "hs", 1.5) +
            nums(-52, -42, -32, -22).flatMap { x -> arch(x, -42, 3.4, 12, "hi") } +
            nums(-63, -52, -42, -32, -22, -9, 3, 15, 27, 39, 51, 62).flatMapIndexed { i, x -> arch(x, 0, 3.8, 14) + arch(x, if (i in 1..4) -23 else if (x < 40) -24 else -21, 3.6, 11, if (i % 3 == 0) "hi" else "l5") }
    },
    "leaning_tower" to Landmark(w = 24, h = 118, color = "#F5EEE1") {
        turned(-5, 0, 5.5, rect(-17, -3, 34, 5, "tw") + rect(-15, -22, 30, 22, "tw") + nums(-11, -5.5, 0, 5.5, 11).flatMap { x -> line("M${x - 2.2} -2V-14a2.2 2.2 0 0 1 4.4 0V-2", "hs", 1, round = false) } +
            List(6) { i -> -22.0 - i * 13 }.flatMap { y -> rect(-12, y - 11, 24, 11, "l4", alpha = .55) + rect(-14.5, y - 13, 29, 3, "tw") + rect(-14.5, y - 1.2, 29, 2.4, "tw") +
                nums(-13, -8.7, -4.4, 0, 4.4, 8.7, 13).flatMap { x -> rect(x - .8, y - 12, 1.6, 12, "tw") } } +
            rect(-10.5, -114, 21, 15, "tw") + nums(-6, 0, 6).flatMap { x -> arch(x, -101, 1.8, 9, "l4") } + rect(-12, -116, 24, 3, "tw") + line("M0 -116V-124", "tw") + rect(5, -114, 9.5, 114, "l5", alpha = .12))
    },
    "giralda" to Landmark(w = 16, h = 158) {
        rect(-14, -6, 28, 6, "tw") + rect(-12, -98, 24, 98, "tw") + rect(-13.5, -101, 27, 4, "tw") + rect(-11, -118, 22, 18, "tw") + nums(-6.5, 0, 6.5).flatMap { x -> arch(x, -102, 2.1, 12, "hi") } +
            rect(-12.5, -120, 25, 3, "tw") + nums(-11, 11).flatMap { x -> line("M$x -120v-5", "tw", 1.8) } + rect(-8, -131, 16, 12, "tw") + nums(-3.5, 3.5).flatMap { x -> arch(x, -121, 1.5, 8, "hi") } +
            rect(-5.5, -139, 11, 9, "tw") + dome(0, -138, 5, 7) + line("M0 -144V-157", "tw", 2) + shape(pts(0, -156, 5, -153, 0, -149), "tw") + line("M-13 -98H13M-12 -119H12M-8 -131H8", "hs", 1.4) +
            nums(-7.5, 7.5).flatMap { x -> line("M$x -40V-92", "hs", 4.4, dash = "2 2.4", round = false, alpha = .8) } + nums(-84, -64, -44, -22).flatMap { y -> arch(0, y + 8, 2, 10, "hi") } + arch(0, 0, 3.4, 12)
    },
    "alhambra" to Landmark(w = 78, h = 98, color = "#B4614A") {
        fun tower(x: Double, w: Double, h: Double) = rect(x, -h, w, h - 30, "tw") + teeth(x, -h, w) + nums(.3, .7).flatMap { k -> arch(x + w * k, -h + 18, 1.7, 8, "hi") } + line("M$x ${-h + 4}h$w", "hs", 1.1)
        shape("M-90 2C-78 -12 -70 -28 -58 -36H62C74 -26 82 -10 94 2Z", "r3") + shape("M20 -36H62C74 -26 82 -10 94 2H46C48 -14 38 -26 20 -36Z", "l3", alpha = .45) + rect(-56, -48, 118, 16, "tw") + teeth(-56, -48, 118) +
            rect(-26, -60, 74, 16, "tw") + shape(pts(-28, -59, -22, -67, 44, -67, 50, -59), "l4") + tower(-52.0, 14.0, 72.0) + tower(-24.0, 25.0, 90.0) + tower(14.0, 13.0, 74.0) + tower(42.0, 16.0, 66.0) +
            nums(-66, -48, -34, -18, -2, 14, 30, 46, 62, 74).flatMapIndexed { i, x -> circle(x, -26 + (if (i in 1..8) -4 else 8), 7 + i % 3, "l4") }
    },
    "hemisferic" to Landmark(w = 68, h = 48, color = "#F6F2E8") {
        shape("M-70 0C-44 -34 -22 -48 0 -48S44 -34 70 0Z", "tw") + shape("M-52 0C-34 -25 -17 -34 0 -34S34 -25 52 0Z", "l4") + shape("M-24 0A24 25 0 0 1 24 0Z", "tw") + shape("M-10 0A10 14 0 0 1 10 0Z", "hi") +
            nums(-40, -32, 32, 40).flatMap { x -> line("M$x 0V${-30 + (abs(x) - 32) * 1.1 + 8}", "tw", 1.6) } + line("M-24 0A24 25 0 0 1 24 0", "hs", 1.4) + line("M-52 0C-34 -25 -17 -34 0 -34S34 -25 52 0", "hs", 1.4) + rect(-74, -2, 148, 4, "tw")
    },
    "guggenheim" to Landmark(w = 74, h = 86) {
        shape("M18 -8C16 -36 26 -56 50 -66C46 -52 52 -42 68 -46C64 -32 68 -18 74 -8Z", "l3") + shape("M50 -66C46 -52 52 -42 68 -46C64 -32 68 -18 74 -8H56C48 -24 42 -44 50 -66Z", "l4") + shape("M-54 -8C-62 -28 -54 -52 -32 -60C-30 -44 -24 -24 -16 -8Z", "l3") + shape("M-32 -60C-30 -44 -24 -24 -16 -8H-32C-40 -24 -42 -44 -32 -60Z", "l4") +
            shape("M-24 -8C-32 -40 -24 -70 -4 -88C-2 -72 8 -66 20 -74C12 -50 20 -26 26 -8Z", "tw") + shape("M-4 -88C-2 -72 8 -66 20 -74C12 -50 20 -26 26 -8H8C-2 -32 -8 -60 -4 -88Z", "hs", alpha = .55) + shape("M4 -8C0 -30 14 -46 34 -50C32 -38 38 -30 50 -32C46 -22 50 -14 54 -8Z", "tw") + shape("M34 -50C32 -38 38 -30 50 -32C46 -22 50 -14 54 -8H40C32 -20 28 -36 34 -50Z", "hs", alpha = .55) +
            shape("M-46 -8C-46 -24 -32 -34 -14 -32C-18 -24 -12 -16 -6 -8Z", "tw") + shape("M-14 -32C-18 -24 -12 -16 -6 -8H-18C-24 -16 -24 -26 -14 -32Z", "hs", alpha = .55) + rect(-74, -24, 26, 24, "hi", alpha = .5) + rect(-74, -24, 26, 24, "tw", alpha = .45) + rect(-74, -9, 148, 10, "tw") + line("M-74 -8H74M-74 -16H-48", "hs", 1.3) +
            nums(-8, 0, 8).flatMap { x -> rect(x - 2.4, -26, 4.8, 18, "hi") }
    },
    "fourviere" to Landmark(w = 60, h = 118) {
        fun tower(x: Double, k: Double, v: String) = at(x, -40, k, shape(pts(-7, 0, -6, -62, 6, -62, 7, 0), v) + rect(-8, -65, 16, 4, v) + nums(-6.5, -2.2, 2.2, 6.5).flatMap { a -> shape(pts(a - 1.6, -64, a, -72, a + 1.6, -64), v) } +
            line("M-6.5 -44H6.5M-6.8 -24H6.8M-8 -62H8", "hs", 1.2) + nums(-2.8, 2.8).flatMap { a -> arch(a, -47, 1.4, 11, "hi") } + arch(0, -28, 1.6, 10, "hi"))
        shape("M-120 4C-90 -14 -64 -36 -44 -42H44C64 -36 90 -14 124 4Z", "r3") + shape("M14 -42H44C64 -36 90 -14 124 4H52C52 -14 36 -30 14 -42Z", "l3", alpha = .45) + tower(-19.0, .86, "l4") + tower(26.0, .86, "l4") +
            rect(-26, -74, 52, 34, "tw") + shape(pts(-20, -72, 0, -92, 20, -72), "tw") + line("M-20 -73L0 -92L20 -73M-26 -58H26", "hs", 1.4) + nums(-11, 0, 11).flatMap { x -> arch(x, -40, 4, 16) } +
            circle(0, -78, 3.4, "hi") + nums(-12, 0, 12).flatMap { x -> arch(x, -60, 2, 10, "hi") } + line("M0 -92V-101M-2.6 -98H2.6", "tw") + tower(-32.0, 1.0, "tw") + tower(32.0, 1.0, "tw") +
            nums(-72, -58, -42, -24, 40, 56, 72).flatMapIndexed { i, x -> circle(x, -14 - (72 - abs(x)) * .34, 7 + i % 3 * 1.5, "l4") }
    },
    "notre_dame_de_la_garde" to Landmark(w = 60, h = 134) {
        shape("M-120 4C-84 -8 -60 -22 -46 -42L-38 -46H40L52 -36C70 -18 90 -8 124 4Z", "r3") + shape("M10 -46H40L52 -36C70 -18 90 -8 124 4H56C54 -16 32 -30 10 -46Z", "l3", alpha = .45) +
            shape(pts(-40, -44, -36, -56, 40, -56, 44, -44), "tw") + line("M-36 -56H40", "hs", 1.4) + rect(-8, -76, 42, 21, "tw") + line("M-8 -72H34M-8 -66H34M-8 -60H34", "hs", 1.8) +
            nums(4, 14, 24).flatMap { x -> arch(x, -58, 2, 10, "hi") } + rect(13, -86, 18, 11, "tw") + dome(22, -85, 10, 12, "l4") + line("M22 -96V-103", "l4") +
            rect(-26, -104, 18, 50, "tw") + line("M-26 -60H-8M-26 -66H-8M-26 -72H-8M-26 -78H-8M-26 -84H-8", "hs", 1.8) + arch(-17, -86, 3.4, 13, "hi") + rect(-28, -106, 22, 4, "tw") + rect(-22, -115, 10, 10, "tw") +
            rect(-20, -119, 6, 5, "tw") + shape("M-20 -118C-20 -126 -19 -129 -17 -129S-14 -126 -14 -118Z", gold) + circle(-17, -131, 2.4, gold) + line("M-14.5 -127L-12 -130", gold, 1.8) + arch(-17, -56, 3, 10)
    },
    "strasbourg_cathedral" to Landmark(w = 30, h = 152, color = "#B9786A") {
        rect(-27, -80, 54, 80, "tw") + nums(-27, -9, 9, 27).flatMap { x -> rect(x - 2, -84, 4, 84, "tw") + shape(pts(x - 2.6, -83, x, -92, x + 2.6, -83), "tw") } + line("M-27 -28H27M-27 -56H27M-27 -80H27", "hs", 1.4) +
            circle(0, -42, 8.5, "hi") + ring(0, -42, 5, "tw", 1) + line("M0 -51V-33M-9 -42H9M-6 -48L6 -36M6 -48L-6 -36", "tw", .9) + nums(-18, 18).flatMap { x -> nums(-3, 3).flatMap { a -> arch(x + a, -32, 1.8, 18, "hi") + arch(x + a, -60, 1.8, 15, "hi") } } +
            nums(-4, 4).flatMap { a -> arch(a, -60, 2, 14, "hi") } + arch(0, 0, 5.5, 21) + nums(-18, 18).flatMap { x -> arch(x, 0, 4, 16) } + rect(-25, -108, 14, 29, "tw") + nums(-21, -15).flatMap { x -> arch(x, -84, 1.7, 19, "hi") } +
            nums(-26, -10).flatMap { x -> rect(x - 1.5, -106, 3, 26, "tw") + shape(pts(x - 2, -105, x, -114, x + 2, -105), "tw") } +
            shape(pts(-25, -107, -21, -122, -18.8, -150, -17.2, -150, -15, -122, -11, -107), "tw") + line("M-23 -114H-13M-21.4 -121H-14.6M-20.4 -129H-15.6M-19.8 -137H-16.2", "hs", 1.2) + line("M-18 -150V-156", "tw", 1.2)
    },
    "monte_carlo_casino" to Landmark(w = 64, h = 86) {
        val copper = "#5F9E90"
        fun turret(x: Double) = rect(x - 8, -62, 16, 62, "tw") + arch(x, -44, 3, 13, "hi") + rect(x - 9.5, -64, 19, 3, "tw") + shape("M${x - 9} -63C${x - 8} -73 ${x - 4} -75 ${x - 2.5} -79H${x + 2.5}C${x + 4} -75 ${x + 8} -73 ${x + 9} -63Z", copper) +
            line("M$x -78V-87", copper, 1.6) + arch(x, 0, 2.8, 13)
        nums(-1, 1).flatMap { s -> rect(if (s < 0) -66 else 32, -30, 34, 30, "tw") + rect(if (s < 0) -68 else 30, -33, 38, 4, "tw") + nums(40, 49, 58).flatMap { x -> arch(s * x, -4, 3, 17, "hi") } } + rect(-18, -48, 36, 48, "tw") +
            shape("M-20 -47C-18 -62 -10 -66 0 -66S18 -62 20 -47Z", copper) + rect(-20, -50, 40, 4, "tw") + rect(-6, -63, 12, 14, "tw") + shape(pts(-8, -62, 0, -69, 8, -62), "tw") + circle(0, -56, 3.8, "hi") + line("M0 -56V-58.4M0 -56H1.8", "l5", .9) +
            turret(-26.0) + turret(26.0) + nums(-11, 0, 11).flatMap { x -> arch(x, -26, 3, 14, "hi") + arch(x, 0, 3.6, 16) } + line("M-34 -22H34M-20 -47H20M-66 -30H-34M34 -30H66", "hs", 1.4) + line("M-16 -21H16", copper, 3)
    },
    "elbphilharmonie" to Landmark(w = 48, h = 108) {
        val glass = shape("M-46 -40V-92Q-40 -84 -32 -88Q-26 -92 -20 -80Q-12 -70 -4 -82Q2 -90 8 -80Q16 -70 24 -88Q32 -102 46 -108V-40Z", "tw")
        rect(-46, -36, 92, 36, "#9A5647") + line("M-46 -34H46", "hs", 1.6) + nums(-39, -30, -21, -12, -3, 6, 15, 24, 33, 42).flatMap { x -> nums(-28, -18, -8).flatMap { y -> rect(x - 3, y, 3, 4.6, "hi", alpha = .7) } } + rect(-43, -41, 86, 6, "l5") + glass +
            List(5) { i -> -78.0 + i * 8 }.flatMapIndexed { i, y -> line("M-42 ${y}H42", "hi", 3, alpha = if (i == 0) 0 else .65, dash = if (i % 2 == 0) "4 3 9 5" else "7 4 3 5", round = false) } +
            line("M-46 -92Q-40 -84 -32 -88Q-26 -92 -20 -80Q-12 -70 -4 -82Q2 -90 8 -80Q16 -70 24 -88Q32 -102 46 -108", "hs", 1.8) + line("M32 -84h10M34 -92h8", "hi", 3, alpha = .65, dash = "4 2", round = false)
    },
    "frauenkirche" to Landmark(w = 40, h = 128) {
        shape(pts(-38, 0, -38, -44, -30, -52, 30, -52, 38, -44, 38, 0), "tw") + shape(pts(-14, -50, 0, -60, 14, -50), "tw") + line("M-38 -44H38M-14 -50L0 -60L14 -50", "hs", 1.5) +
            nums(-31, 31).flatMap { x -> rect(x - 6, -70, 12, 28, "tw") + arch(x, -54, 2, 11, "hi") + shape("M${x - 7} -69C${x - 6} -77 ${x - 2} -78 $x -86C${x + 2} -78 ${x + 6} -77 ${x + 7} -69Z", "tw") } +
            shape("M-27 -52C-27 -60 -23 -62 -22 -72C-21 -90 -13 -100 -6 -104H6C13 -100 21 -90 22 -72C23 -62 27 -60 27 -52Z", "tw") + line("M-22 -72H22M-11 -73C-11 -88 -7 -98 -4 -103M11 -73C11 -88 7 -98 4 -103M0 -73V-103", "hs", 1.1) +
            nums(-14, 0, 14).flatMap { x -> arch(x, -58, 2.2, 10, "hi") } + rect(-6, -115, 12, 12, "tw") + nums(-2.6, 2.6).flatMap { x -> arch(x, -105, 1.4, 8, "hi") } + dome(0, -114, 7, 9) + line("M0 -122V-131M-2.6 -127.5H2.6", gold, 1.4) +
            nums(-22, 0, 22).flatMap { x -> arch(x, -16, 4, 22, "hi") } + nums(-22, 0, 22).flatMap { x -> arch(x, 0, 3.6, 11) }
    },
    "jet_deau" to Landmark(w = 26, h = 152) {
        shape("M-2.2 0C-1.6 -60 -1 -110 0 -142C3 -156 14 -152 16 -138C20 -116 24 -70 30 -20C24 -30 20 -26 18 -14C12 -34 6 -60 3.4 -100C2.6 -60 2.4 -30 2.4 0Z", "#FFFFFF", alpha = .55) +
            line("M0 0C0 -60 .4 -110 1.4 -142", "#FFFFFF", 4) + line("M1.4 -142C5 -152 10 -146 11 -134M5 -128C9 -90 12 -60 17 -34M9 -136C14 -100 18 -70 24 -40", "#FFFFFF", 2, alpha = .75) +
            shape("M-70 2V-4H10V2Z", "l4") + rect(-58, -22, 7, 19, "#F7F4EC") + rect(-59.5, -24, 10, 3, "l4") + rect(-57, -29, 5, 6, "hi") + shape(pts(-59, -28, -54.5, -34, -50, -28), "#C9564E")
    },
    "chapel_bridge" to Landmark(h = 104, wide = true) {
        nums(14, 52, 90, 128, 166, 198, 288, 322, 354).flatMap { x -> line("M${x - 4} -14L${x - 6} 10M${x + 4} -14L${x + 6} 10", "l5", 2.4) } + rect(0, -26, 360, 13, "tw") +
            line(List(30) { i -> i * 12.0 + 4 }.joinToString("") { x -> "M$x -26V-14" }, "hs", 1, alpha = .7) + line("M0 -14H360", "hs", 1.6) + shape("M0 -25V-31L4 -39H356L360 -31V-25Z", "l4") + line("M0 -26H360", "#C9564E", 2.6, dash = "3 5", round = false) +
            at(244, 0, 1, shape(pts(-24, 8, -21, -66, 21, -66, 24, 8), "tw") + shape(pts(7, -66, 21, -66, 24, 8, 8, 8), "l5", alpha = .22) + rect(-23, -70, 46, 6, "tw") + shape(pts(-27, -69, 0, -108, 27, -69), "l4") + line("M0 -108V-116", "l4") + line("M-23 -64H23", "hs", 1.5) +
                nums(-13, 0, 13).flatMap { x -> rect(x - 1.8, -58, 3.6, 7, "hi") } + rect(-1.8, -40, 3.6, 7, "hi") + rect(-12, -46, 3, 6, "hi", alpha = .6))
    },
    "erasmus_bridge" to Landmark(h = 116, wide = true) {
        nums(66, 60, 54, 48, 42, 36, 30, 24, 18, 12, 6, 0).flatMapIndexed { i, a -> line("M${252 + a * .16} ${-60 - a * .78}L${24 + (66 - a) * 2.7} -18", "tw", if (i == 0) 1.4 else .9, alpha = .8) } + line("M262 -112L344 -18M260 -108L338 -18", "tw", 2) +
            shape(pts(232, 10, 246, -62, 256, -116, 264, -114, 258, -60, 246, 10), "tw") + shape(pts(222, 10, 244, -66, 252, -64, 232, 10), "tw") + line("M236 -34H248M232 -18H250", "hs", 1.4) + rect(0, -20, 360, 6, "tw") + line("M0 -20H360", "hs", 1.3) +
            rect(222, 2, 36, 12, "tw") + nums(20, 322, 350).flatMap { x -> rect(x - 4, -16, 8, 28, "tw") }
    },
    "bruges_belfry" to Landmark(w = 40, h = 156) {
        rect(-40, -32, 80, 32, "tw") + teeth(-40, -32, 80) + rect(-13, -82, 26, 82, "tw") + teeth(-13, -82, 26) + rect(-10.5, -110, 21, 30, "tw") + teeth(-10.5, -110, 21) + rect(-7, -146, 14, 38, "tw") + rect(-8, -148, 16, 3, "tw") + teeth(-8, -148, 16) +
            nums(-12.5, 12.5).flatMap { x -> rect(x - 2, -90, 4, 10, "tw") + shape(pts(x - 2.4, -89, x, -98, x + 2.4, -89), "tw") } + nums(-10, 10).flatMap { x -> rect(x - 1.7, -117, 3.4, 9, "tw") + shape(pts(x - 2, -116, x, -124, x + 2, -116), "tw") } +
            nums(-3, 3).flatMap { x -> arch(x, -114, 1.8, 26, "hi") } + circle(0, -99, 5, "hi") + line("M0 -99V-102.4M0 -99H2.4", "l5", 1) + nums(-5, 5).flatMap { x -> arch(x, -58, 2.4, 16, "hi") + arch(x, -36, 1.8, 10, "hi") } +
            line("M-13 -80H13M-10.5 -108H10.5M-13 -54H13M-40 -30H40M-40 -15H40", "hs", 1.4) + nums(-33, -24, 24, 33).flatMap { x -> rect(x - 1.6, -26, 3.2, 7, "hi") + rect(x - 1.6, -10, 3.2, 6, "hi", alpha = .6) } + arch(0, 0, 5, 16)
    },
    "bryggen" to Landmark(w = 66, h = 66) {
        listOf("#B5473A", "#D8A247", "#EFE5D0", "#A63F33", "#C9803A", "#B5473A").flatMapIndexed { i, c ->
            val x = -66.0 + i * 22
            shape(pts(x, 0, x, -42, x + 11, -64, x + 22, -42, x + 22, 0), c) + line("M${x - .5} -41.5L${x + 11} -64.5L${x + 22.5} -41.5", "l5", 2, roundJoin = true) + line("M$x 0V-42", "l5", 1, alpha = .5) +
                listOf(nums(5, -36), nums(11, -36), nums(17, -36), nums(5, -23), nums(11, -23), nums(17, -23)).flatMap { (a, y) -> rect(x + a - 1.8, y, 3.6, 6.5, if (i == 2) "l4" else "#FFF1CF") } +
                rect(x + 9, -50, 4, 6, if (i == 2) "l4" else "#FFF1CF") + rect(x + 3, -11, 6, 7, if (i == 2) "l4" else "#FFF1CF", alpha = .85) + rect(x + 12, -12, 6, 12, "l5")
        } + rect(-70, -1, 140, 5, "l5")
    },
    "finnieston_crane" to Landmark(w = 66, h = 108) {
        line("M-6 0L-3 -66M22 0L19 -66M-6 0L21 -22M22 0L-5 -22M-5 -22L20 -44M21 -22L-4 -44M-4 -44L19 -66M20 -44L-3 -66M-5 -22H21M-4 -44H20", "tw", 2.6) + rect(-12, -5, 40, 6, "tw") + rect(-8, -72, 32, 7, "tw") + rect(-4, -84, 24, 13, "tw") +
            rect(-68, -90, 108, 6, "tw") + line("M-68 -90L-48 -98L2 -108H22L40 -92", "tw", 2.6, roundJoin = true) + line("M-58 -87L-48 -98L-38 -87L-26 -102L-14 -87L-4 -106L8 -87L18 -108L28 -87L34 -98", "tw", 1.4, roundJoin = true) +
            rect(28, -88, 14, 15, "tw") + nums(0, 8, 16).flatMap { x -> rect(x - 2, -81, 4, 6, "hi") } + line("M-68 -87H40", "hs", 1.2) + line("M-52 -84V-46M-48 -84V-46", "tw", 1) + rect(-54, -47, 8, 5, "tw") + line("M-50 -42v4a3 3 0 1 1 -3 3", "tw", 1.6)
    },
    "liver_building" to Landmark(w = 44, h = 136) {
        fun tower(x: Double, k: Double) = at(x, 0, 1, rect(-12, -92, 24, 92, "tw") + rect(-13.5, -94, 27, 3, "tw") + circle(0, -80, 7, "hi") + ring(0, -80, 7, "hs", 1.2) + line("M0 -80V-84.5M0 -80H3.4", "l5", 1.2) + rect(-9, -106, 18, 13, "tw") + nums(-5, 0, 5).flatMap { a -> arch(a, -95, 1.4, 8, "hi") } +
            nums(-10, 10).flatMap { a -> rect(a - 1.8, -103, 3.6, 10, "tw") + dome(a, -102, 2.4, 4) } + rect(-6, -115, 12, 10, "tw") + dome(0, -114, 7, 9) + line("M-13 -92H13M-9 -106H9", "hs", 1.2) +
            flipped(0, -123, k, line("M0 0V-3", "#5F9E90", 1.6) + shape("M-5 -4C-3 -8 1 -8 3 -10L4 -14L8 -13L5.5 -11.5C6 -7 3 -3 -1 -3ZM-1 -6L-9 -13L-4 -5Z", "#5F9E90")))
        rect(-42, -60, 84, 60, "tw") + rect(-44, -63, 88, 4, "tw") + line("M-42 -60H42M-42 -16H42M-42 -45H42", "hs", 1.4) + tower(-24.0, -1.0) + tower(24.0, 1.0) +
            nums(-37, -30, -18, -11, -4, 4, 11, 18, 30, 37).flatMap { x -> nums(-55, -40, -28).flatMap { y -> rect(x - 1.6, y, 3.2, 7, "hi", alpha = if ((x + y).toInt() % 3 == 0) .4 else .85) } } + nums(-34, -22, -11, 0, 11, 22, 34).flatMap { x -> arch(x, 0, 3.2, 12) }
    },
    "gdansk_crane" to Landmark(w = 38, h = 96) {
        val brick = "#A4513F"
        nums(-1, 1).flatMap { s -> at(s * 27, 0, 1, shape("M-13 0V-44H13V0Z", brick) + shape(pts(-15, -43, 0, -60, 15, -43), "l5") + line("M-13 -43H13M-13 -24H13", "#E9C9A6", 1.2) + nums(-6, 6).flatMap { a -> arch(a, -30, 1.8, 7, "hi") + arch(a, -12, 1.8, 7, "hi") }) } +
            shape(pts(-15, 0, -15, -40, -17, -42, -17, -58, -19, -60, -19, -76, 19, -76, 19, -60, 17, -58, 17, -42, 15, -40, 15, 0), "#6B4A3A") + shape(pts(-22, -75, 0, -98, 22, -75), "l5") +
            line("M-19 -76H19M-19 -60H19M-17 -42H17", "#C49A74", 1.4) + line("M-11 -44V-57M-4 -44V-57M4 -44V-57M11 -44V-57M-12 -62V-74M12 -62V-74", "#C49A74", .9, alpha = .7) + rect(-5, -73, 10, 10, "l5") + rect(-3, -88, 6, 6, "hi") +
            line("M0 -68V-22", "l5", 1.3) + circle(0, -21, 2.4, "l5") + shape("M-10 0V-32A10 10 0 0 1 10 -32V0Z", "l5", alpha = .55) + nums(-13, 13).flatMap { x -> rect(x - 1.6, -72, 3.2, 6, "hi") }
    },
    "bratislava_castle" to Landmark(w = 66, h = 112, color = "#F7EFE1") {
        val roof = "#C0604B"
        fun tower(x: Double, h: Double) = rect(x - 7, -h, 14, h - 46, "tw") + shape(pts(x - 8.5, -h + 1, x - 3, -h - 9, x + 3, -h - 9, x + 8.5, -h + 1), roof) + line("M$x ${-h - 9}v-6", roof, 1.3) + rect(x - 1.5, -h + 6, 3, 5, "l4")
        shape("M-110 4C-82 -10 -66 -28 -52 -44L-44 -48H44L54 -42C68 -24 84 -10 114 4Z", "r3") + shape("M12 -48H44L54 -42C68 -24 84 -10 114 4H54C52 -16 34 -32 12 -48Z", "l3", alpha = .45) + shape(pts(-56, -36, -54, -48, 56, -48, 58, -36), "l4") + teeth(-54, -48, 110) +
            tower(-20.0, 94.0) + tower(24.0, 92.0) + shape(pts(-40, -77, -34, -88, 34, -88, 40, -77), roof) + rect(-38, -78, 76, 31, "tw") + tower(-38.0, 96.0) + tower(38.0, 90.0) +
            nums(-24, -16, -8, 0, 8, 16, 24).flatMap { x -> nums(-72, -61).flatMap { y -> rect(x - 1.5, y, 3, 5.5, "l4") } } + line("M-31 -65H31", "l1", 1) + arch(0, -47, 3, 7)
    },
    "dragon_statue" to Landmark(w = 36, h = 96) {
        val green = "#5E9A7C"
        val dark = "#3F7560"
        rect(-26, -10, 52, 10, "tw") + rect(-20, -30, 40, 21, "tw") + rect(-24, -35, 48, 6, "tw") + line("M-20 -29H20M-26 -10H26", "hs", 1.5) + rect(-12, -25, 24, 11, "hs", alpha = .5) +
            shape("M4 -58C10 -78 24 -92 40 -96C36 -90 38 -84 42 -78C36 -80 32 -76 33 -70C27 -72 23 -68 23 -62C18 -62 12 -58 8 -50Z", dark) + line("M6 -56C14 -74 26 -88 38 -94M8 -54C16 -68 26 -76 38 -79M9 -52C16 -62 24 -68 32 -70", green, 1.2) +
            line("M12 -40C26 -36 34 -44 30 -52C28 -56 22 -54 24 -49", green, 4.4) + shape("M-10 -35C-14 -42 -8 -48 -6 -54C-4 -62 -10 -66 -10 -74L0 -76C2 -68 10 -62 14 -52C18 -44 16 -38 14 -35Z", green) +
            shape("M-9 -36C-11 -44 -9 -50 -5 -55C-3 -60 -5 -66 -6 -72L-2 -73C0 -64 2 -60 1 -52C0 -44 -4 -42 -4 -36Z", "#A9CDB4") + shape("M-10 -73C-12 -76 -18 -76 -24 -73L-26 -76C-23 -80 -18 -82 -14 -84C-10 -88 -4 -88 0 -84C4 -80 3 -74 -1 -71Z", green) +
            shape("M-10 -73C-14 -72 -18 -70 -22 -69L-21 -72Z", dark) + shape(pts(-8, -85, -5, -94, -3, -85), dark) + shape(pts(-3, -85, 3, -93, 1, -83), dark) + circle(-9, -80, 1.4, "#FFE9B2") +
            shape("M-24 -72L-35 -76L-30 -71L-37 -68L-26 -69Z", "#E88B4A") + line("M-6 -56C-12 -54 -16 -50 -18 -45M-18 -45l-3 3M-18 -45l1 4M12 -40C6 -44 0 -42 -2 -36M-2 -36h-6", green, 3.6)
    },
    "st_marks_church" to Landmark(w = 48, h = 108) {
        val tile = "#A9493E"
        rect(-46, -76, 20, 76, "tw") + rect(-48, -78, 24, 4, "tw") + shape("M-48 -77C-46 -86 -41 -88 -40 -94H-32C-31 -88 -26 -86 -24 -77Z", "l4") + rect(-39.5, -100, 7, 7, "tw") + shape(pts(-41, -99, -36, -109, -31, -99), "l4") + arch(-36, -58, 3.2, 13, "hi") +
            circle(-36, -46, 3.6, "hi") + line("M-46 -40H-26M-46 -74H-26", "hs", 1.3) + rect(-26, -28, 72, 28, "tw") + shape(pts(-29, -27, -22, -62, 42, -62, 49, -27), tile) +
            line("M-27 -34H47M-24 -55H43", "#F3E6CF", 2.4, dash = "3 3", round = false) + line("M-26.5 -37H46M-23.5 -58H43", "#3F6E9E", 1.8, dash = "3 3", round = false) +
            listOf(-8.0, 24.0).flatMapIndexed { i, x -> val c = if (i == 0) listOf("#D64B45", "#F7F1E2", "#3F6E9E") else listOf("#F7F1E2", "#D64B45", "#D64B45")
                shape("M${x - 7.5} -53H${x + 7.5}V-44Q${x + 7} -39 $x -37Q${x - 7} -39 ${x - 7.5} -44Z", c[0]) + rect(x - 6, -51.5, 6, 5, c[1]) + rect(x, -46.5, 6, 5, c[1]) + rect(x - 6, -46.5, 6, 5, c[2]) } +
            nums(-14, 0, 24, 36).flatMap { x -> arch(x, -8, 2.4, 14, "hi") } + shape(pts(6, 0, 6, -21, 12, -27, 18, -21, 18, 0), "tw") + arch(12, 0, 3.6, 16) + line("M-26 -27H46", "hs", 1.4)
    },
    "byzantine_cathedral" to Landmark(w = 54, h = 126) {
        fun belfry(x: Double) = rect(x - 6.5, -62, 13, 62, "tw") + nums(-2.6, 2.6).flatMap { a -> arch(x + a, -47, 1.6, 11, "hi") } + rect(x - 8, -64, 16, 3, "tw") + dome(x, -63, 7.5, 11, "l4") + line("M$x -73v-9M${x - 2.4} -78h4.8", gold, 1.3)
        belfry(-44.0) + belfry(44.0) + rect(-40, -44, 80, 44, "tw") + nums(-26, 26).flatMap { x -> dome(x, -43, 14, 14, "l4") } + shape("M-20 -40V-50A20 17 0 0 1 20 -50V-40Z", "tw") + rect(-25, -80, 50, 22, "tw") + rect(-27, -82, 54, 3, "tw") +
            shape("M-26 -81C-26 -98 -14 -109 0 -111C14 -109 26 -98 26 -81Z", "l4") + line("M-13 -82C-12 -96 -6 -106 -2 -110M13 -82C12 -96 6 -106 2 -110M0 -82V-110", "hs", 1, alpha = .8) + rect(-3, -116, 6, 6, gold) + line("M0 -115V-128M-3.6 -123H3.6", gold, 1.6) +
            nums(-20, -12, -4, 4, 12, 20).flatMap { x -> arch(x, -64, 2, 12, "hi") } + line("M-25 -60H25M-40 -42H40M-40 -20H40", "hs", 1.4) + line("M-16 -26V-46A16 14 0 0 1 16 -46V-26", "hs", 1.5) + nums(-8, 0, 8).flatMap { x -> arch(x, -28, 2.4, 17, "hi") } +
            nums(-28, 28).flatMap { x -> arch(x, -25, 2.6, 12, "hi") + arch(x, 0, 4, 14) } + arch(0, 0, 6, 17) + nums(-44, 44).flatMap { x -> arch(x, 0, 2.6, 10) }
    },
    "palace_of_parliament" to Landmark(w = 78, h = 88) {
        listOf(nums(78, 30, 0), nums(60, 48, 30), nums(40, 64, 48), nums(24, 80, 64)).flatMap { (w, top, low) -> rect(-w, -top, w * 2, top, "tw") + rect(-w - 1.5, -top - 2, w * 2 + 3, 3.6, "tw") + line("M${-w} ${-top + 2.5}H$w", "hs", 1.4) +
            List((w / 4).toInt()) { i -> -w + 5 + i * (w * 2 - 10) / ((w / 4).toInt() - 1) }.flatMap { x -> arch(x, -low - 3, 1.5, 9, "hi") } } +
            nums(-70, -62, -54, -46, 46, 54, 62, 70).flatMap { x -> rect(x - 1.4, -26, 2.8, 6, "hi", alpha = .6) } + rect(-30, -34, 60, 34, "tw") + shape(pts(-32, -33, -30, -37, 30, -37, 32, -33), "tw") + line("M-32 -33H32", "hs", 1.5) +
            nums(-24, -16, -8, 0, 8, 16, 24).flatMap { x -> arch(x, -3, 2.6, 26) } + line("M0 -82V-98", "tw", 1.3) + shape(pts(0, -98, 11, -95, 0, -91), "#D9604C") + rect(-34, -3, 68, 3, "tw")
    },
    "opera_theatre" to Landmark(w = 60, h = 96) {
        fun statue(x: Double, y: Double) = shape("M${x - 2.4} ${y}L${x - 1.2} ${y - 9}L$x ${y - 10}L${x + 1.2} ${y - 9}L${x + 2.4} ${y}Z", gold) + circle(x, y - 11.5, 1.7, gold)
        shape("M-30 -56C-28 -76 -14 -82 0 -82S28 -76 30 -56Z", "l4") + line("M-15 -57C-14 -72 -8 -80 -4 -82M15 -57C14 -72 8 -80 4 -82", "hs", 1) + rect(-60, -38, 120, 38, "tw") + rect(-62, -41, 124, 4, "tw") +
            nums(-1, 1).flatMap { s -> shape(pts(s * 34, -40, s * 38, -50, s * 56, -50, s * 60, -40), "l4") } + rect(-34, -56, 68, 56, "tw") + shape(pts(-37, -55, 0, -73, 37, -55), "tw") + line("M-37 -55H37M-30 -57.5L0 -71L30 -57.5M-60 -38H-34M34 -38H60M-34 -22H34", "hs", 1.5) +
            circle(0, -62, 3.2, "hi") + nums(-20, 0, 20).flatMap { x -> arch(x, -24, 6.5, 25, "hi") + line("M$x -25V-46", "tw", 1.2) + arch(x, 0, 4.6, 16) } + nums(-30, -10, 10, 30).flatMap { x -> rect(x - 1.6, -52, 3.2, 29, "hs") } +
            nums(-52, -43, 43, 52).flatMap { x -> arch(x, -20, 2.6, 13, "hi") + arch(x, -2, 2.6, 12, "hi") } + statue(0.0, -72.0) + statue(-35.0, -55.0) + statue(35.0, -55.0)
    },
    "kul_sharif" to Landmark(w = 54, h = 142, color = "#F4F0E6") {
        val blue = "#3E8FB5"
        fun minaret(x: Double, h: Double) = shape(pts(x - 4, 0, x - 3, -h, x + 3, -h, x + 4, 0), "tw") + rect(x - 4.6, -h * .72, 9.2, 3, "tw") + rect(x - 4.6, -h - 1, 9.2, 3, "tw") + shape(pts(x - 3.8, -h, x, -h - 26, x + 3.8, -h), blue) +
            line("M$x ${-h - 25}v-6", gold, 1.4) + line("M${x - 4} ${-h * .72 + 4}h8M${x - 4} ${-h * .4}h8", "hs", 1.1) + arch(x, -h * .8, 1.2, 8, "l4")
        minaret(-32.0, 100.0) + minaret(32.0, 100.0) + shape("M-24 -62C-26 -80 -14 -92 0 -104C14 -92 26 -80 24 -62Z", blue) + line("M-12 -63C-13 -80 -6 -92 -1 -102M12 -63C13 -80 6 -92 1 -102", "#BFE0EA", 1.1) + line("M0 -103V-114", gold, 1.6) +
            shape(pts(-25, -60, -20, -74, -14, -62, -7, -78, 0, -64, 7, -78, 14, -62, 20, -74, 25, -60), "tw") + rect(-26, -62, 52, 24, "tw") + rect(-38, -40, 76, 40, "tw") + line("M-38 -40H38M-26 -60H26", "hs", 1.4) +
            nums(-18, -9, 0, 9, 18).flatMap { x -> shape("M${x - 2.4} -44V-52L$x -57L${x + 2.4} -52V-44Z", "l4") } + shape("M-15 0V-24Q-14 -36 0 -48Q14 -36 15 -24V0Z", blue) + shape("M-10 0V-21Q-9 -31 0 -40Q9 -31 10 -21V0Z", "tw") + shape("M-6 0V-16Q-5 -23 0 -28Q5 -23 6 -16V0Z", "l5") +
            nums(-29, -21, 21, 29).flatMap { x -> shape("M${x - 2.4} -8V-22L$x -28L${x + 2.4} -22V-8Z", "l4") } + minaret(-46.0, 84.0) + minaret(46.0, 84.0)
    },
    "anitkabir" to Landmark(w = 70, h = 66) {
        rect(-70, -5, 140, 6, "tw") + rect(-65, -9, 130, 5, "tw") + rect(-60, -13, 120, 5, "tw") + line("M-70 -5H70M-65 -9H65M-60 -13H60", "hs", 1.1) + rect(-47, -48, 94, 36, "l4") + rect(-9, -40, 18, 28, "hi", alpha = .75) + line("M-3 -40V-12M3 -40V-12", "l4", 1.2) +
            nums(-52, -37.2, -22.4, -7.5, 7.5, 22.4, 37.2, 52).flatMap { x -> rect(x - 3.6, -49, 7.2, 37, "tw") + line("M${x + 3} -48V-13", "l5", 1, alpha = .3) } + rect(-58, -56, 116, 9, "tw") + rect(-60, -58, 120, 3, "tw") + rect(-42, -68, 84, 11, "tw") +
            line("M-58 -48H58M-60 -56H60M-42 -67H42", "hs", 1.3) + line("M-38 -62H38", "hs", 3, dash = "3 4", round = false, alpha = .8) + nums(-66, 66).flatMap { x -> line("M$x -5V-16", "l5", 1.6) + circle(x, -18, 2.4, "hi") }
    },
    "alphabet_tower" to Landmark(w = 20, h = 156) {
        fun strand(phase: Double) = line(List(45) { i -> i / 44.0 }.joinToString("L", "M") { t -> "${15 * sin(phase + t * PI * 3.4)} ${-4 - t * 114}" }, "tw", 4, roundJoin = true)
        rect(-20, -5, 40, 6, "tw") + line("M-7 0V-120M7 0V-120M0 0V-120", "tw", 1.4) + line(List(12) { i -> -6 - i * 9.6 }.joinToString("") { y -> "M-7 ${y}L7 ${y - 9.6}M7 ${y}L-7 ${y - 9.6}" }, "tw", .9, alpha = .8) + strand(0.0) + strand(PI) +
            List(13) { i -> -14.0 - i * 8 }.flatMapIndexed { i, y -> circle(15 * sin((-y - 4) / 114 * PI * 3.4) * .6, y, 1.5, "hi") } + rect(-9, -122, 18, 4, "tw") + circle(0, -133, 13, "tw") + line("M-12 -137H12M-13 -132H13M-11.6 -127H11.6", "hi", 2, alpha = .8, dash = "3 2", round = false) +
            line("M-6 -144.5Q-9 -133 -6 -121.5M6 -144.5Q9 -133 6 -121.5", "hs", 1) + line("M0 -146V-158", "tw", 1.8)
    },
    "chorsu_bazaar" to Landmark(w = 66, h = 74) {
        val blue = "#3F9AA3"
        rect(-66, -20, 132, 20, "tw") + rect(-68, -23, 136, 4, "tw") + nums(-59, -47, -35, -23, 23, 35, 47, 59).flatMap { x -> shape("M${x - 3.6} -2V-11Q$x -18 ${x + 3.6} -11V-2Z", "hi") } +
            shape("M-60 -22C-56 -46 -32 -64 0 -66C32 -64 56 -46 60 -22Z", blue) + line("M-40 -23C-36 -46 -20 -60 -5 -65M-20 -23C-18 -46 -9 -60 -2 -66M0 -23V-66M20 -23C18 -46 9 -60 2 -66M40 -23C36 -46 20 -60 5 -65", "#CFEAE4", 1.5, alpha = .85) +
            line("M-52 -39Q0 -47 52 -39M-34 -55Q0 -61 34 -55", "#2B6F86", 2.6, dash = "4 4", round = false) + line("M-60 -23H60", "#E9D9A8", 3) + rect(-10, -72, 20, 8, "tw") + dome(0, -71, 10, 8, blue) + line("M0 -78V-85", gold, 1.6) +
            shape("M-13 0V-27H13V0Z", "tw") + shape("M-8 0V-13Q-7 -19 0 -24Q7 -19 8 -13V0Z", "l5")
    },
    "kalyan_minaret" to Landmark(w = 40, h = 148) {
        rect(-40, -26, 80, 26, "tw") + nums(-30, 30).flatMap { x -> shape("M${x - 5} 0V-11Q$x -20 ${x + 5} -11V0Z", "l5") } + line("M-40 -25H40", "hs", 1.3) + rect(-17, -10, 34, 10, "tw") + shape(pts(-14, -8, -9, -112, 9, -112, 14, -8), "tw") +
            listOf(nums(-22, 13.4), nums(-34, 12.8), nums(-46, 12.2), nums(-58, 11.6), nums(-70, 11), nums(-82, 10.5), nums(-94, 9.9)).flatMapIndexed { i, (y, w) ->
                line("M${-w} ${y}H$w", "hs", if (i % 2 == 0) 4.4 else 3, dash = if (i % 2 == 0) "2 2" else "3.4 1.4", round = false) + line("M${-w} ${y - 4}H$w", "hs", .8, alpha = .7) } + line("M-9 -103H9", "#3F9AA3", 3.4) +
            shape(pts(-9, -111, -13, -119, 13, -119, 9, -111), "tw") + rect(-11.5, -133, 23, 15, "tw") + nums(-7.6, -2.5, 2.5, 7.6).flatMap { x -> arch(x, -120, 1.7, 10, "hi") } + shape(pts(-11.5, -132, -15, -139, -15, -142, 15, -142, 15, -139, 11.5, -132), "tw") +
            line("M-13 -119H13M-13 -136H13", "hs", 1.6, dash = "2 1.6", round = false) + shape(pts(-7, -141, -2, -147, 2, -147, 7, -141), "tw") + line("M0 -147V-153", "tw", 1.4)
    },
    "kalta_minor" to Landmark(w = 44, h = 98) {
        val glaze = listOf("#3E9BA6", "#E9EEDD", "#2C6E8C", "#4FB0AE", "#E9EEDD", "#2F8296", "#4FB0AE", "#2C6E8C", "#E9EEDD", "#3E9BA6")
        fun w(h: Double) = 27 - h * .085
        rect(-46, -36, 30, 36, "tw") + teeth(-46, -36, 30) + shape("M-39 0V-15Q-33 -26 -27 -15V0Z", "l5") + line("M-44 -32H-18", "#3E9BA6", 2.6, dash = "3 3", round = false) + rect(16, -24, 30, 24, "tw") + teeth(16, -24, 30) + shape("M30 0V-9Q35 -17 40 -9V0Z", "l5") +
            shape(pts(-w(0.0), 0, -w(94.0), -94, w(94.0), -94, w(0.0), 0), "#3E9BA6") + rect(-28, -5, 56, 6, "tw") +
            glaze.flatMapIndexed { i, c -> val y = 8.0 + i * 8.6
                shape(pts(-w(y), -y, -w(y + 5.4), -y - 5.4, w(y + 5.4), -y - 5.4, w(y), -y), c) + if (i % 2 == 0) line("M${-w(y) + 2} ${-y - 2.7}H${w(y) - 2}", if (c == "#E9EEDD") "#2C6E8C" else "#E9EEDD", 1.8, dash = "2 3", round = false) else nothing } +
            shape(pts(3, 0, 8, -94, w(94.0), -94, w(0.0), 0), "l5", alpha = .14) + rect(-19.5, -96, 39, 3.4, "tw")
    },
    "yasawi_mausoleum" to Landmark(w = 60, h = 108) {
        val blue = "#3F9AA8"
        rect(18, -52, 40, 52, "tw") + rect(36, -66, 16, 15, "tw") + dome(44, -65, 9.5, 17, blue) + nums(40, 44, 48).flatMap { x -> line("M$x -66V-78", "#CFEAE4", .8, alpha = .8) } + line("M44 -81V-87", gold, 1.4) +
            rect(2, -82, 34, 32, "tw") + shape("M-1 -80C-2 -96 8 -106 19 -110C30 -106 40 -96 39 -80Z", blue) + line("M9 -81C9 -95 14 -104 18 -109M29 -81C29 -95 24 -104 20 -109M19 -81V-109", "#CFEAE4", 1) + line("M19 -109V-118", gold, 1.6) +
            line("M2 -76H36M36 -62H52", "#E9EEDD", 2.4, dash = "3 2", round = false) + rect(-44, -80, 48, 80, "tw") + nums(-50, 10).flatMap { x -> shape(pts(x - 8, 0, x - 6.5, -84, x + 6.5, -84, x + 8, 0), "tw") + rect(x - 7.5, -87, 15, 4, "tw") +
                line("M${x - 7} -60h14M${x - 7.4} -30h14.8", "hs", 1.2) } + shape("M-38 0V-46Q-37 -62 -20 -74Q-3 -62 -2 -46V0Z", "l5") + shape("M-31 0V-38Q-30 -48 -20 -56Q-10 -48 -9 -38V0Z", "hs", alpha = .55) + shape("M-25 0V-16Q-24 -22 -20 -26Q-16 -22 -15 -16V0Z", "hi") +
            line("M-42 -79H2", "hs", 1.5) + nums(26, 38, 50).flatMap { x -> shape("M${x - 3.4} -4V-20Q$x -28 ${x + 3.4} -20V-4Z", "l5") } + line("M20 -40H56", blue, 3, dash = "4 3", round = false)
    },
    "museum_of_islamic_art" to Landmark(w = 62, h = 86, color = "#F4E9D6") {
        fun block(w: Double, low: Double, top: Double) = rect(-w, -top, w * 2, top - low, "tw") + shape(pts(w * .3, -top, w, -top, w, -low, w * .3, -low), "l5", alpha = .16) + shape(pts(-w, -top, -w * .55, -top, -w, -low), "l5", alpha = .09)
        block(58.0, 0.0, 26.0) + block(43.0, 26.0, 42.0) + shape(pts(-43, -26, -58, -26, -43, -36), "tw") + shape(pts(43, -26, 58, -26, 43, -36), "tw") + block(30.0, 42.0, 58.0) + shape(pts(-30, -42, -43, -42, -30, -51), "tw") + shape(pts(30, -42, 43, -42, 30, -51), "tw") +
            block(17.0, 58.0, 86.0) + shape(pts(-17, -58, -30, -58, -17, -68), "tw") + shape(pts(17, -58, 30, -58, 17, -68), "tw") + arch(-7, -72, 3.4, 5, "l5") + arch(5, -72, 3.4, 5, "l5") + nums(-46, -34, -22).flatMap { x -> arch(x, 0, 3.4, 15, "l4") } +
            nums(-8, 0, 8).flatMap { x -> rect(x - 2.6, -36, 5.2, 34, "hi", alpha = .85) } + nums(30, 40, 50).flatMap { x -> rect(x - 1.6, -20, 3.2, 8, "l4") } + rect(-66, -4, 132, 6, "l4")
    },
    "kingdom_centre" to Landmark(w = 24, h = 164) {
        shape("M-22 0C-21 -60 -19 -120 -17 -164C-15 -140 -10 -118 0 -114C10 -118 15 -140 17 -164C19 -120 21 -60 22 0Z", "tw") + shape("M0 0V-114C10 -118 15 -140 17 -164C19 -120 21 -60 22 0Z", "l5", alpha = .16) +
            line("M-16 -164C-14 -138 -9 -120 0 -116C9 -120 14 -138 16 -164", "hs", 1.6) + rect(-16.4, -157, 32.8, 5, "tw") + line("M-15 -154.5H15", "hi", 2) + nums(-14, -7, 0, 7, 14).flatMap { x -> line("M$x -8V${if (x == 0.0) -106 else if (abs(x) < 10) -108 else -118}", "hi", 1.6, alpha = .55, dash = "3 6") } +
            rect(-36, -14, 72, 14, "tw") + line("M-32 -7H32", "hi", 3, alpha = .7, dash = "4 4")
    },
    "makkah_clock_tower" to Landmark(w = 60, h = 170) {
        fun side(x: Double, h: Double) = rect(x - 10, -h, 20, h, "tw") + shape(pts(x - 11, -h + 1, x - 6, -h - 7, x + 6, -h - 7, x + 11, -h + 1), "tw") + rect(x - 3, -h - 12, 6, 6, "tw") + nums(-5, 0, 5).flatMap { a -> line("M${x + a} -30V${-h + 6}", "hi", 1.8, alpha = .7, dash = "3 5") }
        fun minaret(x: Double) = shape(pts(x - 3, 0, x - 2.2, -58, x + 2.2, -58, x + 3, 0), "#F7F1E4") + line("M${x - 3.6} -30h7.2M${x - 3.4} -46h6.8", "#D9C7A4", 1.6) + shape(pts(x - 2.6, -57, x, -70, x + 2.6, -57), "#F7F1E4") + line("M$x -69v-5", gold, 1.2)
        side(-26.0, 84.0) + side(26.0, 84.0) + side(-46.0, 66.0) + side(46.0, 66.0) + rect(-17, -106, 34, 106, "tw") + nums(-10, -3.4, 3.4, 10).flatMap { x -> line("M$x -30V-100", "hi", 2, alpha = .7, dash = "3 5") } + rect(-18.5, -134, 37, 30, "tw") + rect(-20, -106, 40, 3.6, "tw") +
            rect(-20, -136, 40, 3.6, "tw") + rect(-12.5, -131.5, 25, 24, "#2F7D5B") + circle(0, -119.5, 10.5, "#F7F1E4") + line("M0 -119.5V-126.5M0 -119.5L4.6 -117", "#2F7D5B", 1.7) + shape(pts(-15, -135, -9, -146, 9, -146, 15, -135), "tw") + shape(pts(-7, -145, -1, -164, 1, -164, 7, -145), "tw") + line("M-15 -135H15M-9 -146H9", "hs", 1.3) +
            shape("M2.6 -173.4A4.6 4.6 0 1 0 2.6 -166A3.8 3.8 0 1 1 2.6 -173.4Z", gold) + rect(-60, -24, 120, 24, "#F7F1E4") + line("M-60 -23H60", "#D9C7A4", 1.6) + nums(-53, -42, -31, -20, 20, 31, 42, 53).flatMap { x -> arch(x, 0, 3.8, 15, "l4") } + shape("M-9 0V-26H9V0Z", "#F7F1E4") + arch(0, 0, 5.6, 20, "l4") + minaret(-13.0) + minaret(13.0)
    },
    "green_dome" to Landmark(w = 60, h = 140) {
        val green = "#3E8F62"
        fun minaret(x: Double, h: Double) = rect(x - 6, -h * .46, 12, h * .46, "tw") + rect(x - 8, -h * .46 - 2, 16, 4, "tw") + rect(x - 4.6, -h * .72, 9.2, h * .28, "tw") + rect(x - 6.4, -h * .72 - 2, 12.8, 3.6, "tw") + rect(x - 3.2, -h * .88, 6.4, h * .18, "tw") + rect(x - 4.4, -h * .88 - 1, 8.8, 2.6, "tw") +
            dome(x, -h * .88, 3.4, 7) + line("M$x ${-h * .92}V${-h}", gold, 1.6) + line("M${x - 7} ${-h * .46}h14M${x - 5.6} ${-h * .72}h11.2", "hs", 1.3) + arch(x, -h * .26, 1.8, 10, "hi") + arch(x, -h * .55, 1.5, 9, "hi")
        minaret(-50.0, 122.0) + rect(-58, -34, 116, 34, "tw") + teeth(-58, -34, 116) + rect(-20, -58, 40, 26, "tw") + nums(-12, -4, 4, 12).flatMap { x -> arch(x, -42, 2, 10, "hi") } + shape("M-22 -57C-23 -76 -12 -86 0 -92C12 -86 23 -76 22 -57Z", green) +
            line("M-11 -58C-12 -74 -6 -84 -1 -91M11 -58C12 -74 6 -84 1 -91M0 -58V-91", "#BFE0C8", 1, alpha = .7) + line("M0 -91V-103", gold, 1.8) + circle(0, -97, 1.8, gold) + line("M-21 -57H21", "#F3E6C4", 2.4) + rect(-40, -44, 14, 12, "tw") + dome(-33, -43, 7.6, 10, "l4") +
            minaret(48.0, 138.0) + nums(-50, -36, -22, 22, 36, 50).flatMap { x -> shape("M${x - 4.6} 0V-15A4.6 4.6 0 0 1 ${x + 4.6} -15V0Z", "l5") + line("M${x - 4.6} -15A4.6 4.6 0 0 1 ${x + 4.6} -15", "hi", 1.6) } + shape("M-9 0V-27H9V0Z", "tw") + arch(0, 0, 6, 22) + line("M-58 -27H58", "hs", 1.3)
    },
    "muttrah_fort" to Landmark(w = 70, h = 98, color = "#D8A874") {
        fun tower(x: Double, y: Double, w: Double, h: Double) = shape(pts(x - w - 1.6, y, x - w, y - h, x + w, y - h, x + w + 1.6, y), "tw") + shape(pts(x + w * .25, y - h, x + w, y - h, x + w + 1.6, y, x + w * .3, y), "l5", alpha = .16) + teeth(x - w, y - h, w * 2) +
            line("M${x - w} ${y - h + 4}H${x + w}", "hs", 1.3) + nums(-.45, .15).flatMap { k -> rect(x + w * k - 1.2, y - h + 11, 2.4, 6, "l5") }
        shape(pts(-86, 4, -74, -16, -64, -20, -56, -36, -42, -40, -30, -52, 14, -54, 26, -42, 44, -38, 56, -20, 70, -14, 86, 4), "r4") + shape(pts(14, -54, 26, -42, 44, -38, 56, -20, 70, -14, 86, 4, 34, 4, 28, -18, 12, -30), "l4", alpha = .5) +
            shape(pts(-50, -34, -44, -50, 40, -50, 48, -34), "tw") + teeth(-44, -50, 84) + tower(-6.0, -48.0, 15.0, 46.0) + tower(-46.0, -30.0, 11.0, 36.0) + tower(42.0, -30.0, 11.0, 34.0) + arch(20, -34, 3.4, 10) + line("M-6 -94V-108", "l5", 1.3) + shape(pts(-6, -108, 7, -105, -6, -101), "#C9564E")
    },
    "temple_of_hercules" to Landmark(w = 56, h = 104) {
        fun column(x: Double, h: Double) = rect(x - 6.4, -h, 12.8, h - 24, "tw") + rect(x - 8.4, -29, 16.8, 5, "tw") + line(nums(-3.4, 0, 3.4).joinToString("") { a -> "M${x + a} -31V${-h + 2}" }, "hs", 1) + line("M${x - 6.4} ${-h * .55}h12.8", "l5", .8, alpha = .4)
        shape("M-86 4C-70 -8 -62 -18 -46 -22H46C62 -18 74 -8 88 4Z", "r3") + rect(-50, -25, 100, 6, "tw") + line("M-50 -24H50", "hs", 1.4) + column(-18.0, 84.0) + column(12.0, 84.0) + shape(pts(-28, -83, -26, -90, 20, -90, 22, -83), "tw") + rect(-28, -101, 50, 12, "tw") +
            line("M-28 -93H22", "hs", 1.4) + shape(pts(-28, -100, -22, -105, -8, -102, 4, -106, 22, -100), "tw") + shape(pts(34, -24, 34, -47, 38, -51, 43, -46, 47, -48, 47, -24), "tw") + line("M37.6 -26V-46M42.6 -26V-44", "hs", 1) + rect(32, -29, 17, 5, "tw") +
            shape(pts(-46, -24, -46, -36, -41, -40, -34, -37, -34, -24), "tw") + shape(pts(-66, 0, -64, -8, -54, -10, -50, 0), "tw") + shape(pts(52, 0, 54, -7, 64, -6, 67, 0), "tw")
    },
    "luxor_temple" to Landmark(w = 72, h = 100) {
        fun pylon(k: Double) = flipped(0, 0, k, shape(pts(12, 0, 15, -66, 57, -66, 66, 0), "tw") + shape(pts(12, -65, 11, -72, 61, -72, 58, -65), "tw") + line("M14 -65H58", "hs", 1.6) + rect(24, -60, 4, 40, "l5", alpha = .5) + rect(42, -60, 4, 40, "l5", alpha = .5) +
            line("M20 -14H61M19.6 -24H22M31 -24H40M49 -24H58", "hs", 1.1) + line("M26 -20V-86", "l5", 1.4) + shape(pts(26, -86, 38, -83, 26, -79), "#C9564E"))
        fun king(x: Double) = rect(x - 7, -6, 14, 6, "l4") + shape("M${x - 6} -5V-17H${x - 5}V-27L${x - 3} -30H${x + 3}L${x + 5} -27V-17H${x + 6}V-5Z", "l4") + shape("M${x - 4} -29L${x - 3} -38Q$x -41 ${x + 3} -38L${x + 4} -29Z", "l4") + shape(pts(x - 1.8, -39, x - .9, -47, x + .9, -47, x + 1.8, -39), "l4") + line("M${x - 3} -8V-16M${x + 3} -8V-16M${x - 5} -18h10", "hs", 1)
        pylon(1.0) + pylon(-1.0) + rect(-14, -48, 28, 48, "tw") + rect(-15, -52, 30, 5, "tw") + line("M-14 -47H14", "hs", 1.5) + rect(-7, -38, 14, 38, "l5") + king(-20.0) + king(20.0) + rect(-49, -5, 14, 5, "l4") + shape(pts(-46, -4, -44.6, -92, -42, -100, -39.4, -92, -38, -4), "l4") + line("M-42 -10V-88", "hs", 1.6, dash = "3 3", round = false)
    },
    "osaka_castle" to Landmark(w = 60, h = 132) {
        val jade = "#4F917F"
        val white = "#F6F1E4"
        fun floor(y: Double, w: Double, h: Double, roof: Double) = rect(-w, -y - h, w * 2, h, white) + line("M${-w + 4} ${-y - h * .45}H${w - 4}", "l4", h * .42, dash = "3 4", round = false) +
            shape("M${-w - roof} ${-y - h + 1}Q${-w + 1} ${-y - h - 2} ${-w + 5} ${-y - h - 9}H${w - 5}Q${w - 1} ${-y - h - 2} ${w + roof} ${-y - h + 1}L${w + roof - 2} ${-y - h + 4}H${-w - roof + 2}Z", jade)
        fun gable(x: Double, y: Double, w: Double, h: Double) = shape("M${x - w} ${-y}Q${x - w * .4} ${-y - h * .3} $x ${-y - h}Q${x + w * .4} ${-y - h * .3} ${x + w} ${-y}Z", jade) + shape(pts(x - w * .5, -y, x, -y - h * .62, x + w * .5, -y), white) + circle(x, -y - h, 1.6, gold)
        shape("M-62 0Q-48 -14 -45 -34H45Q48 -14 62 0Z", "l4") + line("M-52 -10H52M-47 -22H47M-36 -34V-22M-14 -34V-22M10 -34V-22M32 -34V-22M-26 -22V-10M0 -22V-10M24 -22V-10M-44 -10V0M-12 -10V0M14 -10V0M42 -10V0", "l5", 1, alpha = .5) +
            floor(34.0, 38.0, 16.0, 9.0) + gable(-17.0, 52.0, 14.0, 13.0) + gable(17.0, 52.0, 14.0, 13.0) + floor(58.0, 29.0, 13.0, 8.0) + gable(0.0, 73.0, 16.0, 14.0) + floor(79.0, 21.0, 11.0, 7.0) + floor(98.0, 15.0, 12.0, 7.0) +
            shape("M-13 -118Q-5 -121 0 -131Q5 -121 13 -118Z", jade) + shape(pts(-6, -118, 0, -127, 6, -118), white) + nums(-1, 1).flatMap { s -> line("M${s * 9} -119q${s * 4} -3 ${s * 3} -8", gold, 2) } + line("M-13 -101H13", gold, 1.8)
    },
    "wild_goose_pagoda" to Landmark(w = 40, h = 138) {
        rect(-40, -14, 80, 14, "tw") + line("M-40 -13H40", "hs", 1.4) + line("M-34 -17H34", "tw", 3, dash = "1.6 4", round = false) +
            listOf(nums(14, 25, 21), nums(35, 22, 17), nums(52, 19.4, 15), nums(67, 17, 14), nums(81, 14.6, 12.5), nums(93.5, 12.4, 11.5), nums(105, 10.2, 10)).flatMap { (y, w, h) -> rect(-w, -y - h, w * 2, h + 1, "tw") + rect(-w - 2, -y - h - 1, w * 2 + 4, 3, "tw") +
                line("M${-w - 1} ${-y - h + 2}H${w + 1}", "hs", 1.3) + line(nums(-.62, .62).joinToString("") { k -> "M${w * k} ${-y - 1}V${-y - h + 4}" }, "hs", .9) + arch(0, -y - 1, w * .17 + .6, h * .62, "hi") } +
            shape(pts(-11, -115, 0, -125, 11, -115), "tw") + circle(0, -127, 3, "tw") + shape(pts(-2, -128, 0, -141, 2, -128), "tw") + arch(0, 0, 5, 11)
    },
    "canton_tower" to Landmark(w = 22, h = 188) {
        fun half(t: Double) = 6.2 + 16 * (t - .62) * (t - .62) / .384 // the waist is above the middle
        val steps = List(25) { i -> i / 24.0 }
        fun edge(k: Int) = line(steps.joinToString("L", "M") { t -> "${k * half(t)} ${-t * 146}" }, "tw", 2)
        // every tube is straight in space and turns half around on the way up
        fun tube(a: Double, turn: Int) = line(steps.joinToString("L", "M") { t -> "${half(t) * cos(a + turn * t * 1.7)} ${-t * 146}" }, "tw", 1.1, alpha = .9)
        edge(-1) + edge(1) + List(8) { i -> tube(i * PI / 4, 1) }.flatten() + List(4) { i -> tube(i * PI / 2 + .4, -1) }.flatten() + line("M0 0V-146", "tw", 5) +
            nums(.1, .28, .46, .8, .92).flatMap { t -> line("M${-half(t) + 1} ${-t * 146}H${half(t) - 1}", "hi", 2.6, alpha = .75, dash = "3 2", round = false) } + shape(pts(-9, -144, -8, -150, 8, -153, 9, -144), "tw") + shape(pts(-2.6, -150, -1.6, -168, 1.6, -168, 2.6, -150), "tw") + line("M0 -168V-188", "tw", 1.6) + rect(-28, -5, 56, 5, "tw")
    },
    "ping_an_tower" to Landmark(w = 24, h = 176) {
        shape(mirror(pts(18, 0, 16, 14, 14.5, 70, 12.5, 128, 8.5, 143, 1.4, 160, .8, 160, .7, 178)), "tw") + shape(pts(4, 0, 4, -128, 1, -158, 8.5, -143, 12.5, -128, 14.5, -70, 16, -14, 18, 0), "l5", alpha = .18) +
            line("M-11 -4L-8.4 -130L-1 -158M-4 -4V-130M4 -4V-130M11 -4L8.4 -130L1 -158", "hs", 1.3) + line("M-14 -40H14M-13.4 -74H13.4M-12.6 -108H12.6", "hs", 2) + nums(-7.4, 0, 7.4).flatMap { x -> line("M$x -20V-126", "hi", 2, alpha = .65, dash = "3 5") } + rect(-26, -14, 52, 14, "tw") + line("M-22 -7H22", "hi", 3, alpha = .7, dash = "4 4")
    },
    "panda" to Landmark(w = 48, h = 92, color = "#FBF7EC") {
        val black = "#33303A"
        val bamboo = "#5E9A5B"
        fun stalk(x: Double, h: Double) = line("M$x 0V${-h}", bamboo, 4, round = false) + line(List((h / 16).toInt()) { i -> -12 - i * 16.0 }.joinToString("") { y -> "M${x - 2.4} ${y}h4.8" }, "#3F7A48", 1.4) +
            nums(.55, .75, .95).flatMapIndexed { i, k -> val s = if (i % 2 == 0) 1 else -1
                shape("M$x ${-h * k}q${s * 8} -9 ${s * 17} -5q${s * -7} 6 ${s * -17} 5Z", bamboo) + shape("M$x ${-h * k}q${s * 9} 1 ${s * 14} 8q${s * -10} 0 ${s * -14} -8Z", "#4B8850") }
        stalk(-46.0, 104.0) + stalk(-37.0, 78.0) + stalk(46.0, 92.0) + circle(-19, -80, 8, black) + circle(19, -80, 8, black) + shape("M-30 -4C-36 -26 -28 -50 0 -50S36 -26 30 -4Q0 6 -30 -4Z", "tw") + shape("M-27 -34C-18 -50 18 -50 27 -34C20 -40 10 -42 0 -42S-20 -40 -27 -34Z", black) +
            circle(0, -64, 26, "tw", ry = 22) + turned(-10, -65, 28, circle(0, 0, 5.4, black, ry = 7.4)) + turned(10, -65, -28, circle(0, 0, 5.4, black, ry = 7.4)) + circle(-9, -66, 1.9, "#FFFFFF") + circle(9, -66, 1.9, "#FFFFFF") +
            shape("M-4 -57Q0 -59 4 -57Q2 -53 0 -53T-4 -57Z", black) + line("M0 -53V-50.5M0 -50.5Q-3 -47.5 -6 -49M0 -50.5Q3 -47.5 6 -49", black, 1.3) + line("M-25 -36Q-22 -20 -6 -25", black, 11) + line("M25 -36Q24 -18 8 -23", black, 11) +
            line("M-16 -14L20 -36", bamboo, 3.6) + shape("M20 -36q3 -10 12 -11q-1 9 -12 11ZM18 -35q10 -2 15 4q-9 4 -15 -4Z", bamboo) + circle(-22, -5, 11, black, ry = 9) + circle(22, -5, 11, black, ry = 9) + circle(-23, -4, 5, "#8C8792", ry = 4) + circle(23, -4, 5, "#8C8792", ry = 4)
    },
    "st_pauls_ruins" to Landmark(w = 60, h = 124) {
        val gaps = nums(-26, 0, 26)
        List(5) { i -> i * 4 }.flatMap { i -> rect(-62 + i * 2.4, -4 - i, 124 - i * 4.8, 5, "tw") + line("M${-62 + i * 2.4} ${-4 - i}H${62 - i * 2.4}", "hs", 1) } +
            shape("M-40 -20V-54H40V-20Z" + gaps.joinToString("") { x -> "M${x - 5.4} -20V-42A5.4 5.4 0 0 1 ${x + 5.4} -42V-20Z" }, "tw", evenOdd = true) + shape("M-40 -54V-80H40V-54Z" + gaps.joinToString("") { x -> "M${x - 4} -58V-70A4 4 0 0 1 ${x + 4} -70V-58Z" }, "tw", evenOdd = true) +
            shape("M-40 -80C-34 -84 -28 -90 -27 -98H27C28 -90 34 -84 40 -80Z", "tw") + rect(-17, -112, 34, 15, "tw") + shape(pts(-20, -111, 0, -124, 20, -111), "tw") + line("M0 -123V-133M-3.4 -129H3.4", "tw", 1.8) + arch(0, -84, 4, 11, "l4") + arch(0, -99, 3, 9, "l4") +
            line("M-42 -54H42M-42 -80H42M-27 -97H27M-20 -111H20", "hs", 2) + nums(-37, -33, -18, -12, 12, 18, 33, 37).flatMap { x -> line("M$x -22V-51M$x -57V-77", "hs", 1.6) } + nums(-14, 14).flatMap { x -> line("M$x -83V-95", "hs", 1.6) } +
            nums(-38, 38).flatMap { x -> shape(pts(x - 2.6, -80, x, -93, x + 2.6, -80), "tw") }
    },
    "golden_chedi" to Landmark(w = 46, h = 136, color = "#E2AE40") {
        fun parasol(x: Double) = line("M$x 0V-52", "l5", 1.4) + nums(-34, -42, -50).flatMapIndexed { i, y -> shape("M${x - 7 + i * 1.6} ${y}Q$x ${y - 9} ${x + 7 - i * 1.6} ${y}Z", "tw") } + circle(x, -57, 1.4, "tw")
        rect(-34, -9, 68, 9, "tw") + rect(-29, -18, 58, 10, "tw") + rect(-24, -28, 48, 11, "tw") + rect(-19, -37, 38, 10, "tw") + shape(mirror(pts(20, 36, 18, 44, 16, 45, 16, 50, 14, 51)), "tw") + shape("M-15 -50C-14 -60 -13 -70 -7 -78H7C13 -70 14 -60 15 -50Z", "tw") +
            rect(-6, -84, 12, 7, "tw") + shape(pts(-5.4, -84, -.6, -124, .6, -124, 5.4, -84), "tw") + shape("M-4.6 -122Q0 -129 4.6 -122Z", "tw") + line("M0 -124V-137", "tw", 1.6) +
            line("M-34 -9H34M-29 -18H29M-24 -28H24M-19 -37H19M-15 -50H15", "#FFF0BE", 1.5) + line("M-5 -88H5M-4.4 -93H4.4M-3.8 -98H3.8M-3 -103H3M-2.4 -108H2.4", "#A8742A", 1.1) + line("M-8 -54C-8 -63 -6 -70 -4 -76", "#FFF0BE", 2) + shape("M17 0V-37H19V-28H24V-18H29V-9H34V0Z", "#A8742A", alpha = .35) + parasol(-43.0) + parasol(43.0)
    },
    "monas" to Landmark(w = 40, h = 170) {
        rect(-46, -4, 92, 5, "tw") + rect(-12, -22, 24, 19, "tw") + shape("M-12 -14C-20 -18 -32 -24 -36 -34H36C32 -24 20 -18 12 -14Z", "tw") + rect(-38, -38, 76, 5, "tw") + line("M-38 -34H38", "hs", 1.4) + line("M-28 -28H28", "hi", 2.4, alpha = .7, dash = "3 5") +
            shape("M-12 -38C-6 -50 -5 -100 -4 -146H4C5 -100 6 -50 12 -38Z", "tw") + shape("M1 -38V-146H4C5 -100 6 -50 12 -38Z", "l5", alpha = .2) + line("M-1.4 -44V-142", "hs", 1.2) + shape(pts(-4, -145, -8, -151, 8, -151, 4, -145), "tw") +
            shape("M-6 -151C-8 -159 -2 -161 -1 -171C5 -167 8 -158 6 -151Z", "#F0A93C") + shape("M-2.6 -151C-3 -156 0 -158 1 -163C4 -159 4 -154 3 -151Z", "#FFE08A")
    },
    "buddha_stupa" to Landmark(w = 74, h = 116) {
        val flags = listOf("#4C86B8", "#F7F3EA", "#D0524A", "#5E9A5B", "#E8B548")
        fun string(k: Int) = List(11) { i -> (i + 1) / 12.0 }.flatMapIndexed { i, t -> val x = k * (4 + 72 * t)
            val y = -106 + 92 * t + 18 * sin(PI * t)
            rect(x - 2.2, y, 4.4, 5, flags[i % 5]) } + line("M${k * 4} -106Q${k * 34} -42 ${k * 76} -14", "l5", .8, alpha = .6)
        rect(-72, -9, 144, 9, "#EFE7D6") + rect(-60, -18, 120, 10, "#EFE7D6") + line("M-72 -8.5H72M-60 -17.5H60", "l4", 1.4, alpha = .6) + shape("M-48 -17C-50 -44 -28 -60 0 -60S50 -44 48 -17Z", "#FBF7EC") + shape("M14 -58C38 -54 50 -40 48 -17H30C34 -34 28 -48 14 -58Z", "l3", alpha = .28) +
            line("M-44 -34Q0 -20 44 -34", "#E2AE40", 2.6) + rect(-13, -76, 26, 18, "#E2AE40") + rect(-15, -78, 30, 3, "#C98F2E") + line("M-10 -70Q-6 -73 -2.6 -70M2.6 -70Q6 -73 10 -70", "#33303A", 1.3) + shape("M-10 -67Q-6 -70 -2.4 -67Q-6 -65 -10 -67ZM10 -67Q6 -70 2.4 -67Q6 -65 10 -67Z", "#FFFFFF") +
            circle(-6, -67, 1.4, "#2E6FA3") + circle(6, -67, 1.4, "#2E6FA3") + line("M0 -66.5q-1.6 2.6 .4 4q1.6 .4 1 -1.4", "#C0483E", 1.1) + shape(pts(-11, -78, -3, -102, 3, -102, 11, -78), "#E2AE40") + line("M-10 -82H10M-8.6 -86H8.6M-7.2 -90H7.2M-6 -94H6M-4.6 -98H4.6", "#A8742A", 1.1) +
            shape("M-8 -102Q0 -108 8 -102Z", "#C98F2E") + line("M0 -106V-116", "#E2AE40", 2) + string(-1) + string(1) + nums(-52, -36, -20, 20, 36, 52).flatMap { x -> arch(x, 0, 2.4, 6, "l4") }
    },
    "hawa_mahal" to Landmark(w = 62, h = 108, color = "#D77A68") {
        val cream = "#FBE6CF"
        fun bay(x: Double, y: Double, w: Double, h: Double) = rect(x - w, y - h, w * 2, h, "tw") + shape("M${x - w - .8} ${y - h}Q$x ${y - h - w * 1.7} ${x + w + .8} ${y - h}Z", "tw") + line("M${x - w - .8} ${y - h}H${x + w + .8}M${x - w} ${y - 1}H${x + w}", cream, 1.1) + line("M$x ${y - h - w * .8}v-3", cream, 1) +
            nums(-.5, .5).flatMap { k -> arch(x + w * k, y - 3, w * .32, h * .62, "l5") }
        rect(-60, -22, 120, 22, "tw") + nums(-50, -36, -22, 22, 36, 50).flatMap { x -> arch(x, 0, 4, 14) } + arch(0, 0, 6, 17) + line("M-60 -22H60", cream, 1.8) + nums(-52, -39, -26, -13, 0, 13, 26, 39, 52).flatMap { x -> bay(x, -22.0, 5.6, 15.0) } + rect(-60, -24, 120, 3, "tw") +
            rect(-54, -44, 108, 3, "tw") + nums(-45, -32, -19, -6.4, 6.4, 19, 32, 45).flatMap { x -> bay(x, -44.0, 5.6, 14.0) } + rect(-34, -64, 68, 3, "tw") + nums(-26, -13, 0, 13, 26).flatMap { x -> bay(x, -64.0, 5.4, 12.0) } + rect(-22, -82, 44, 3, "tw") + nums(-13, 0, 13).flatMap { x -> bay(x, -82.0, 5.0, 11.0) } +
            nums(0).flatMap { x -> bay(x, -100.0, 5.0, 7.0) } + line("M-54 -43H54M-34 -63H34M-22 -81H22", cream, 1.6)
    },
    "state_house" to Landmark(w = 60, h = 104, color = "#A9553F") {
        val white = "#F7F0E2"
        rect(-60, -40, 120, 40, "tw") + rect(-62, -43, 124, 4, white) + rect(-26, -58, 52, 17, "tw") + shape(pts(-28, -57, 0, -70, 28, -57), white) + rect(-14, -70, 28, 10, white) + shape("M-19 -69C-19 -86 -10 -94 0 -95C10 -94 19 -86 19 -69Z", gold) + rect(-20, -71, 40, 3, white) +
            line("M-9 -71C-9 -84 -5 -91 -2 -94M9 -71C9 -84 5 -91 2 -94M0 -71V-94", "#FFF0BE", 1) + rect(-3.4, -101, 6.8, 7, white) + dome(0, -100, 4, 5, gold) + line("M0 -104V-109", gold, 1.4) + rect(-28, -42, 56, 27, "l5", alpha = .35) +
            nums(-26, -18.6, -11.2, -3.7, 3.7, 11.2, 18.6, 26).flatMap { x -> rect(x - 1.6, -41, 3.2, 26, white) } + rect(-30, -16, 60, 3, white) + nums(-21, -10.5, 0, 10.5, 21).flatMap { x -> arch(x, 0, 3.6, 12) } + nums(-53, -43, 43, 53).flatMap { x -> arch(x, -22, 2.8, 13, "hi") + arch(x, -3, 2.8, 12, "hi") }
    },
    "space_needle" to Landmark(w = 26, h = 176) {
        shape("M-17 0C-10 -40 -5 -70 -5 -92C-5 -108 -8 -120 -13 -130H-9.6C-5 -120 -2.4 -108 -2.4 -92C-2.4 -70 -6 -40 -11.6 0Z", "tw") + shape("M17 0C10 -40 5 -70 5 -92C5 -108 8 -120 13 -130H9.6C5 -120 2.4 -108 2.4 -92C2.4 -70 6 -40 11.6 0Z", "tw") + rect(-2, -130, 4, 130, "tw") +
            line("M-12 -26H12M-8.4 -50H8.4M-6 -74H6M-5 -96H5M-7 -114H7", "tw", 1.8) + rect(-15, -32, 30, 7, "tw") + line("M-13 -28.5H13", "hi", 2, dash = "2 2", round = false) + shape(pts(-13, -129, -25, -135, -27, -138, 27, -138, 25, -135, 13, -129), "tw") + rect(-20, -145, 40, 8, "tw") +
            line("M-18 -141H18", "hi", 3.4, dash = "4 1.4", round = false) + shape("M-23 -144.5L-9 -151H9L23 -144.5Z", "tw") + rect(-6, -156, 12, 6, "tw") + shape(pts(-3, -155, -.8, -166, -.7, -178, .7, -178, .8, -166, 3, -155), "tw") + line("M-26 -137H26", "hs", 1.3) + rect(-26, -5, 52, 5, "tw")
    },
    "st_louis_cathedral" to Landmark(w = 40, h = 138, color = "#F6EFE0") {
        val slate = "#5A5F78"
        fun side(x: Double) = rect(x - 9, -66, 18, 66, "tw") + shape(pts(x - 10, -65, x - 6, -76, x + 6, -76, x + 10, -65), slate) + shape(pts(x - 5.4, -75, x, -106, x + 5.4, -75), slate) + line("M$x -105v-6", "tw", 1.2) + arch(x, -44, 2.8, 13, "l4") + arch(x, -20, 2.8, 13, "l4") + line("M${x - 9} -64h18M${x - 9} -37h18", "hs", 1.3)
        side(-29.0) + side(29.0) + rect(-20, -58, 40, 58, "tw") + shape(pts(-22, -57, 0, -74, 22, -57), "tw") + line("M-22 -57L0 -74L22 -57M-20 -34H20", "hs", 1.4) + rect(-9, -92, 18, 26, "tw") + circle(0, -82, 5.4, "hi") + line("M0 -82V-85.6M0 -82H2.6", "l5", 1) + rect(-10.5, -94, 21, 3, "tw") +
            rect(-7, -103, 14, 10, "tw") + nums(-3, 3).flatMap { x -> arch(x, -94, 1.4, 7, "l4") } + shape(pts(-8.4, -102, -4, -112, 0, -138, 4, -112, 8.4, -102), slate) + line("M0 -137V-146M-3 -142H3", gold, 1.4) + nums(-15, -5.4, 5.4, 15).flatMap { x -> line("M$x -2V-32M$x -36V-55", "hs", 1.4) } + arch(0, 0, 4.6, 17) + nums(-10, 10).flatMap { x -> arch(x, 0, 3, 12) } + nums(-10, 0, 10).flatMap { x -> arch(x, -39, 2.6, 12, "hi") }
    },
    "niagara_falls" to Landmark(h = 150, wide = true) {
        // seen from the boat: the horseshoe curves away in the middle, only flat woods behind it, the hotels and the Skylon Tower on the cliff beside it
        val white = "#F4FAFB"
        fun lip(x: Double) = 60 + 22 * sq((x - 118) / 126)
        fun wall(from: Int, to: Int, v: String) = List(9) { i -> from + (to - from) * i / 8.0 }.let { xs -> shape(xs.map { x -> listOf(x, -lip(x)) } + listOf(listOf(to.toDouble(), 12.0), listOf(from.toDouble(), 12.0)), v) }
        val edge = List(31) { i -> -4 + i * 8.2 }
        shape("M-4 -66Q8 -84 22 -78Q34 -88 48 -78Q62 -84 76 -75Q92 -80 106 -73Q122 -79 138 -73Q152 -80 168 -75Q184 -84 198 -78Q214 -88 228 -80L250 -84V-50H-4Z", "l2") +
            shape(edge.map { x -> listOf(x, -lip(x) - 5) } + edge.reversed().map { x -> listOf(x, -lip(x) + 4) }, "water") + wall(-4, 62, white) + wall(62, 176, "#D5E6EC") + wall(176, 242, white) +
            edge.flatMapIndexed { i, x -> line("M$x ${-lip(x) + 3}Q${x + (118 - x) * .03} ${-lip(x) * .5} ${x + (118 - x) * .07} ${if (i % 3 == 0) 4 else -10}", "water", if (i % 4 == 0) 2.2 else 1.1, alpha = if (i % 2 == 0) .5 else .28) } +
            at(-13, 0, 1, listOf(nums(265, 26, 14), nums(280, 40, 14), nums(312, 52, 17), nums(332, 34, 16), nums(350, 44, 16), nums(368, 30, 16)).flatMapIndexed { i, (x, h, w) -> rect(x - w / 2, -82 - h, w, h + 4, if (i % 2 == 0) "l3" else "l4") +
                nums(-3.6, 1).flatMap { d -> List(((h - 8) / 8).toInt()) { j -> rect(x + d, -76 - h + j * 8, 2.8, 4, "hi", alpha = if ((i + j) % 3 == 0) .35 else .85) }.flatten() } } +
            shape(pts(293, -80, 294.6, -134, 297.4, -134, 299, -80), "tw") + shape(pts(289, -134, 286, -139, 286, -143, 290, -146, 302, -146, 306, -143, 306, -139, 303, -134), "tw") + line("M287 -140.6H305", "hi", 2, dash = "2 1.6", round = false) + line("M296 -146V-160", "tw", 1.6)) +
            shape("M230 12L236 -34L232 -58L242 -82H364V12Z", "l4") + shape("M242 -82L252 -60L248 -30L256 12H230L236 -34L232 -58Z", "l5", alpha = .35) + line("M262 -62H300M322 -56H352M268 -38H318M276 -14H340", "l5", 1.6, alpha = .4) + shape("M240 -81Q250 -90 262 -84Q274 -91 286 -84Q300 -91 314 -84Q330 -91 344 -84L364 -86V-79H240Z", "l5") +
            nums(62, 88, 116, 144, 172).flatMapIndexed { i, x -> circle(x, -8 - i % 2 * 8, 24, "#FFFFFF", alpha = .3) } + nums(6, 34, 62, 92, 122, 152, 182, 210, 234).flatMapIndexed { i, x -> circle(x, 6 - i % 3 * 4, 14 + i % 4 * 2, "#FFFFFF", alpha = .5) }
    },
    "chateau_hotel" to Landmark(w = 66, h = 140) {
        fun roof(x: Double, w: Double, y: Double, h: Double) = shape(pts(x - w, -y, x - w * .55, -y - h, x + w * .55, -y - h, x + w, -y), "l4")
        fun turret(x: Double, h: Double, r: Double) = rect(x - r, -h, r * 2, h, "tw") + shape(pts(x - r - 2, -h + 1, x, -h - r * 3, x + r + 2, -h + 1), "l4") + line("M$x ${-h - r * 3}v-4", "l4", 1.2) + rect(x - 1.3, -h + 7, 2.6, 6, "hi")
        fun dormer(x: Double, y: Double) = rect(x - 2.6, -y - 6, 5.2, 7, "tw") + shape(pts(x - 4, -y - 5.4, x, -y - 12, x + 4, -y - 5.4), "tw") + rect(x - 1.1, -y - 4.4, 2.2, 4, "hi")
        nums(-1, 1).flatMap { s -> rect(if (s < 0) -62 else 18, -44, 44, 44, "tw") + roof(s * 40, 26.0, 44.0, 22.0) + nums(28, 40, 52).flatMap { x -> dormer(s * x, 46.0) } } + turret(-62.0, 54.0, 6.0) + turret(62.0, 54.0, 6.0) + rect(-20, -92, 40, 92, "tw") + roof(0.0, 24.0, 91.0, 36.0) +
            turret(-20.0, 86.0, 5.4) + turret(20.0, 86.0, 5.4) + nums(-9, 0, 9).flatMap { x -> dormer(x, 93.0) } + line("M-12 -127H12", "l4", 2.6) + line("M0 -127V-142", "tw", 1.3) + shape(pts(0, -142, 11, -139, 0, -135), "#D9604C") + line("M-20 -90H20M-20 -46H20M-62 -43H-20M20 -43H62M-62 -16H62", "hs", 1.4) +
            nums(-12, -4, 4, 12).flatMap { x -> nums(-82, -69, -56, -38, -27).flatMap { y -> rect(x - 1.4, y, 2.8, 6, "hi", alpha = if ((x + y).toInt() % 3 == 0) .4 else .85) } } + nums(-52, -43, -34, 34, 43, 52).flatMap { x -> nums(-37, -26).flatMap { y -> rect(x - 1.4, y, 2.8, 6, "hi", alpha = .8) } } +
            nums(-50, -36, 36, 50).flatMap { x -> arch(x, 0, 3.4, 11) } + arch(0, 0, 6, 17)
    },
    "machu_picchu" to Landmark(w = 92, h = 156) {
        fun hut(x: Double, y: Double, k: Double) = at(x, y, k, shape(pts(-9, 0, -8, -11, 0, -21, 8, -11, 9, 0), "tw") + shape(pts(8, -11, 22, -10, 22, 0, 9, 0), "l4") + rect(-1.8, -7, 3.6, 7, "l5") + line("M-7 -5H-3M3 -5H7M-5 -11H5", "hs", .9))
        shape("M-128 4C-112 -26 -92 -44 -72 -58C-58 -66 -50 -60 -40 -52L-22 -50C-10 -86 2 -126 18 -148C24 -157 32 -156 38 -146C52 -118 62 -70 88 -34C100 -18 118 -6 132 4Z", "l2") + shape("M26 -154C34 -156 38 -148 38 -146C52 -118 62 -70 88 -34C100 -18 118 -6 132 4H62C68 -30 44 -56 46 -84C46 -110 34 -128 26 -154Z", "l3", alpha = .6) +
            line("M20 -146C14 -124 6 -106 0 -78M30 -150C28 -120 24 -104 30 -78", "l3", 1.4, alpha = .6) + shape("M-124 4C-104 -20 -84 -40 -58 -48H34C60 -44 84 -20 110 4Z", "l3") +
            nums(0, 1, 2, 3).flatMap { i -> val y = -8 - i * 10
                shape(pts(-96 + i * 15, y + 9, -94 + i * 15, y, 82 - i * 15, y, 84 - i * 15, y + 9), if (i % 2.0 == 0.0) "l4" else "l3") + line("M${-94 + i * 15} ${y}H${82 - i * 15}", "hs", 2) } + hut(-46.0, -48.0, .8) + hut(-20.0, -48.0, 1.0) + hut(10.0, -48.0, .84) + hut(-34.0, -28.0, .9) + hut(20.0, -28.0, .8) + hut(-58.0, -8.0, .9) + hut(-4.0, -18.0, .8) + hut(38.0, -8.0, .9)
    },
    "flinders_street_station" to Landmark(w = 70, h = 102, color = "#D39A4B") {
        val copper = "#5F9E90"
        val cream = "#FBEBC8"
        rect(-68, -40, 136, 40, "tw") + line("M-68 -39H68M-68 -20H-24M24 -20H68", cream, 1.8) + nums(-61, -52, -43, -34, 34, 43, 52, 61).flatMap { x -> arch(x, -23, 2.8, 12, "hi") + arch(x, 0, 3.2, 14) } + nums(-60, 60).flatMap { x -> rect(x - 7, -54, 14, 16, "tw") + arch(x, -42, 2.6, 9, "hi") + dome(x, -53, 8, 10, copper) + line("M$x -62v-6", copper, 1.4) } +
            rect(-29, -58, 58, 58, "tw") + nums(-26, 26).flatMap { x -> rect(x - 5.6, -64, 11.2, 64, "tw") + rect(x - 7, -66, 14, 3, cream) + dome(x, -65, 5.6, 8, copper) + line("M${x - 5} -46h10M${x - 5} -26h10", cream, 1.2) } + rect(-18, -72, 36, 15, "tw") + nums(-12, -4, 4, 12).flatMap { x -> arch(x, -60, 2, 9, "hi") } + rect(-20, -74, 40, 3, cream) +
            shape("M-19 -73C-19 -88 -10 -95 0 -96C10 -95 19 -88 19 -73Z", copper) + line("M-9 -74C-9 -86 -5 -92 -2 -95M9 -74C9 -86 5 -92 2 -95", cream, 1, alpha = .7) + rect(-3, -102, 6, 7, copper) + line("M0 -101V-109", copper, 1.6) + shape("M-19 -14V-30A19 19 0 0 1 19 -30V-14Z", "hi") +
            line("M0 -14V-49M-9 -14V-47M9 -14V-47M-19 -30H19", "tw", 1.6) + line("M-19 -14V-30A19 19 0 0 1 19 -30V-14", cream, 2.2) + rect(-21, -14, 42, 14, "l5") + nums(-15, -9, -3, 3, 9, 15).flatMap { x -> circle(x, -9.5, 2.2, "hi") } + rect(-24, -3, 48, 3, "tw")
    },
    "sanctuary_of_truth" to Landmark(w = 64, h = 144) {
        fun spire(x: Double, y: Double, k: Double) = at(x, y, k, shape("M-9 0C-8 -14 -5 -22 -3 -34L-.7 -58H.7L3 -34C5 -22 8 -14 9 0Z", "tw") + line("M-6.6 -10H6.6M-5 -18H5M-3.8 -26H3.8M-2.6 -36H2.6", "hs", 1.2))
        fun gable(x: Double, y: Double, w: Double, h: Double) = shape("M${x - w} ${y}Q${x - w * .36} ${y - h * .3} $x ${y - h}Q${x + w * .36} ${y - h * .3} ${x + w} ${y}L${x + w + 3} ${y - 6}L${x + w + 1} ${y + 3}H${x - w - 1}L${x - w - 3} ${y - 6}Z", "tw") + line("M${x - w * .78} ${y - 1}Q${x - w * .3} ${y - h * .3} $x ${y - h * .82}Q${x + w * .3} ${y - h * .3} ${x + w * .78} ${y - 1}", "hs", 1.4) + line("M$x ${y - h}q-2 -6 1 -11", "tw", 2)
        spire(-44.0, -50.0, .82) + spire(44.0, -50.0, .82) + spire(-22.0, -68.0, .9) + spire(22.0, -68.0, .9) + spire(0.0, -84.0, 1.05) + rect(-54, -28, 108, 28, "tw") + rect(-30, -52, 60, 26, "tw") + gable(-42.0, -28.0, 20.0, 26.0) + gable(42.0, -28.0, 20.0, 26.0) + gable(0.0, -66.0, 20.0, 28.0) + gable(0.0, -50.0, 28.0, 26.0) + gable(0.0, -32.0, 36.0, 26.0) +
            rect(-64, -5, 128, 6, "tw") + line("M-64 -4H64M-54 -27H54", "hs", 1.3) + nums(-50, -42, -34, 34, 42, 50).flatMap { x -> shape("M${x - 2.4} -5V-18L$x -24L${x + 2.4} -18V-5Z", "hi") } + nums(-17, 17).flatMap { x -> shape("M${x - 3} -5V-19L$x -26L${x + 3} -19V-5Z", "hi") } + shape("M-7 -5V-22L0 -31L7 -22V-5Z", "l5") + circle(0, -40, 2.2, "hi") + circle(0, -58, 2, "hi")
    },
    "dragon_bridge" to Landmark(h = 96, wide = true) {
        val dragon = "#E6A93C"
        val dark = "#B9782A"
        // the steel dragon flies in waves through the deck, its head at the right end
        val body = List(67) { i -> 62 + i * 2.9 }.map { x -> listOf(x, 24 + 40 * abs(sin((x - 62) / 191.4 * PI * 3)) * (if (x in 125.8..189.6) 1.36 else 1.0)) }
        nums(78, 94, 110, 138, 148, 158, 168, 178, 204, 220, 236).flatMap { x -> val y = body.minBy { abs(it[0] - x) }[1]
            line("M$x -20V${-y}", dark, 1.2) } + line(body.joinToString("L", "M") { (x, y) -> "$x ${-y}" }, dragon, 9, roundJoin = true) + line(body.joinToString("L", "M") { (x, y) -> "$x ${-y}" }, dark, 5, dash = "1.4 5", round = false, alpha = .75) +
            shape("M62 -28C50 -30 44 -40 40 -52C50 -48 56 -46 66 -32Z", dragon) + rect(0, -20, 360, 7, "tw") + line("M0 -20H360", "hs", 1.3) + nums(62, 126, 190, 254, 340).flatMap { x -> shape(pts(x - 9, -14, x + 9, -14, x + 6, 12, x - 6, 12), "tw") } +
            at(-49, 0, 1, shape("M296 -26C300 -44 306 -56 318 -60L314 -72L326 -63L330 -75L336 -61C344 -58 350 -52 356 -46L350 -42L354 -38L338 -37C330 -36 322 -34 312 -22Z", dragon) + circle(331, -52, 2.4, "#FFFFFF") + circle(331.6, -52, 1.2, "#33303A") + shape("M306 -46L296 -58L311 -55L306 -68L319 -60Z", dark) +
            line("M340 -40Q346 -43 352 -41M352 -47q6 -5 4 -11", dark, 1.5))
    },
    "covered_bridge" to Landmark(w = 72, h = 70, color = "#C4695A") {
        fun roof(x: Double, w: Double, y: Double, h: Double) = shape("M${x - w - 5} ${-y - 3}Q${x - w + 2} ${-y - 3} ${x - w + 6} ${-y - h}H${x + w - 6}Q${x + w - 2} ${-y - 3} ${x + w + 5} ${-y - 3}L${x + w + 2} ${-y + 1}H${x - w - 2}Z", "l5") + line("M${x - w + 5} ${-y - h}H${x + w - 5}", "hs", 2.4) +
            line(List((w / 4).toInt()) { i -> x - w + 9 + i * 7.4 }.filter { it < x + w - 6 }.joinToString("") { a -> "M$a ${-y - h + 2}V${-y - 1}" }, "hs", .8, alpha = .5)
        shape("M-78 6V-20Q0 -34 78 -20V6H54V-4A14 13 0 0 0 26 -4V6H16V-6A16 13 0 0 0 -16 -6V6H-26V-4A14 13 0 0 0 -54 -4V6Z", "tw") + line("M-78 -19Q0 -33 78 -19", "hs", 1.8) + rect(-70, -40, 32, 20, "tw") + rect(38, -40, 32, 20, "tw") + rect(-34, -50, 68, 24, "#8E4A3C") +
            rect(-36, -30, 72, 4, "tw") + nums(-34, -20.4, -6.8, 6.8, 20.4, 34).flatMap { x -> rect(x - 1.5, -50, 3, 22, "tw") } + nums(-27, -13.6, 0, 13.6, 27).flatMap { x -> rect(x - 4, -45, 8, 12, "hi", alpha = .85) } + nums(-54, 54).flatMap { x -> arch(x, -20, 4.6, 14, "l5") } + roof(-54.0, 18.0, 39.0, 11.0) + roof(54.0, 18.0, 39.0, 11.0) + roof(0.0, 40.0, 50.0, 14.0) +
            nums(-30, -10, 10, 30).flatMap { x -> line("M$x -49v4", "l5", 1) + circle(x, -42, 3.4, "#E8584A", ry = 3.8) + line("M${x - 1.6} -38.4h3.2", gold, 1.2) }
    },
    "eagle_statue" to Landmark(w = 60, h = 118, color = "#A65B3A") {
        val pale = "#F4EAD8"
        val wing = shape("M-6 -56C-18 -62 -30 -76 -40 -96C-46 -100 -52 -104 -60 -106C-60 -96 -58 -88 -53 -80C-54 -72 -50 -64 -44 -60C-42 -52 -36 -46 -29 -44C-24 -38 -14 -36 -5 -38Z", "tw") + line("M-56 -98C-48 -80 -34 -62 -12 -50M-52 -80C-42 -66 -30 -56 -12 -46M-43 -60C-34 -52 -24 -46 -12 -42", "#7C3F28", 1.6)
        shape(pts(-40, 0, -34, -10, 34, -10, 40, 0), "l4") + shape(pts(-24, -10, -19, -20, 19, -20, 24, -10), "l4") + line("M-34 -10H34M-19 -20H19", "hs", 1.4) + wing + flipped(0, 0, -1, wing) + shape("M-7 -30L-13 -18H-4L0 -24L4 -18H13L7 -30Z", "#7C3F28") +
            shape("M-10 -62C-12 -46 -10 -34 0 -26C10 -34 12 -46 10 -62C8 -70 -8 -70 -10 -62Z", "tw") + line("M-5 -50q2.5 3 5 0q2.5 3 5 0M-5 -42q2.5 3 5 0q2.5 3 5 0", "#7C3F28", 1.2) + shape("M-9 -62C-10 -74 -6 -82 2 -82C9 -82 11 -76 10 -71L8 -62Q0 -57 -9 -62Z", pale) + shape("M9 -78C15 -78 18 -74 17 -68C14 -71 11 -71 8 -71Z", "#E9A93A") + circle(5, -75.6, 1.5, "#33303A") +
            nums(-6, 6).flatMap { x -> line("M$x -25V-20M${x - 3} -19h6", "#E9A93A", 2.2) }
    },
    "goa_church" to Landmark(w = 60, h = 128, color = "#FAF5EA") {
        val trim = "#5C8FB0"
        fun stairs(y: Double, w: Double, k: Int) = shape(pts(-w, y, -w, y - 12, w, y - 12, w, y), "tw") + line("M${-w} ${y - 11.4}H$w", trim, 1.6) + line("M${-w * k} ${y - 1}L${w * k * .2} ${y - 11}", trim, 1.8) + line("M${-w} ${y - 14}H$w", "tw", 3, dash = "1.4 2.4", round = false)
        stairs(0.0, 58.0, 1) + stairs(-12.0, 48.0, -1) + stairs(-24.0, 40.0, 1) + rect(-34, -78, 68, 43, "tw") + nums(-26, 26).flatMap { x -> rect(x - 8, -92, 16, 58, "tw") + shape(pts(x - 9, -91, x, -101, x + 9, -91), "#C4614A") + line("M$x -101v-5", trim, 1.2) + arch(x, -64, 2.8, 12, "l4") + arch(x, -42, 2.8, 12, "l4") + line("M${x - 8} -90h16M${x - 8} -57h16", trim, 1.4) } +
            shape("M-17 -76V-90C-12 -92 -10 -98 -9 -108H9C10 -98 12 -92 17 -90V-76Z", "tw") + shape(pts(-11, -107, 0, -116, 11, -107), "tw") + line("M-17 -90C-12 -92 -10 -98 -9 -108H9C10 -98 12 -92 17 -90M-11 -107L0 -116L11 -107M-34 -57H34", trim, 1.4) + line("M0 -116V-126M-3 -122H3", trim, 1.6) + arch(0, -92, 4.6, 14, "l4") + shape("M-3 -94Q-2 -101 0 -101T3 -94Z", gold) +
            nums(-10, 0, 10).flatMap { x -> arch(x, -62, 2.6, 13, "l4") } + arch(0, -36, 4.6, 17, "l5")
    },
    "el_mina_mosque" to Landmark(w = 60, h = 146, color = "#F8F2E5") {
        fun minaret(x: Double) = rect(x - 6, -62, 12, 62, "tw") + rect(x - 8, -65, 16, 4, "tw") + rect(x - 4.8, -98, 9.6, 34, "tw") + rect(x - 6.8, -101, 13.6, 4, "tw") + rect(x - 3.4, -118, 6.8, 18, "tw") + rect(x - 5, -120, 10, 3, "tw") + onion(x, -119, 4) + line("M$x -129V-144", gold, 1.5) +
            line("M${x - 7} -61h14M${x - 6} -97h12", "hs", 1.5) + arch(x, -40, 2, 13, "l4") + arch(x, -76, 1.8, 12, "l4") + arch(x, -103, 1.3, 9, "l4")
        minaret(-44.0) + minaret(44.0) + rect(-58, -32, 116, 32, "tw") + teeth(-58, -32, 116) + rect(-24, -48, 48, 18, "tw") + shape("M-23 -47C-25 -66 -12 -76 0 -84C12 -76 25 -66 23 -47Z", "tw") + line("M-12 -48C-13 -64 -6 -74 -1 -83M12 -48C13 -64 6 -74 1 -83M0 -48V-83M-23 -47H23", "hs", 1.3) + line("M0 -83V-93", gold, 1.6) +
            nums(-16, -8, 0, 8, 16).flatMap { x -> arch(x, -35, 1.8, 8, "l4") } + nums(-31, 31).flatMap { x -> dome(x, -35, 6.6, 10) + line("M$x -44v-5", gold, 1.2) } + nums(-52, -31, -20, 20, 31, 52).flatMap { x -> arch(x, -3, 3, 17, "l4") } + shape("M-10 0V-28H10V0Z", "tw") + shape("M-6 0V-14Q-5 -20 0 -24Q5 -20 6 -14V0Z", "l5") + line("M-58 -26H58", "hs", 1.2)
    },
    "mykonos_windmills" to Landmark(w = 76, h = 90, color = "#FBF7EE") {
        fun mill(x: Double, k: Double, turn: Double) = at(x, 0, k, shape(pts(-16, 0, -14, -44, 14, -44, 16, 0), "tw") + shape(pts(4, 0, 5, -44, 14, -44, 16, 0), "l3", alpha = .3) + shape(pts(-17, -43, 0, -66, 17, -43), "#A9835C") + line("M-13 -47L-1 -63M-5 -45L0 -64M5 -45L0 -64M13 -47L1 -63", "#7F5F42", 1) + arch(-6, 0, 3.4, 13, "#3E7CB1") + rect(5, -28, 4.6, 6, "#3E7CB1") + rect(-9, -34, 4, 5, "#3E7CB1") +
            turned(0, -50, turn, List(12) { i -> i * 30.0 }.flatMap { a -> turned(0, 0, a, line("M0 0V-25", "#7F5F42", 1.3) + (if (a % 60 == 0.0) shape(pts(.6, -24, 9, -20.6, .6, -9), "tw") else nothing)) } + ring(0, 0, 24.4, "#7F5F42", .9)) + circle(0, -50, 2.4, "#7F5F42"))
        shape("M-92 6C-80 -4 -60 -6 -40 -6H50C70 -6 84 -2 96 6Z", "r4") + at(0, -4, 1, mill(-50.0, .82, 8.0) + mill(52.0, .9, 20.0) + mill(0.0, 1.1, 0.0))
    },
    "auditorio_tenerife" to Landmark(w = 72, h = 96, color = "#FBF7EE") {
        shape("M-52 0C-50 -26 -30 -50 -2 -56C-10 -36 -10 -16 -4 0Z", "tw") + shape("M52 0C52 -28 34 -50 -2 -56C8 -38 12 -18 8 0Z", "tw") + shape("M8 0C12 -18 8 -38 -2 -56C34 -50 52 -28 52 0Z", "l3", alpha = .28) + shape("M-20 0C-20 -18 -12 -34 -2 -44C6 -32 10 -16 8 0Z", "l4") + nums(-12, -5, 2).flatMap { x -> line("M$x -2V-20", "hi", 2.6, alpha = .85) } +
            shape("M-70 0C-72 -44 -48 -84 -10 -94C22 -101 54 -84 72 -46C50 -72 24 -84 -2 -80C-32 -74 -50 -44 -50 0Z", "tw") + shape("M-50 0C-50 -44 -32 -74 -2 -80C24 -84 50 -72 72 -46C48 -66 24 -76 0 -72C-26 -66 -42 -40 -42 0Z", "l3", alpha = .4) + rect(-78, -5, 156, 6, "tw") + line("M-78 -4.5H78", "hs", 1.4)
    },
    "positano_cliff" to Landmark(w = 88, h = 132) {
        val walls = listOf("#F6D9B0", "#EFA98C", "#FBF1DF", "#E98F76", "#F3C67F", "#F9E3CF")
        fun row(y: Double, from: Double, to: Double, n: Int): Art = List(n) { i -> i }.flatMap { i ->
            val w = (to - from) / n
            val x = from + i * w
            val h = 17.0 + (i * 7 + n * 3) % 9
            val c = walls[(i * 5 + n) % 6]
            rect(x, y - h, w - .6, h + 7, c) + rect(x - .5, y - h - 1.6, w + .4, 2.6, "#C4705A") + (if (i % 3 == 1) arch(x + w * .3, y - 2, 2.2, 9, "l5") + arch(x + w * .7, y - 2, 2.2, 9, "l5") else rect(x + w * .24, y - h + 5, 2.8, 5, "l5") + rect(x + w * .62, y - h + 5, 2.8, 5, "hi") + rect(x + w * .24, y - 5, 2.8, 5, "hi"))
        }
        shape("M-122 6C-104 -8 -92 -42 -70 -60C-54 -74 -44 -96 -22 -106C-6 -114 6 -132 26 -134C46 -134 54 -112 68 -92C84 -72 98 -28 126 6Z", "r4") + shape("M26 -134C46 -134 54 -112 68 -92C84 -72 98 -28 126 6H72C78 -34 50 -60 48 -90C46 -108 36 -118 26 -134Z", "l4", alpha = .4) +
            row(-88.0, -12.0, 36.0, 3) + row(-68.0, -38.0, 52.0, 5) + nums(-44, 58, -20, 42).flatMapIndexed { i, x -> circle(x, if (i < 2) -66 else -86, 6, "l4") } + row(-47.0, -60.0, 66.0, 7) + row(-25.0, -76.0, 78.0, 8) + nums(-80, 82).flatMap { x -> circle(x, -22, 7, "l4") } + rect(-30, -26, 46, 26, "#FBF1DF") + rect(-18, -36, 24, 11, "#FBF1DF") +
            dome(-6, -35, 14, 17, "#5E9C8C") + line("M-17 -40H5M-15 -45H3", "#E9C04F", 2, dash = "3 2.4", round = false) + line("M-6 -52V-60", gold, 1.5) + rect(18, -44, 12, 44, "#FBF1DF") + arch(24, -30, 2.6, 9, "l5") + dome(24, -43, 6.4, 8, "#E9C04F") + arch(-6, 0, 4.4, 15, "l5") + nums(-22, 10).flatMap { x -> arch(x, -7, 2, 9, "hi") } + line("M-30 -25H16", "#E98F76", 1.6)
    },
    "tulum_ruins" to Landmark(w = 72, h = 96) {
        shape("M-84 6L-80 -14L-70 -20L-66 -30L-40 -32L-20 -36L30 -36L52 -30L66 -28L72 -14L82 6Z", "l4") + shape("M30 -36L52 -30L66 -28L72 -14L82 6H40L46 -12Z", "l5", alpha = .35) + line("M-70 -18L-56 -20M-60 -8L-40 -11M-30 -20L-12 -22M8 -12L28 -14M40 -22L56 -21", "l5", 1.6, alpha = .5) + shape("M-68 -29Q-54 -37 -40 -32T-10 -36H30Q48 -36 64 -28L30 -31L-20 -31Z", "#6FA36A") +
            shape(pts(-30, -34, -27, -50, 27, -50, 30, -34), "tw") + rect(-24, -60, 48, 11, "tw") + rect(-15, -78, 30, 19, "tw") + rect(-18, -82, 36, 5, "tw") + rect(-16, -90, 32, 6, "tw") + line("M-29 -42H29M-27 -50H27M-24 -60H24M-18 -78H18", "hs", 1.4) + shape(pts(-9, -34, -6, -60, 6, -60, 9, -34), "hs", alpha = .75) + line("M-8.6 -38H8.6M-8 -42H8M-7.6 -46H7.6M-7.2 -50H7.2M-6.8 -54H6.8", "tw", 1) +
            nums(-8, 0, 8).flatMap { x -> rect(x - 2.4, -73, 4.8, 13, "l5") } + rect(40, -44, 20, 16, "tw") + rect(38, -47, 24, 4, "tw") + rect(47, -39, 6, 11, "l5") + rect(-60, -44, 18, 14, "tw") + rect(-62, -47, 22, 4, "tw") + rect(-54, -40, 6, 10, "l5")
    },
    "el_arco" to Landmark(w = 74, h = 100) {
        shape("M-84 6L-78 -16L-66 -30L-62 -52L-50 -66L-46 -82L-32 -98L-18 -94L-6 -84L8 -86L22 -76L30 -62L42 -56L48 -38L58 -24L64 -8L72 6H34L32 -10L34 -26L28 -40L16 -48L2 -46L-8 -36L-12 -18L-10 6Z", "tw") +
            shape("M8 -86L22 -76L30 -62L42 -56L48 -38L58 -24L64 -8L72 6H46L46 -14L38 -36L28 -52L14 -62Z", "l5", alpha = .24) + shape("M-46 -82L-32 -98L-18 -94L-30 -80L-34 -56L-46 -40L-50 -16L-60 6H-84L-78 -16L-66 -30L-62 -52L-50 -66Z", "hs", alpha = .5) +
            line("M-24 -88L-28 -64L-22 -44L-28 -14M-8 -78L-14 -58M4 -80L6 -62M20 -70L22 -56M40 -44L44 -28M-54 -48L-48 -30M-40 -30L-44 -8", "l5", 1.4, alpha = .4) + shape("M72 6L78 -14L86 -22L92 -8L96 6Z", "tw") + line("M-88 6H-4M30 6H98", "hi", 2.4, alpha = .8)
    },
    "fairy_chimneys" to Landmark(w = 76, h = 122, color = "#E3B98E") {
        val dark = "#7F5648"
        fun chimney(x: Double, h: Double, w: Double, k: Double) = shape("M${x - w} 2C${x - w * .8} ${-h * .4} ${x - w * .5} ${-h * .7} ${x - w * .34} ${-h}H${x + w * .34}C${x + w * .5} ${-h * .7} ${x + w * .8} ${-h * .4} ${x + w} 2Z", "tw") +
            shape("M${x + w * .1} ${-h}H${x + w * .34}C${x + w * .5} ${-h * .7} ${x + w * .8} ${-h * .4} ${x + w} 2H${x + w * .4}C${x + w * .34} ${-h * .4} ${x + w * .2} ${-h * .7} ${x + w * .1} ${-h}Z", dark, alpha = .22) + shape("M${x - w * .56} ${-h + 2}L${x - w * .4} ${-h - k * .5}L${x + w * .06} ${-h - k}L${x + w * .5} ${-h - k * .42}L${x + w * .6} ${-h + 2}Z", dark)
        chimney(-32.0, 68.0, 20.0, 18.0) + chimney(40.0, 76.0, 19.0, 18.0) + chimney(4.0, 100.0, 25.0, 22.0) + chimney(-60.0, 40.0, 16.0, 13.0) + chimney(66.0, 44.0, 15.0, 13.0) + chimney(-14.0, 38.0, 15.0, 12.0) + listOf(nums(4, -58), nums(-3, -34), nums(10, -34), nums(-34, -38), nums(39, -44), nums(-60, -16), nums(65, -18)).flatMap { (x, y) -> arch(x, y, 2.6, 9) } +
            nums(3, 39).flatMap { x -> arch(x, 0, 4.4, 15) } + rect(-37, -22, 4, 6, "hi") + rect(-30, -22, 4, 6, "hi") + rect(0, -76, 3.6, 6, "hi")
    },
    "hot_air_balloons" to Landmark(w = 46, h = 104) {
        fun balloon(x: Double, y: Double, k: Double, a: String, b: String) = at(x, y, k, shape("M0 12C-6 4 -17 -4 -17 -18A17 17 0 0 1 17 -18C17 -4 6 4 0 12Z", a) + shape("M0 12C-3 4 -7 -4 -7 -18Q-7 -31 0 -35Q7 -31 7 -18C7 -4 3 4 0 12Z", b) + line("M-3.4 9L-2.4 16M3.4 9L2.4 16", "l5", .8) + rect(-3.4, 15, 6.8, 5, "l5", rx = 1))
        balloon(-30.0, -84.0, 1.0, "#D9604C", "#F7E3BE") + balloon(22.0, -104.0, .72, "#E8B548", "#C9564E") + balloon(38.0, -58.0, .56, "#5F9E90", "#F7E3BE")
    },
    "negresco" to Landmark(w = 68, h = 108, color = "#FBF4E8") {
        val pink = "#E58C9E"
        val roof = "#8E97A3"
        shape(pts(-62, -57, -56, -74, 18, -74, 22, -57), roof) + rect(-64, -58, 88, 58, "tw") + nums(-50, -36, -22, -8, 6).flatMap { x -> rect(x - 3.4, -70, 6.8, 11, "tw") + dome(x, -69, 4, 4, roof) + rect(x - 1.5, -67, 3, 6.5, "l4") } +
            nums(-56, -45, -34, -23, -12, -1, 10).flatMap { x -> nums(-52, -38).flatMap { y -> rect(x - 1.9, y, 3.8, 8, "l4") + line("M${x - 3.4} ${y + 8.6}h6.8", "hs", 1.3) } + arch(x, -8, 2.6, 13, "hi") } + line("M-64 -57H22M-64 -26H22", "hs", 1.6) +
            rect(20, -68, 42, 68, "tw") + shape(pts(48, -68, 62, -68, 62, 0, 52, 0), "l3", alpha = .22) + rect(17, -71, 48, 4, "tw") + line("M17 -67H65M20 -26H62", "hs", 1.6) + shape("M19 -70C18 -84 26 -94 37 -99H45C56 -94 64 -84 63 -70Z", pink) + line("M31 -71C30 -84 34 -93 38 -98M51 -71C52 -84 48 -93 44 -98M41 -71V-99", "#FBE3E2", 1.2) +
            nums(29, 41, 53).flatMap { x -> circle(x, -78, 2.6, "#FBF4E8") } + rect(37, -105, 8, 7, "tw") + dome(41, -104, 5.4, 6, pink) + line("M41 -109V-117", "l5", 1.3) + shape(pts(41, -117, 50, -114.5, 41, -112), "#4C78A8") +
            nums(28, 41, 54).flatMap { x -> arch(x, -47, 3, 13, "l4") + arch(x, -31, 2.8, 10, "l4") + arch(x, -6, 3.6, 16, "hi") } + shape(pts(-68, -20, -64, -26, 62, -26, 68, -20), pink) + rect(-68, -4, 136, 5, "tw")
    },
    "al_sahaba_mosque" to Landmark(w = 62, h = 148) {
        fun minaret(x: Double) = rect(x - 7, -64, 14, 64, "tw") + rect(x - 9.4, -68, 18.8, 5, "tw") + rect(x - 5.4, -98, 10.8, 32, "tw") + rect(x - 7.6, -102, 15.2, 5, "tw") + rect(x - 3.8, -120, 7.6, 20, "tw") + rect(x - 5.4, -123, 10.8, 4, "tw") + onion(x, -122, 4.6) + line("M$x -134V-146", gold, 1.6) +
            line("M${x - 9} -63h18M${x - 7} -97h14M${x - 5} -119.5h10", "hs", 1.5) + line("M${x - 5} -74L${x + 5} -80M${x - 5} -82L${x + 5} -88", "hs", 1.4) + shape("M${x - 2.4} -34V-46L$x -51L${x + 2.4} -46V-34Z", "hi") + shape("M${x - 1.6} -104V-111L$x -115L${x + 1.6} -111V-104Z", "hi") + line("M${x - 7} -22h14", "hs", 1.3)
        fun cupola(x: Double, y: Double, r: Double) = shape("M${x - r} ${y}C${x - r * 1.1} ${y - r * .8} ${x - r * .5} ${y - r * 1.2} $x ${y - r * 1.6}C${x + r * .5} ${y - r * 1.2} ${x + r * 1.1} ${y - r * .8} ${x + r} ${y}Z", "l3") + line("M$x ${y - r * 1.6}v-6", gold, 1.3) + line("M${x - r} ${y}h${r * 2}", "hs", 1.4)
        minaret(-48.0) + minaret(48.0) + rect(-41, -40, 82, 40, "tw") + nums(-31, 31).flatMap { x -> rect(x - 8, -50, 16, 12, "tw") + cupola(x, -49.0, 9.0) } + rect(-23, -64, 46, 26, "tw") + nums(-15, -5, 5, 15).flatMap { x -> arch(x, -48, 2.2, 11, "hi") } + cupola(0.0, -63.0, 25.0) +
            line("M-19 -71L-10 -79L0 -71L10 -79L19 -71M-13 -84L-5 -90L0 -85L5 -90L13 -84", "hs", 1.4, roundJoin = true) + teeth(-41, -40, 82) + line("M-41 -36H41", "hs", 1.3) + nums(-31, -21, 21, 31).flatMap { x -> shape("M${x - 3} -6V-21L$x -27L${x + 3} -21V-6Z", "hi") } +
            rect(-14, -46, 28, 46, "tw") + line("M-14 -45H14", "hs", 1.8) + shape("M-10 0V-25Q-9 -34 0 -41Q9 -34 10 -25V0Z", "l4") + shape("M-5 0V-15L0 -22L5 -15V0Z", "l5")
    },
)
