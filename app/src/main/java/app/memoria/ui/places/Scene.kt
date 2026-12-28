package app.memoria.ui.places

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A place's drawing, made from its line in `assets/scenes.tsv`: GeoNames id, place, tags. Mockup: "Places".
 * To add a place, add a line. A new kind of tag needs a drawing in `Landmarks.kt` (or a name in the sets below).
 * Then run `make test T='*SceneTest'`, look at `testdata/out/scenes.png` (every place by day and by night), and approve the new fingerprint as the test says.
 */
class SceneTags(text: String) {
    private val tags = text.split(" ")
    val marks = tags.filter { it in landmarks }
    val color = tags.first { it in palettes }
    val back = tags.find { it in backs }
    val town = tags.find { it in towns }
    val ground = tags.find { it in grounds }.let { if (it == null && marks.any { m -> landmarks.getValue(m).wide }) "river" else it ?: "street" } // a bridge needs water
    val boat = tags.find { it in boats }.takeIf { ground != "street" }
    val trees = tags.find { it in plants }.let { if (it == "palms" && back == "snow_peaks") "spruces" else it }

    /** Tags with no drawing. */
    val unknown = tags.filter { it !in landmarks && it !in palettes && it !in backs && it !in towns && it !in grounds && it !in boats && it !in plants }
}

private val backs = setOf("snow_peaks", "volcano", "crater", "hills", "karst", "matterhorn", "sugarloaf", "dolomites")
private val towns = setOf("skyline", "old_town", "roofs", "blocks", "village", "gables", "adobe", "whitewash")
private val grounds = mapOf("street" to 208.0, "river" to 198.0, "sea" to 198.0, "beach" to 190.0) // where the town stands
private val boats = setOf("ferry", "longtail", "sailboat", "gondola", "junk", "dhow")
private val plants = setOf("palms", "spruces", "cherry", "poplars", "trees")

