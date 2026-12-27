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
    "georgian_church" to Landmark(w = 34, h = 116) {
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
)
