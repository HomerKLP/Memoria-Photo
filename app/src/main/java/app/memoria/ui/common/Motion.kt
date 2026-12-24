package app.memoria.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import app.memoria.ui.photos.landing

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

    /** A finger let go, a small bounce (1.5% past the target). The threshold only decides when the spring stops. */
    fun <T> settle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = visibilityThreshold)

    /** The viewer's photo, open and close: the same spring both ways, a little stiffer so the viewer leaves quickly. */
    fun photo(): SpringSpec<Float> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 800f, visibilityThreshold = 0.004f)

    /** The photo touches its tile and the tile finishes the bounce (`TileImage`): the same spring in both. */
    fun landing(): SpringSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 300f, visibilityThreshold = 0.01f)

    /** A flicked photo in the viewer: it keeps the finger's speed and loses half of it every 80 ms. */
    fun <T> fling(): DecayAnimationSpec<T> = exponentialDecay(frictionMultiplier = 2f)
}