/** By day and by night: s1 s2 sky (top, bottom), sun, l1 to l5 layers (far to near), hi hs light spots, tw landmark, water, ink the text. */
private const val NAMES = "s1 s2 sun l1 l2 l3 l4 l5 hi hs tw water ink"
private val palettes = mapOf(
    "alpine" to Pair(
        "93BFDA F8E3C8 FFF6DE A9BFCF 7F9BB1 7FA58C 447766 28524A FFFFFF D5E2EC 5E7C74 5F93AC 15303F",
        "0D1626 3A4D69 F6EACB 566F8A 3C536B 2D4F4C 1E3B38 142825 E6EEF5 A5B9C9 7F98A5 23455C F1F5F8",
    ),
    "rose" to Pair(
        "F1BFB0 FDEEDC FFF9EE EBC5B5 D3A79D A57F85 6C5668 443A50 FFE9B8 E3C0B1 7A5562 8C93AE 43232B",
        "15132C 59405F F6EACB 54436A 46385B 3A2F4C 2B243A 1E1A2A FFDF9A 6B5674 E3B667 333A5C FBEDE6",
    ),
    "sunset" to Pair(
        "FFC07A FFE9C6 FF8F61 F6BE8E E0987A A8523F 3B8C86 17504F FFE2A0 F0B467 A8523F 3B8C86 4A1F12",
        "1A1030 7A3A58 FFAE78 5E3560 492A52 C5864A 1F4C58 0F2C35 FFDF9A 8E5A33 C5864A 1F4C58 FFF1E2",
    ),
    "haze" to Pair(
        "A9CBE6 FCE9E4 FFF0D8 D3D5E4 B7B6D2 9692B8 6B6388 3E3858 FFF0D0 E9A9B6 7C5F86 837DA2 2A243C",
        "12122B 5A3C62 F6EACB 57496F 463B5C 38304C 29233B 191529 FFDF9A A85F7C BBA6C6 312A44 F8EEF4",
    ),
    "mild" to Pair(
        "C5BFE6 FDEBD6 FFF4DA D8CBE0 B3A6CF 8A7EB3 5F568E 3B3563 FFE7B0 E4DAEA 5F568E 776CA2 2C2750",
        "14122B 51466F F6EACB 453C66 393157 2D2748 221D39 17142A FFDF9A 5B5080 B9A9DE 282341 F3F0FB",
    ),
    "cold" to Pair(
        "A6D0D8 F4F0E4 FFF6DE C3DADB 97BCC2 6797A1 41707C 244C57 FFE9B4 DDEAEA 41707C 568590 17393F",
        "0B1A22 36586A F6EACB 31515F 284451 1F3743 172A34 0F1E26 FFDF9A 49707F 9CC3CC 1B313C EAF5F7",
    ),
    "dry" to Pair(
        "F7CC94 FEF1DA FFF6E2 F2D3A8 E0B181 C48A58 9A643D 613C28 FFEDBE F6E0BE 9A643D 5F9A9C 4A2A16",
        "1E1420 6E4640 F6EACB 5C3B3B 4B3032 3B2629 2C1C20 1E1317 FFDF9A 7D5345 D9A070 24464F FDF1E4",
    ),
    "warm" to Pair(
        "9BDAC9 FFF3CF FFE59A BBE1C8 86C8AF 4FA391 2F7D73 185250 FFF0B8 D9EFDD 2F7D73 419284 123F3B",
        "0A1C22 2F5F5C F6EACB 2C5753 234946 1B3B39 142E2E 0D2022 FFDF9A 437A70 8CC9B5 183534 E9F8F2",
    ),
    "coral" to Pair(
        "F4A58A FCE8C2 FFE09A EDB59A D49A86 B27B7C 7D5D6C 44394E FFE6A8 E6A87E 8A6672 9A6E75 43222A",
        "1A102A 7A3F5E FFB37A 5E3A60 4A2E53 3A2547 2B1E36 1B1528 FFDF9A 8E5A4C A87463 33223F FFF1E6",
    ),
    "dusk" to Pair(
        "F3B792 FCE9CC FFE1A0 E8BDA4 D0968E A97481 6D546A 3F334E FFE8B4 C98C84 8A4B58 8E6677 3F1D22",
        "17112B 5E3A5E F6EACB 564368 453657 382B4B 2A2139 1B1629 FFDF9A 7E5B72 C99885 322743 FBEDE6",
    ),
    "harbor" to Pair(
        "A9C3DF FCE3C8 FFD9A0 D8B9B0 B79AA2 8A7C99 5B5C7E 333B58 FFE7A8 6FA391 5B5C7E 756E8D 1B2C43",
        "10152B 3B4268 FFD08A 3F4566 343A59 2A304C 20263E 151A2E FFDF9A 5E887F A3ABC8 262C46 EEF2FA",
    ),
    "breeze" to Pair(
        "7FB9D9 E4F1EC FFF6D8 B4CFCE 8DB3AF 5F8F8C 3F6A6E 233F4B FFE9B2 B7C6BC 2F5C66 517E7F 16313D",
        "0B1C2A 2F5568 F6EACB 2F5160 274550 1E3842 162B34 0E1E26 FFDF9A 4A6874 C9BFA8 1A323C ECF6F9",
    ),
    "steppe" to Pair(
        "9FC6DE F6EEDB FFF3D2 C5D5D8 A3BAC1 7D9AA4 56727E 334C5B FFE9B2 D8C7A8 A8644C 6B8893 14303C",
        "0B1826 35506B F6EACB 35556B 2B475C 223A4D 192D3D 10202C FFDF9A 4E6C82 C08A6C 1E3446 ECF5F8",
    ),
    "slate" to Pair(
        "A9CBDD F4F0DC FFF7E2 BED2D6 97B1BC 708A9A 4C6474 2B4150 FFE9B4 C9D8D8 35546A 607989 16303C",
        "0B1927 365170 F6EACB 35546B 2B465C 22394D 192C3D 101F2D FFDF9A 4F7088 A7B6BA 1E3346 ECF5F8",
    ),
    "peach" to Pair(
        "F2C3B0 FCEEDD FFF6E6 EACBBC D2A8A0 AC8389 765A6B 4B3A4D FFEAC0 B98C97 8E5566 94717C 40222D",
        "14112B 5D435F F6EACB 514469 42385A 372F4C 29233B 1C192B FFDF9A 7A5F77 C9A88F 312A44 FBEEE8",
    ),
)

/** Every color a [Piece] can name. "front" is the nearest layer: a scene on top of a page gives it the page's color. */
fun scenePalette(tag: String, night: Boolean): Map<String, Color> {
    val c = palettes.getValue(tag).let { if (night) it.second else it.first }.split(" ").map { hex("#$it") }.let { NAMES.split(" ").zip(it).toMap() }
    fun mix(a: Color, part: Double, b: Color): Color { // like CSS color-mix in srgb; lerp() goes through another color space
        fun of(x: Float, y: Float) = (x * part + y * (1 - part)).toFloat()
        return Color(of(a.red, b.red), of(a.green, b.green), of(a.blue, b.blue))
    }
    val (l1, l2, l3) = listOf("l1", "l2", "l3").map { c.getValue(it) }
    val hi = c.getValue("hi")
    val front = when { // the houses in front; pale in the mountains
        tag != "alpine" -> listOf(l3, c.getValue("l4"), hi)
        night -> listOf(hex("#4A637C"), hex("#38506A"), hex("#FFDF9A"))
        else -> listOf(hex("#D3DEE5"), hex("#B4C6D1"), hex("#47717F"))
    }
    return c + listOf("h1", "h2", "win").zip(front) + mapOf(
        "r2" to mix(l1, .45, l2), "r3" to mix(l2, .6, l3), "r4" to mix(l2, .35, l3), "front" to c.getValue("l5"),
        "snow" to mix(Color.White, .9, l1), "snowShade" to mix(Color.White, .62, l2), "cap" to mix(Color.White, .86, l1),
        "wall1" to mix(Color.White, .84, l2), "wall2" to mix(Color.White, .66, l2), "sand" to mix(hi, .58, l2), "carved" to mix(hi, .75, c.getValue("tw")),
    )
}

