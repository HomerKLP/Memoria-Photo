package app.memoria

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * The app's motion scale (mockup "Motion"): five durations, one curve, one spring.
 * A new kind of motion adds its row to the mockup first, then a spec here.
 */
internal object MotionSpec {
    const val quickMs = 120 // the app's own feedback
    const val swapMs = 150 // content changes in the same place
    const val moveMs = 250 // something travels
    const val scrollMs = 350 // the tab tap back to the top
    const val revealMs = 400 // the theme circle

    private val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> quick(): TweenSpec<T> = tween(quickMs, easing = ease)
    fun <T> swap(): TweenSpec<T> = tween(swapMs, easing = ease)
    fun <T> move(): TweenSpec<T> = tween(moveMs, easing = ease)
    fun <T> scroll(): TweenSpec<T> = tween(scrollMs, easing = ease)
    fun <T> reveal(): TweenSpec<T> = tween(revealMs, easing = ease)

    /** A finger let go, no bounce. The threshold only decides when the spring stops. */
    fun <T> settle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = visibilityThreshold)

    /** The viewer's photo, open and close: the same spring both ways, a little stiffer so the viewer leaves quickly. */
    fun photo(): SpringSpec<Float> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 800f, visibilityThreshold = 0.004f)
}