private fun hex(c: String) = Color(android.graphics.Color.parseColor(c))

private const val WIDTH = 360f
private const val HEIGHT = 240f

/** A scene ready to draw. [bold] is Onest Bold, for the words on a sign. */
class Scene(id: Int, tags: String, night: Boolean, bold: Typeface) {
    private class Drawn(val path: Path, val piece: Piece, val stroke: Stroke)

    private val colors = scenePalette(SceneTags(tags).color, night)
    val ink = colors.getValue("ink")
    private val drawn = sceneArt(id, tags, night).map { p ->
        val path = p.spacing?.let { words(p.d, it, bold) } ?: PathParser().parsePathString(p.d).toPath()
        if (p.evenOdd) path.fillType = PathFillType.EvenOdd
        path.transform(Matrix().apply { for ((i, at) in listOf(0, 1, 4, 5, 12, 13).withIndex()) values[at] = p.m[i].toFloat() })
        val dash = p.dash.map { (it * p.scale).toFloat() }.toFloatArray()
        val stroke = Stroke(
            (p.width * p.scale).toFloat(), cap = if (p.round) StrokeCap.Round else StrokeCap.Butt, join = if (p.roundJoin) StrokeJoin.Round else StrokeJoin.Miter,
            pathEffect = if (dash.isEmpty()) null else PathEffect.dashPathEffect(dash),
        )
        Drawn(path, p, stroke)
    }

    private fun words(text: String, spacing: Double, bold: Typeface): Path {
        val paint = Paint().apply { typeface = bold; textSize = 100f; letterSpacing = spacing.toFloat() } // 100: the outline of a 1 px letter is rough
        val path = android.graphics.Path()
        paint.getTextPath(text, 0, text.length, -paint.measureText(text) / 2, 0f, path)
        return path.asComposePath().apply { transform(Matrix().apply { scale(.01f, .01f) }) }
    }

    /** The sky fills the box; the drawing stands on the bottom of [art] and is cut left and right, or on top, never stretched. */
    fun draw(scope: DrawScope, art: Size = scope.size, front: Color = colors.getValue("front")) = with(scope) {
        drawRect(Brush.verticalGradient(0f to colors.getValue("s1"), .78f to colors.getValue("s2")))
        val k = max(art.width / WIDTH, art.height / HEIGHT)
        clipRect(top = size.height - art.height) {
            withTransform({ translate((size.width - WIDTH * k) / 2, size.height - HEIGHT * k); scale(k, k, Offset.Zero) }) {
                fun color(name: String) = if (name == "front") front else colors[name] ?: hex(name)
                for (d in drawn) {
                    d.piece.fill?.let { drawPath(d.path, color(it), d.piece.alpha.toFloat()) }
                    d.piece.stroke?.let { drawPath(d.path, color(it), d.piece.alpha.toFloat(), d.stroke) }
                }
            }
        }
    }
}

/**
 * The pieces of a scene, 360 x 240 with the ground at the bottom. The town's GeoNames id feeds the number formula, so a town looks the same on every phone.
 * A tag only fills its own layer and never picks a position: sky, back, town (pale), second landmark (pale), main landmark (the strongest color),
 * ground, boat, trees at the edges. The order of the [r] calls is part of the drawing: a new one in the middle changes every scene.
 */
fun sceneArt(id: Int, tags: String, night: Boolean): Art {
    val t = SceneTags(tags)
    val base = grounds.getValue(t.ground)
    val water = t.ground != "street"
    val main = t.marks.getOrNull(0)?.let { landmarks[it] }
    val second = t.marks.getOrNull(1)?.let { landmarks[it] }
    val far = main?.far == true
    val wide = main?.wide == true

    var n = id % 233280L
    fun r(a: Number = 0, b: Number = 1): Double {
        n = (n * 9301 + 49297) % 233280
        return a.toDouble() + (b.toDouble() - a.toDouble()) * (n / 233280.0)
    }
    fun <T> pick(vararg a: T) = a[floor(r(0, a.size)).toInt()]
    r()
    r()

    // Left or right: a tall landmark stays right, clear of the name. Both places are inside the part a small card shows (58 to 302).
    val left = main != null && !wide && !far && main.h < 118 && r() < .5
    val mainX = (if (left) 124 else 234) + r(-6, 6)
    val secondX = (if (wide) 178 else if (left) 252 else 110) + r(-6, 6)
    val mainK = if (main == null) 1.0 else min(1.0, 158.0 / main.h)
    val secondK = if (second == null) 1.0 else min(1.0, 104.0 / second.h)
    val taken = listOfNotNull(main?.takeIf { !wide && !far }?.let { mainX to it.w * mainK + 5 }, second?.takeIf { !it.wide }?.let { secondX to it.w * secondK + 4 })
    fun isFree(from: Double, to: Double) = taken.none { (c, half) -> to > c - half && from < c + half }
    val high = t.back in setOf("volcano", "crater", "snow_peaks", "matterhorn", "sugarloaf", "dolomites")
    val tall = if (high) .55 else 1.0 // peaks stay above the houses

    // Windows in a clean grid, most of them lit
    fun windows(x: Double, y: Double, w: Double, h: Double, dx: Int, dy: Int, v: String = "win"): Art {
        val cols = max(1, floor((w - 5) / dx).toInt())
        val pad = (w - (cols - 1) * dx - 3.5) / 2
        return (0 until floor((h - 6) / dy).toInt()).flatMap { j ->
            (0 until cols).flatMap { i -> rect(x + pad + i * dx, y + 7 + j * dy, 3.5, 5.5, v, rx = .6, alpha = if (r() < .68) .85 else .25) }
        }
    }

    // Downtown: towers rise to one peak, so the skyline has a shape
    fun downtown(cx: Double, up: Double, half: Int): Art {
        class Tower(val h: Double, val x: Double, val e: Double, val art: Art)
        return List(9) { i ->
            val w = r(16, 25)
            val x = cx - half + i * half / 4.0 - w / 2
            val off = (x + w / 2 - cx) / half
            val h = up * (.36 + .64 * exp(-(off * off) * 2.4)) * r(.78, 1)
            val y = base - h
            val e = x + w
            val m = x + w / 2
            val top = pick(
                pts(x, y, e, y), pts(x, y + 10, e, y - 4), pts(x, y, x + w * .25, y, x + w * .25, y - 8, x + w * .75, y - 8, x + w * .75, y, e, y),
                pts(x, y, m, y - 13, e, y), pts(x, y, m - 1, y, m, y - 22, m + 1, y, e, y),
            )
            Tower(h, x, e, shape(pts(x, 240) + top + pts(e, 240), if (i % 2 != 0) "l3" else "l2") + windows(x, y + 2, w, h - 4, 8, 11, "hi"))
        }.filter { isFree(it.x, it.e) }.sortedByDescending { it.h }.flatMap { it.art }
    }

    // Far roofs: one pale line behind everything
    fun farRoofs(lo: Double, hi: Double): Art {
        val v = if (t.back == "hills") "r2" else "l1"
        val out = mutableListOf<Piece>()
        var x = -r(0, 14)
        while (x < 360) {
            val w = r(16, 32)
            val y = base - r(lo, hi) * (if (far && x > 150 && x < 310) .3 else 1.0)
            val e = x + w
            val roof = if (t.town in setOf("skyline", "blocks", "adobe", "whitewash")) emptyList() else pts(x + w / 2, y - w * .32)
            out += shape(pts(x, 240, x, y) + roof + pts(e, y, e, 240), v)
            x = e + r(0, 4)
        }
        return out + shape("M0 ${base - 14}H360V240H0Z", v)
    }

    // A house in front: dark and detailed, each town style has its own
    fun house(x: Double, w: Double, h: Double, v: String): Art {
        val y = base - h
        val e = x + w
        val m = x + w / 2
        fun walls(vararg top: Number) = shape(pts(x, 240, *top, e, 240), v)
        return when (t.town) {
            "old_town" -> walls(x, y, x + 4, y - 14, e - 4, y - 14, e, y) + shape("M${x + 7} ${y - 13}v-9h6v9zM${e - 14} ${y - 13}v-11h5v11z", v) +
                rect(x + w * .3 - 2, y - 9, 4, 6, "win", alpha = .8) + rect(x + w * .7 - 2, y - 9, 4, 6, "win", alpha = .4) + windows(x, y, w, h, 11, 12)
            "roofs" -> walls(x, y, e, y) + shape(pts(x - 3, y + 1, x + 7, y - 11, e - 7, y - 11, e + 3, y + 1), "l5", alpha = .75) +
                rect(x + w * .65, y - 17, 5, 8, "l5", alpha = .75) + windows(x, y, w, h, 12, 12)
            "village" -> {
                val roof = if (t.back == "snow_peaks" || t.back == "matterhorn" || t.back == "dolomites") "#F4F8FB" else "l5"
                walls(x, y, m, y - w * .42, e, y) + rect(x + w * .7, y - w * .34, 5, 12, v) +
                    line("M${x - 4} ${y + 3}L$m ${y - w * .44}L${e + 4} ${y + 3}", roof, 4, roundJoin = true) + windows(x, y, w, h, 11, 11)
            }
            "gables" -> {
                val top = pick(
                    nums(
                        x, y, x + 3, y, x + 3, y - 5, x + 6, y - 5, x + 6, y - 10, m - 3, y - 10, m - 3, y - 15,
                        m + 3, y - 15, m + 3, y - 10, e - 6, y - 10, e - 6, y - 5, e - 3, y - 5, e - 3, y, e, y,
                    ),
                    nums(x, y, m, y - 16, e, y),
                    nums(x, y, x + 4, y - 3, x + 6, y - 11, m - 4, y - 14, m, y - 18, m + 4, y - 14, e - 6, y - 11, e - 4, y - 3, e, y),
                )
                walls(*top.toTypedArray()) + circle(m, y - 5, 2, "win", alpha = .8) + windows(x, y, w, h, 8, 12)
            }
            "adobe" -> {
                val dome = r() < .3
                walls(x, y - 3, x + 5, y - 3, x + 5, y, e - 5, y, e - 5, y - 3, e, y - 3) + (if (dome) shape("M${m - 10} ${y + 1}q0 -12 10 -15q10 3 10 15Z", v) else nothing) +
                    line("M${x + 6} ${y + 6}H${e - 4}", "l5", 2, alpha = .6, dash = "0 6") + windows(x, y + 5, w, h - 5, 13, 12)
            }
            "whitewash" -> {
                val k = r()
                val top = if (k < .3) dome(m, y + 1, w * .32, w * .36, if (k < .15) "win" else v) else if (k < .55) arch(m, y + 1, w * .28, w * .4, v) else rect(x, y - 3, w * .4, 4, v)
                walls(x, y, e, y) + top + arch(x + w * .3, y + 18, 2.4, 9, "win") + (if (w > 27) rect(x + w * .65, y + 9, 4, 6, "win") else nothing)
            }
            else -> walls(x, y, e, y) + rect(x + w * .3, y - 5, w * .3, 6, v) + (if (r() < .4) line("M${x + w * .75} ${y}v-14", v) else nothing) + windows(x, y, w, h, 8, 9)
        }
    }

    fun houses(): Art {
        val (w1, w2, h1, h2) = when (t.town) { // widths and heights
            "old_town" -> nums(36, 50, 30, 46)
            "roofs" -> nums(32, 48, 20, 34)
            "blocks" -> nums(28, 42, 24, 50)
            "village" -> nums(26, 34, 14, 22)
            "gables" -> nums(21, 28, 34, 54)
            "adobe" -> nums(28, 46, 16, 36)
            "whitewash" -> nums(22, 36, 16, 38)
            else -> nums(24, 34, 16, 30)
        }
        val out = mutableListOf<Piece>()
        var x = -r(4, 24)
        var i = floor(r(0, 2)).toInt()
        while (x < 360) {
            val w = r(w1, w2)
            val h = r(h1, h2) * (if (far && x > 190 && x < 300) .55 else 1.0)
            val e = x + w
            if (isFree(x + 3, e - 3) && !(t.town == "skyline" && r() < .3))
                out += house(x.roundToInt().toDouble(), w.roundToInt().toDouble(), h.roundToInt().toDouble(), if (i % 2 != 0) "h1" else "h2")
            x = e + if (t.town == "village") r(10, 26) else r(0, 5)
            i++
        }
        return when (t.town) {
            "village" -> out.recolored("h1" to "#A9764E", "h2" to "#87593B", "win" to "#FFE3A0")
            "whitewash" -> out.recolored("h1" to "wall1", "h2" to "wall2", "win" to "#3E7CB1")
            else -> out
        }
    }

    val back = when (t.back) {
        // the valley is behind the landmark
        "snow_peaks" -> (if (left) peak(-10, 100, 90, .32) + peak(236, 72, 118, .4) + peak(350, 100, 92, .34) else peak(30, 112, 84, .3) + peak(126, 72, 116, .4) + peak(318, 86, 104, .36))
            .recolored("hi" to "snow", "hs" to "snowShade")
        "hills" -> { val a = r(-12, 12); shape("M0 ${152 + a}C60 ${112 + a} 120 ${124 - a} 180 ${148 - a}S300 ${114 + a} 360 ${134 + a}V240H0Z", "l1") }
        "volcano" -> at(if (left) 70 else -54, 0, 1, shape("M-24 204Q100 168 148 126Q162 110 172 88H188Q198 110 212 126Q260 168 384 204Z", "l1") +
            shape("M170 88H190Q198 108 212 126Q260 168 384 204H240Q214 160 200 130Q186 104 170 88Z", "l2", alpha = .4) +
            shape("M155 114Q164 99 172 88H188Q196 99 205 114L193 108L184 118L176 110L165 117Z", "cap"))
        "crater" -> at(if (left) 60 else -40, 0, 1, shape("M-60 204C30 190 96 150 134 112L146 106L160 113L176 108L190 112L204 103C240 146 320 178 420 204Z", "l1") +
            shape("M204 103C240 146 320 178 420 204H250C236 170 196 150 190 112Z", "l2", alpha = .55) +
            line("M150 122C140 146 120 160 96 176M172 122C168 150 158 168 150 186", "l2", 2, alpha = .5))
        "karst" -> listOf(nums(40, 96, 30), nums(92, 128, 19), nums(176, 144, 14), nums(262, 134, 20), nums(312, 104, 32)).flatMap { (x, y, w) -> shape("M${x - w} 204C${x - w * 1.1} ${y + 50} ${x - w * .9} ${y + 12} ${x - w * .3} ${y}C${x + w * .5} ${y - 6} ${x + w} ${y + 22} ${x + w * 1.1} 204Z", "l1") +
            shape("M${x + w * .1} ${y}C${x + w * .5} ${y - 4} ${x + w} ${y + 22} ${x + w * 1.1} 204H${x + w * .3}C${x + w * .5} ${y + 60} ${x + w * .1} ${y + 30} ${x + w * .1} ${y}Z", "l2", alpha = .6) }
        "matterhorn" -> (peak(20, 128, 90, .3) + peak(318, 118, 104, .34) +
            shape(pts(40, 204, 84, 156, 112, 122, 130, 84, 140, 58, 148, 54, 156, 62, 164, 90, 186, 124, 222, 158, 262, 204), "l1") +
            shape(pts(148, 54, 156, 62, 164, 90, 186, 124, 222, 158, 262, 204, 160, 204, 172, 150, 152, 104), "l2") +
            shape(pts(148, 54, 140, 58, 130, 84, 112, 122, 100, 136, 118, 128, 124, 142, 134, 118, 142, 134, 146, 104, 152, 104), "hi") +
            shape(pts(148, 54, 156, 62, 164, 90, 178, 112, 168, 110, 164, 124, 152, 104), "hs")
            ).recolored("hi" to "snow", "hs" to "snowShade")
        // bare rock towers with broken tops, snow only up there
        "dolomites" -> shape("M-10 204V142L14 128L24 104L34 98L44 112L56 134L70 128L76 92L84 70L96 62L104 74L108 98L116 92L120 64L130 46L146 42L154 58L158 90L168 98L174 78L184 68L194 76L200 104L214 130L240 138L262 122L270 100L282 92L294 104L304 96L316 108L326 130L370 146V204Z", "l1") +
            shape("M34 98L44 112L56 134L52 166H36ZM96 62L104 74L108 98L112 150H94L100 104ZM146 42L154 58L158 90L166 150H142L150 98ZM184 68L194 76L200 104L210 150H188ZM282 92L294 104L290 150H278ZM304 96L316 108L326 130L334 160H308Z", "l2", alpha = .75) +
            line("M84 82L82 122M128 58L124 112M138 54L136 118M178 88L176 124M272 108L270 134M28 112L24 138", "l2", 1.4, alpha = .8) +
            shape("M84 70L96 62L104 74L106 86L99 80L93 88L87 80L82 84ZM130 46L146 42L154 58L156 74L149 64L143 76L136 62L127 72ZM184 68L194 76L197 90L190 84L184 92L176 82ZM282 92L290 99L288 110L282 104L274 108ZM304 96L313 105L311 114L304 108L299 112ZM24 104L34 98L42 108L38 116L32 109L24 114Z", "snow") +
            shape("M-10 176C30 158 76 172 128 162S226 172 278 160S346 168 370 164V204H-10Z", "l2", alpha = .45)
        "sugarloaf" -> shape("M-10 204C0 176 12 160 26 156C44 152 56 168 66 178C74 118 84 82 108 80C136 82 142 124 150 160C160 184 182 196 216 204Z", "l1") +
            shape("M108 80C136 82 142 124 150 160C160 184 182 196 216 204H128C140 160 116 124 108 80Z", "l2", alpha = .6) +
            line("M30 156Q70 128 104 82", "l4", 1) + rect(62, 121, 9, 6, "l4", rx = 1.5)
        else -> nothing
    }

    // A small sun is high on the right: the name takes the top left, also on a small card. Or it is lower and bigger, and a setting one is the biggest.
    val setting = t.color in setOf("sunset", "coral", "dusk")
    val sunHighX = 262.0 + id % 23
    val sunHighY = 34.0 + id % 17
    val (sunX, sunY, sunR) = if (high) {
        if (setting && (t.back == "volcano" || t.back == "crater")) nums(286, 138, 28) else nums(sunHighX, sunHighY, 14) // a volcano leaves room for a low sun on its right
    } else {
        val dx = if (left) 0.0 else r(-14, 14)
        val b = if (setting) 0.0 else r()
        val c = r()
        if (setting) nums((if (left) 198 else 172) + dx / 2, 112 + 14 * c, 30 + 8 * c)
        else if (b < .55) nums(sunHighX, sunHighY, 14 + 3 * c)
        else nums(if (left) 200 else 150 + dx, 90 + 14 * c, 18 + 5 * c)
    }
    val light = if (night) moon(id, low = !high && id % 5 < 3, left)
    else circle(sunX, sunY, sunR * 1.7, "sun", alpha = .25) + circle(sunX, sunY, sunR, "sun")
    val birds = r() < .5
    val sky = if (birds) line(if (left) "M286 84q4 -4 8 0M298 78q4 -4 8 0M306 90q3 -3 6 0" else "M44 108q4 -4 8 0M56 102q4 -4 8 0M66 114q3 -3 6 0", "l4")
    else {
        val cloud = shape("M-22 6a6 6 0 0 1 4 -11a10 10 0 0 1 18 -3a8 8 0 0 1 14 5a5 5 0 0 1 4 9z", "s2", alpha = .55)
        at(if (left) 262 else if (high) 336 else 286, if (high) 104 else 88, 1, cloud) + at(if (left) 306 else 30, 112, .7, cloud)
    }

    // On a street the ground is lower on the right, so the landmark is too: it must never hang in the air
    fun paint(m: Landmark, x: Double, k: Double): Art {
        val art = if (m.wide) at(0, base, 1, m.draw()) else at(x, if (m.far) 200 else if (water) base + 2 else if (x > 180) 228 else 221, k, m.draw())
        return if (m.color == null) art else art.recolored("tw" to m.color)
    }

    val waves = pts(24, 6, 96, 11, 176, 6, 226, 13, 292, 7).zip(nums(40, 28, 34, 40, 38)).joinToString("") { (at, w) -> "M${at[0]} ${base + at[1]}h$w" }
    val sand = shape("M0 206C70 196 130 200 190 205S300 202 360 198V240H0Z", "sand") + listOf(104 to "#D9604C", 264 to "l5").flatMap { (x, v) ->
        line("M$x 214V194", "l5", 1.6) + shape("M${x - 14} 197Q$x 180 ${x + 14} 197Z", v)
    }
    val land = if (!water) nothing else rect(0, base, 360, 60, "water") + line(waves, "hi", 1.6, alpha = .55) + if (t.ground == "beach") sand else nothing

    // Trees frame the scene: a big group on one side, a small one on the other; low ones may stand at the landmark's foot
    val heavy = r() < .5
    val sides = pts(10, 1.05, 36, .72, 62, .5).map { (x, k) -> x + r(-4, 4) to k * (if (!heavy) .8 else if (t.trees == "palms") .95 else 1.12) } +
        pts(350, 1.05, 324, .74, 300, .5).map { (x, k) -> x + r(-4, 4) to k * if (heavy) .85 else 1.15 }
    val foot = if (water || main == null || far || (t.trees != "trees" && t.trees != "cherry")) emptyList()
    else listOf(mainX - main.w * mainK - 6 to .62, mainX + main.w * mainK + 8 to .7)
    fun plant(x: Double, k: Double) = when (t.trees) {
        "palms" -> palm(x, 234.0, 96 * k, (if (x < 180) 1 else -1) * r(4, 14))
        "spruces" -> spruce(x, if (x > 180) 232 else 224, 58 * k, "l5")
        "trees" -> puff(x, 201.0, 12 * k)
        "poplars" -> line("M$x 234v-34", "l5", 2) + shape("M$x ${212 - 66 * k}q9 ${28 * k} 0 ${56 * k}q-9 ${-28 * k} 0 ${-56 * k}Z", "l5")
        "cherry" -> line("M$x 204v30", "l5", 3) + circle(x, 200 - 6 * k, 16 * k, "#EBA0B2") + circle(x - 13 * k, 200, 12 * k, "#EBA0B2") + circle(x + 13 * k, 200, 12 * k, "#EBA0B2") +
            circle(x - 5, 194 - 5 * k, 2, "#FFE9EC") + circle(x + 6, 196, 2, "#FFE9EC") + circle(x - 9, 202, 1.6, "#FFE9EC")
        else -> nothing
    }
    val trees = (sides + foot).filter { (x, k) -> k > .62 || (isFree(x - 14, x + 14) && !(far && x > 280)) }.flatMap { (x, k) -> plant(x, k) }
    val lamp = if (t.town != "old_town" || water) nothing else at(
        if (left) 186 else 172, 222, 1,
        line("M0 0V-34M0 -32q-6 0 -6 5M0 -32q6 0 6 5", "l5", 2) + circle(-6, -25, 3, "hi") + circle(6, -25, 3, "hi") + circle(0, -37, 3, "hi"),
    )

    val roofs = t.town?.let {
        val (lo, hi) = when (it) {
            "skyline" -> nums(30, 62)
            "blocks" -> nums(20, 48)
            "old_town", "gables" -> nums(26, 48)
            "roofs" -> nums(18, 36)
            "village" -> nums(8, 18)
            "adobe" -> nums(12, 28)
            else -> nums(14, 30)
        }.map { h -> h * if (high) .7 else 1.0 }
        farRoofs(lo, hi)
    }.orEmpty()
    val downtownX = if (wide) 178.0 else if (left) 262.0 else if (second != null) secondX else 112.0
    val skyline = if (t.town != "skyline") nothing else downtown(downtownX, 118 * tall, 74) +
        if (main != null && !far) downtown(if (left) 40.0 else 330.0, 66 * tall, 40) else nothing

    return light + sky + back + (if (main != null && far) paint(main, mainX, 1.0) else nothing) + roofs + skyline +
        (second?.let { paint(it, secondX, secondK).recolored("tw" to "r4", "l4" to "r4", "hs" to "l1") }.orEmpty()) +
        (if (t.town != null && !wide) houses() else nothing) + (if (main != null && !wide && !far) paint(main, mainX, mainK) else nothing) +
        land + (if (main != null && wide) paint(main, 0.0, 1.0) else nothing) + at(if (t.ground == "beach") 180 else if (left) 222 else 150, base + 6, 1, boat(t.boat)) +
        lamp + trees + shape("M0 222C60 206 120 212 180 220S300 232 360 214V241H0Z", "front")
}

private const val MOON = "#F6EACB"

/**
 * Never the same spot and shape on every card, and no ring around it, or it looks like a button. [low]: big and round, partly behind the houses.
 * Else a crescent high on the right, clear of a tower's top. Both stay clear of the name and the line under it.
 */
private fun moon(id: Int, low: Boolean, left: Boolean): Art {
    if (low) {
        val x = (if (left) 208 else 168) + id / 5 % 25 - 12
        val y = 104 + id / 7 % 17
        val r = 20 + id / 11 % 9
        val spots = circle(-.35, -.2, .2, "#D9C9A0", alpha = .5) + circle(.25, .3, .26, "#D9C9A0", alpha = .5) + circle(.35, -.4, .12, "#D9C9A0", alpha = .5)
        return stars(x, y, r + 12) + at(x, y, r, circle(0, 0, 1, MOON) + spots)
    }
    val x = 264 + id / 5 % 21
    val y = 44 + id / 7 % 17
    val shape = if (id / 3 % 2 == 0) "M5.4 -15A16 16 0 1 0 15 5.4A12.8 12.8 0 0 1 5.4 -15Z" else "M0 -16A16 16 0 1 0 0 16A22 22 0 0 1 0 -16Z" // thick, thin
    return stars(x, y, 26) + at(x, y, .75 + id / 11 % 4 * .1, turned(0, 0, id / 13 % 70 - 20, shape(shape, MOON)))
}

private fun stars(moonX: Int, moonY: Int, clear: Int) =
    pts(216, 34, 248, 52, 300, 20, 338, 60, 322, 34, 18, 92, 182, 84, 66, 78, 262, 12, 102, 96, 206, 66, 280, 98, 350, 14, 134, 72, 40, 118, 232, 8, 312, 82, 6, 66)
        .filter { (x, y) -> hypot(x - moonX, y - moonY) > clear }
        .flatMapIndexed { i, (x, y) -> if (i % 4 != 0) circle(x, y, if (i % 3 != 0) .8 else 1.3, "#FFFFFF") else shape("M$x ${y - 4}l1 3 3 1-3 1-1 3-1-3-3-1 3-1z", "#FFFFFF") }

private fun boat(tag: String?) = when (tag) {
    "ferry" -> shape("M-24 0H24L16 9H-15Z", "l5") + shape("M-14 0V-8H10V0Z", "hi") + shape("M-6 -8V-14H4V-8Z", "tw")
    "longtail" -> shape("M-40 -5C-14 4 16 3 42 0L58 -11L52 5C32 12 -20 11 -34 4Z", "l5") + shape("M-14 0v-10q18 -6 36 0v10z", "hs")
    "gondola" -> shape("M-46 -14C-42 -2 -26 3 0 3S38 0 44 -18L48 -17C48 0 34 9 4 9S-46 4 -50 -13Z", "l5") + line("M44 -18v-6M44 -21h5M45 -17h5", "hi", 1.4) +
        line("M-26 0V-20", "l5", 4) + circle(-26, -25, 3, "l5") + line("M-31 -28H-21", "hi", 2.4) + line("M-26 -16L-14 -12M-22 -26L-4 12", "l5", 1.6) +
        shape("M-6 1V-6H14V1Z", "tw")
    "junk" -> shape("M-32 -7L-26 6H22L32 -11L22 -4H-22Z", "l5") +
        listOf(nums(-10, 1), nums(13, .78)).flatMap { (x, k) -> at(x, -4, k, line("M0 0V-52", "l5", 1.8) +
            shape("M-13 -4C-16 -22 -10 -40 2 -52C14 -42 17 -20 13 -4Z", "#C9564E") + line("M-14 -14H14M-14 -24H15M-11 -34H12M-6 -43H8", "l5", 1, alpha = .5)) }
    "dhow" -> shape("M-34 -12C-24 -2 -12 1 6 1C20 1 30 -3 40 -15L43 -14C38 0 28 10 12 10H-14C-24 10 -30 0 -36 -11Z", "l5") + shape(pts(-34, -11, -33, -17, -20, -13, -18, -2), "l5") + line("M2 2L6 -46M-22 -14L30 -62", "l5", 1.8) +
        shape("M-21 -13L30 -61C38 -42 38 -22 30 -7Q2 -4 -21 -13Z", "hi") + shape("M-21 -13L4 -36C2 -22 6 -12 12 -5.4Q-6 -7 -21 -13Z", "hs", alpha = .6)
    "sailboat" -> at(0, 0, .8, shape("M-22 0H22L15 9H-14Z", "l5") + shape("M-1 -3V-46C12 -34 18 -18 19 -3Z", "hi") +
        shape("M-4 -3V-38C-12 -26 -16 -14 -17 -3Z", "hs"))
    else -> nothing
}
