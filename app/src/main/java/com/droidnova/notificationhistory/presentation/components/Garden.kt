package com.droidnova.notificationhistory.presentation.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.droidnova.notificationhistory.R
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The app's butterfly and flowers, all drawn in code (no image files).

private val WingEdge = Color(0xFF33206B)
private val LeafLight = Color(0xFF7CC69A)
private val LeafDark = Color(0xFF3E9A6B)

internal class PetalColors(val inner: Color, val outer: Color)

internal val Pink = PetalColors(Color(0xFFFFD9E6), Color(0xFFF27FA8))
internal val Lilac = PetalColors(Color(0xFFEFE2FF), Color(0xFFB08AF0))
internal val Peach = PetalColors(Color(0xFFFFEBD2), Color(0xFFFFAE7A))

/** For empty lists: a butterfly resting on a flower, slowly opening and closing its wings. */
@Composable
fun ButterflyOnFlower(modifier: Modifier = Modifier, size: Dp = 144.dp) {
    val halo = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    val transition = rememberInfiniteTransition(label = "garden")
    // Wings rest open, with two soft beats every few seconds.
    val wings by transition.animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3600
                1f at 0 using FastOutSlowInEasing
                0.35f at 450 using FastOutSlowInEasing
                1f at 900 using FastOutSlowInEasing
                0.45f at 1350 using FastOutSlowInEasing
                1f at 1900
            }
        ),
        label = "wings"
    )
    val sway by transition.animateFloat(
        initialValue = -2.5f, targetValue = 2.5f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sway"
    )
    Canvas(modifier.size(size)) {
        val w = this.size.width
        drawCircle(halo, radius = w * 0.46f, center = Offset(w / 2f, w / 2f))
        val root = Offset(w * 0.48f, w * 0.96f)
        rotate(sway * 0.7f, pivot = root) {
            stem(root, Offset(w * 0.20f, w * 0.72f), Offset(w * 0.30f, w * 0.84f), w * 0.014f)
            flower(Offset(w * 0.20f, w * 0.70f), w * 0.095f, Lilac)
        }
        rotate(-sway * 0.8f, pivot = root) {
            stem(root, Offset(w * 0.78f, w * 0.78f), Offset(w * 0.66f, w * 0.90f), w * 0.014f)
            flower(Offset(w * 0.79f, w * 0.76f), w * 0.08f, Peach, turn = 20f)
        }
        rotate(sway, pivot = root) {
            val head = Offset(w * 0.45f, w * 0.58f)
            stem(root, head, Offset(w * 0.52f, w * 0.76f), w * 0.02f)
            leaf(Offset(w * 0.49f, w * 0.84f), w * 0.17f, angle = -32f)
            leaf(Offset(w * 0.49f, w * 0.88f), w * 0.15f, angle = 208f)
            flower(head, w * 0.185f, Pink)
            butterfly(Offset(w * 0.54f, w * 0.41f), w * 0.27f, wings, tilt = 18f)
        }
    }
}

/** Short celebrations drawn over the whole app; they outlive the sheet that started them. */
object GardenEffects {
    internal enum class Kind { Butterfly, Bloom }

    internal class Effect(val kind: Kind)

    internal var current by mutableStateOf<Effect?>(null)

    /** A butterfly takes off and flies out of the screen. */
    fun flyButterfly() {
        current = Effect(Kind.Butterfly)
    }

    /** A tiny flower opens low on the screen, gone in under a second; only for the first reminder ever. */
    fun bloomFlowerOnce(context: Context) {
        val prefs = context.getSharedPreferences("garden", Context.MODE_PRIVATE)
        if (prefs.getBoolean("bloomed", false)) return
        prefs.edit().putBoolean("bloomed", true).apply()
        current = Effect(Kind.Bloom)
    }
}

/** Plays [GardenEffects]; put once over the app's content. It never takes a touch. */
@Composable
fun GardenEffectsOverlay() {
    val effect = GardenEffects.current ?: return
    key(effect) {
        val done = { if (GardenEffects.current === effect) GardenEffects.current = null }
        when (effect.kind) {
            GardenEffects.Kind.Butterfly -> FlyingButterfly(done)
            GardenEffects.Kind.Bloom -> BloomingFlower(done)
        }
    }
}

@Composable
private fun FlyingButterfly(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(FLIGHT_MS, easing = LinearEasing))
        onDone()
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        // Up from the star's place to the top end corner, weaving a little on the way.
        val x = size.width * (0.40f + 0.48f * t * t) + sin(t * 3f * PI.toFloat()) * 34.dp.toPx()
        val y = size.height * (0.72f - 0.66f * t) + cos(t * 5f * PI.toFloat()) * 10.dp.toPx()
        val flap = 0.60f + 0.40f * cos(t * FLIGHT_BEATS * 2f * PI.toFloat())
        val alpha = minOf(t / 0.08f, (1f - t) / 0.2f, 1f).coerceIn(0f, 1f)
        butterfly(
            center = Offset(x, y),
            width = 38.dp.toPx() * (1f - 0.25f * t),
            open = flap,
            tilt = 14f + 16f * cos(t * 3f * PI.toFloat()),
            alpha = alpha
        )
    }
}

@Composable
private fun BloomingFlower(onDone: () -> Unit) {
    val open = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        // Quick: anything slower over the list looks as if the app were stuck.
        open.animateTo(1f, tween(BLOOM_MS, easing = FastOutSlowInEasing))
        fade.animateTo(0f, tween(250))
        onDone()
    }
    Canvas(Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height * 0.74f) // just above the toast
        val r = 13.dp.toPx()
        val t = open.value
        val alpha = fade.value
        // Small petals drift outwards as it opens.
        repeat(8) { i ->
            val angle = (i * 45f + 20f) * PI.toFloat() / 180f
            val distance = r * (0.7f + 1.1f * t)
            petalDot(
                center + Offset(cos(angle) * distance, sin(angle) * distance),
                r * 0.13f,
                angle = i * 45f + 110f,
                color = (if (i % 2 == 0) Pink else Lilac).outer.copy(alpha = alpha * t.coerceIn(0f, 1f) * 0.8f)
            )
        }
        flower(center, r * t.coerceAtLeast(0f), Lilac, turn = 36f - 50f * (1f - t), alpha = alpha)
        flower(center, r * 0.82f * t.coerceAtLeast(0f), Pink, turn = -70f * (1f - t), alpha = alpha)
    }
}

/** Where the Home butterfly may sit: the top edges of cards, in root coordinates. */
class ButterflyPerches {
    internal val spots = mutableStateMapOf<String, Offset>()
}

/** Lets the butterfly sit on this element's top edge, [fraction] of the way along it. */
fun Modifier.butterflyPerch(perches: ButterflyPerches, key: String, fraction: Float): Modifier = composed {
    DisposableEffect(perches, key) { onDispose { perches.spots.remove(key) } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    onGloballyPositioned { coordinates ->
        val x = coordinates.size.width * if (rtl) 1f - fraction else fraction
        perches.spots[key] = coordinates.localToRoot(Offset(x, 0f))
    }
}

/**
 * A small butterfly that lives on Home: it sits on [BUTTERFLY_REST], visits another card
 * once or twice, slowly, and then only moves its wings now and then. Touch it and it drops and
 * stays away until the next day. It never takes a touch from the card beneath. Someone new to the app is greeted by it,
 * see [ButterflyWelcome].
 */
@Composable
fun HomeButterfly(perches: ButterflyPerches, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val today = rememberToday()
    val away = remember(today) { GardenDays.isMarked(context, GardenDays.BUTTERFLY_GONE, today) }
    if (!away) key(today) { LivingButterfly(perches, modifier) }
}

@Composable
private fun LivingButterfly(perches: ButterflyPerches, modifier: Modifier) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val statusBar = WindowInsets.statusBars.getTop(density)
    var area by remember { mutableStateOf(IntSize.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var from by remember { mutableStateOf(BUTTERFLY_REST) }
    var to by remember { mutableStateOf(BUTTERFLY_REST) }
    val flight = remember { Animatable(1f) }
    val wings = remember { Animatable(1f) }
    val context = LocalContext.current
    val greeting = remember { Animatable(0f) }
    val hearts = remember { Animatable(0f) }
    var touched by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    val fall = remember { Animatable(0f) }
    val haptic = rememberSoftHaptic()
    if (gone) return

    // Looked up on every frame, so a resting butterfly moves along with a scrolled card.
    fun spot(key: String): Offset? =
        perches.spots[key]?.let { it - origin - Offset(0f, with(density) { 5.dp.toPx() }) }

    /** Where the butterfly is right now; null before the first layout. */
    fun place(): Offset? {
        if (area == IntSize.Zero) return null
        val end = spot(to) ?: spot(BUTTERFLY_REST) ?: return null
        val start = spot(from) ?: end
        val t = flight.value
        val lift = sin(t * PI.toFloat())
        val dp = density.density
        return Offset(
            start.x + (end.x - start.x) * t + sin(t * 4f * PI.toFloat()) * lift * 12 * dp,
            start.y + (end.y - start.y) * t - lift * 26 * dp
        )
    }

    suspend fun flyTo(key: String) {
        flight.snapTo(0f)
        from = to
        to = key
        flight.animateTo(1f, tween(HOP_MS, easing = FastOutSlowInEasing))
    }

    suspend fun flap() {
        wings.animateTo(0.35f, tween(260, easing = FastOutSlowInEasing))
        wings.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }

    // Touching it starts this over, which stops whatever it was doing.
    LaunchedEffect(perches, touched) {
        if (touched) {
            ButterflyWelcome.setPending(context, false)
            GardenDays.mark(context, GardenDays.BUTTERFLY_GONE, LocalDate.now().toEpochDay())
            hearts.snapTo(0f)
            greeting.snapTo(0f)
            fall.animateTo(1f, tween(FALL_MS, easing = LinearEasing))
            gone = true
            return@LaunchedEffect
        }
        if (ButterflyWelcome.isPending(context)) {
            delay(900)
            launch { greeting.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
            launch { hearts.animateTo(1f, tween(WELCOME_MS, easing = LinearEasing)) }
            repeat(WELCOME_MS / 800) {
                wings.animateTo(0.4f, tween(300, easing = FastOutSlowInEasing))
                wings.animateTo(1f, tween(400, easing = FastOutSlowInEasing))
                delay(100)
            }
            greeting.animateTo(0f, tween(300))
            // Only once it has been seen: Home may have been left for the setup screen halfway.
            ButterflyWelcome.setPending(context, false)
        }
        // Animations turned off in the system settings: it just stays in its place.
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        // One or two calm outings to another card and back, then it stays.
        repeat(Random.nextInt(1, 3)) {
            repeat(3) {
                delay(Random.nextLong(2000, 3500))
                flap()
            }
            perches.spots.keys.filter { key ->
                key != BUTTERFLY_REST && spot(key)?.let { it.y > statusBar && it.y < area.height } == true
            }.randomOrNull()?.let { flyTo(it) }
            repeat(2) {
                delay(Random.nextLong(2000, 3000))
                flap()
            }
            if (to != BUTTERFLY_REST) flyTo(BUTTERFLY_REST)
        }
        while (true) {
            delay(Random.nextLong(2500, 6000))
            flap()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { area = it.size; origin = it.positionInRoot() }
            .then(WatchTouches { at ->
                val reach = with(density) { 18.dp.toPx() }
                if (!touched && place()?.let { (it - at).getDistance() <= reach } == true) {
                    haptic()
                    touched = true
                }
            })
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = place() ?: return@Canvas
            val down = fall.value
            if (down > 0f) {
                // Wings fold, then it spins down like a petal and fades.
                butterfly(
                    center = center + Offset(
                        sin(down * 3f * PI.toFloat()) * 16.dp.toPx(),
                        down * down * 190.dp.toPx()
                    ),
                    width = 28.dp.toPx(),
                    open = (1f - down * 3f).coerceAtLeast(0.2f),
                    tilt = 16f + down * 400f,
                    alpha = ((1f - down) / 0.45f).coerceIn(0f, 1f)
                )
                return@Canvas
            }
            val t = flight.value
            val lift = sin(t * PI.toFloat())
            risingHearts(center, hearts.value)
            // Leans into the direction of flight, and sits a little askew.
            val way = (spot(to)?.x ?: center.x) - (spot(from)?.x ?: center.x)
            val lean = (way / size.width.coerceAtLeast(1f)).coerceIn(-1f, 1f) * 55f
            butterfly(
                center = center,
                width = 28.dp.toPx() + 14.dp.toPx() * greeting.value,
                open = if (t < 1f) 0.62f + 0.38f * cos(t * HOP_BEATS * 2f * PI.toFloat()) else wings.value,
                tilt = 16f * (1f - lift) + lean * lift
            )
        }
        if (greeting.value > 0f) {
            GardenLabel(
                text = stringResource(R.string.home_butterfly_welcome),
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val label = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            // Beside the butterfly, on the side with more room.
                            place()?.let { at ->
                                val gap = 24.dp.toPx()
                                val x = if (at.x > constraints.maxWidth / 2f) at.x - gap - label.width else at.x + gap
                                label.place(x.toInt(), (at.y - label.height / 2f).toInt())
                            }
                        }
                    }
                    .graphicsLayer {
                        val shown = greeting.value
                        alpha = shown.coerceIn(0f, 1f)
                        scaleX = 0.6f + 0.4f * shown
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(if (rtl) 0f else 1f, 0.5f)
                    }
            )
        }
    }
}

/**
 * Whether Home's butterfly still has to say welcome. Set when the first-run steps are finished, so
 * only someone new to the app is greeted, once; an update never greets.
 */
object ButterflyWelcome {
    private const val PREFS = "home_butterfly"
    private const val PENDING = "welcome_pending"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isPending(context: Context): Boolean = prefs(context).getBoolean(PENDING, false)

    fun setPending(context: Context, pending: Boolean) =
        prefs(context).edit().putBoolean(PENDING, pending).apply()
}

/** Today as an epoch day, looked up again whenever the app comes back to the front. */
@Composable
private fun rememberToday(): Long {
    var today by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now().toEpochDay()
        onPauseOrDispose { }
    }
    return today
}

/** Remembers the day something in the garden last happened, for things that happen once a day. */
private object GardenDays {
    const val BUTTERFLY_GONE = "butterfly_gone_day"
    const val PETALS = "petals_day"

    private fun prefs(context: Context) = context.getSharedPreferences("garden", Context.MODE_PRIVATE)

    fun isMarked(context: Context, key: String, day: Long): Boolean = prefs(context).getLong(key, -1L) == day

    fun mark(context: Context, key: String, day: Long) = prefs(context).edit().putLong(key, day).apply()
}

/** One petal of [PetalFall]; places are fractions of the screen, times fractions of the whole fall. */
private class FallingPetal(random: Random) {
    val x = random.nextFloat()
    val start = random.nextFloat() * 0.5f
    val time = 0.36f + random.nextFloat() * 0.14f
    val size = 5f + random.nextFloat() * 4f
    val sway = 10f + random.nextFloat() * 18f
    val phase = random.nextFloat() * 2f * PI.toFloat()
    val turn = (if (random.nextBoolean()) 1f else -1f) * (200f + random.nextFloat() * 260f)
    val color = if (random.nextInt(3) == 0) Color(0xFFFFB7CF) else Pink.outer
}

/**
 * Pink petals drift down History like snow, once a day, when [savedToday] has reached
 * [PETAL_MILESTONE], and a label says so. Nothing here takes a touch.
 */
@Composable
fun PetalFall(savedToday: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val today = rememberToday()
    var done by remember(today) { mutableStateOf(GardenDays.isMarked(context, GardenDays.PETALS, today)) }
    if (done || savedToday < PETAL_MILESTONE) return
    key(today) {
        FallingPetals(stringResource(R.string.history_petals_milestone, PETAL_MILESTONE), modifier, startAfter = 500L) {
            GardenDays.mark(context, GardenDays.PETALS, today)
            done = true
        }
    }
}

/**
 * The same petals once on Home: for someone new, along with the butterfly's welcome, and for someone
 * who updated the app, with a label that says so. See [HomePetals].
 */
@Composable
fun HomePetalFall(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf(HomePetals.pending(context)) }
    val label = when (pending) {
        HomePetals.Reason.None -> return
        HomePetals.Reason.Welcome -> null
        HomePetals.Reason.Updated -> stringResource(R.string.home_app_updated)
    }
    // Waits for the launch intro to clear.
    FallingPetals(label, modifier, startAfter = 1500L) {
        HomePetals.set(context, HomePetals.Reason.None)
        pending = HomePetals.Reason.None
    }
}

/** Which petal fall Home still owes. It is kept until the petals have fallen to the end. */
object HomePetals {
    enum class Reason { Welcome, Updated, None }

    // Nothing stored means the app was set up before this version: an update. Another release is
    // celebrated by giving this key a new name, see [set] in the first-run steps.
    private const val KEY = "home_petals"

    private fun prefs(context: Context) = context.getSharedPreferences("garden", Context.MODE_PRIVATE)

    fun pending(context: Context): Reason =
        prefs(context).getString(KEY, null)?.let { saved -> Reason.entries.firstOrNull { it.name == saved } } ?: Reason.Updated

    fun set(context: Context, reason: Reason) = prefs(context).edit().putString(KEY, reason.name).apply()
}

@Composable
private fun FallingPetals(text: String?, modifier: Modifier, startAfter: Long, onDone: () -> Unit) {
    val petals = remember { List(PETALS) { FallingPetal(Random) } }
    val progress = remember { Animatable(0f) }
    val label = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(startAfter)
        launch {
            label.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
            delay(PETALS_LABEL_MS)
            label.animateTo(0f, tween(400))
        }
        progress.animateTo(1f, tween(PETALS_MS, easing = LinearEasing))
        onDone()
    }
    Canvas(modifier.fillMaxSize()) {
        petals.forEach { petal ->
            val t = (progress.value - petal.start) / petal.time
            if (t <= 0f || t >= 1f) return@forEach
            val r = petal.size.dp.toPx()
            val center = Offset(
                petal.x * size.width + sin(t * 3f * PI.toFloat() + petal.phase) * petal.sway.dp.toPx(),
                -r + (size.height + 2f * r) * t
            )
            fallingPetal(center, r, petal.turn * t, flutter = cos(t * 5f * PI.toFloat() + petal.phase), petal.color)
        }
    }
    if (text != null && label.value > 0f) {
        // In the upper part: an expanded banner ad covers the lower half for free accounts.
        Box(modifier.fillMaxSize(), contentAlignment = BiasAlignment(0f, -0.35f)) {
            GardenLabel(text, Modifier.graphicsLayer {
                alpha = label.value.coerceIn(0f, 1f)
                scaleX = 0.6f + 0.4f * label.value
                scaleY = scaleX
            })
        }
    }
}

/** The pink-to-purple label the garden speaks with. */
@Composable
private fun GardenLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = modifier
            .background(Brush.horizontalGradient(listOf(Color(0xFFD9568A), Color(0xFF8457D9))), CircleShape)
            .padding(horizontal = 18.dp, vertical = 8.dp)
    )
}

/** Reports where a finger lands but leaves the touch to what lies beneath, so every card still works. */
private data class WatchTouches(val onDown: (Offset) -> Unit) : ModifierNodeElement<WatchTouchesNode>() {
    override fun create() = WatchTouchesNode(onDown)
    override fun update(node: WatchTouchesNode) {
        node.onDown = onDown
    }
}

private class WatchTouchesNode(var onDown: (Offset) -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Initial) return
        pointerEvent.changes.firstOrNull { it.changedToDownIgnoreConsumed() }?.let { onDown(it.position) }
    }

    override fun onCancelPointerInput() = Unit

    override fun sharePointerInputWithSiblings() = true
}

/** Little hearts let go one after another around [from], drifting up and fading; [t] runs 0 to 1. */
private fun DrawScope.risingHearts(from: Offset, t: Float) {
    if (t <= 0f || t >= 1f) return
    val u = 1.dp.toPx()
    repeat(HEARTS) { i ->
        val own = (t - i * 0.055f) / 0.45f
        if (own > 0f && own < 1f) {
            val side = if (i % 2 == 0) 1f else -1f
            val spread = side * (22f + (i * 17) % 50) * u
            val x = from.x + spread * (0.35f + 0.65f * own) + sin(own * 2f * PI.toFloat() + i) * 6 * u
            val y = from.y - own * (80f + (i * 23) % 60) * u
            heart(
                Offset(x, y),
                (6f + (i * 5) % 6) * u * minOf(own / 0.15f, 1f),
                HeartColors[i % HeartColors.size].copy(alpha = minOf((1f - own) / 0.4f, 1f)),
                tilt = side * 14f
            )
        }
    }
}

private fun DrawScope.heart(center: Offset, r: Float, color: Color, tilt: Float) {
    val path = Path().apply {
        moveTo(0f, r)
        cubicTo(-1.5f * r, 0f, -1.05f * r, -1.05f * r, -0.5f * r, -0.95f * r)
        cubicTo(-0.2f * r, -0.9f * r, 0f, -0.65f * r, 0f, -0.45f * r)
        cubicTo(0f, -0.65f * r, 0.2f * r, -0.9f * r, 0.5f * r, -0.95f * r)
        cubicTo(1.05f * r, -1.05f * r, 1.5f * r, 0f, 0f, r)
        close()
    }
    translate(center.x, center.y) { rotate(tilt, pivot = Offset.Zero) { drawPath(path, color) } }
}

private val HeartColors = listOf(Color(0xFFF0527E), Color(0xFFFF8FB1), Color(0xFFB77BF0))
private const val HEARTS = 11
private const val WELCOME_MS = 4000
private const val FALL_MS = 1300

/** The perch it starts from and settles on: Home's status card. */
const val BUTTERFLY_REST = "status"
private const val HOP_MS = 4200
private const val HOP_BEATS = 12f

private const val BLOOM_MS = 450
private const val PETAL_MILESTONE = 100
private const val PETALS = 36
private const val PETALS_MS = 9000
private const val PETALS_LABEL_MS = 5000L
private const val FLIGHT_MS = 1900
private const val FLIGHT_BEATS = 8f

/**
 * A butterfly seen from above, [width] wide with the wings flat. [open] is how flat they are:
 * 1 fully open, towards 0 folded up.
 */
internal fun DrawScope.butterfly(center: Offset, width: Float, open: Float, tilt: Float = 0f, alpha: Float = 1f) {
    if (alpha <= 0f) return
    // The shape is laid out on a 100-unit square around (0, 0).
    val u = width / 100f
    val foreWing = Path().apply {
        moveTo(1f * u, -8f * u)
        cubicTo(8f * u, -30f * u, 28f * u, -46f * u, 44f * u, -42f * u)
        cubicTo(54f * u, -39f * u, 50f * u, -22f * u, 43f * u, -10f * u)
        cubicTo(37f * u, 0f, 18f * u, 4f * u, 1f * u, 2f * u)
        close()
    }
    val hindWing = Path().apply {
        moveTo(1f * u, 0f)
        cubicTo(14f * u, 0f, 34f * u, 2f * u, 37f * u, 14f * u)
        cubicTo(40f * u, 26f * u, 30f * u, 34f * u, 24f * u, 34f * u)
        // A short tail, like a swallowtail's.
        cubicTo(23f * u, 40f * u, 20f * u, 45f * u, 17f * u, 44f * u)
        cubicTo(14f * u, 42f * u, 16f * u, 36f * u, 14f * u, 31f * u)
        cubicTo(7f * u, 25f * u, 3f * u, 14f * u, 1f * u, 8f * u)
        close()
    }
    val foreFill = Brush.radialGradient(
        0f to Color(0xFFFFE3F0), 0.35f to Color(0xFFE79BF2), 0.72f to Color(0xFF8E6BF2), 1f to Color(0xFF4B3BC4),
        center = Offset(2f * u, -4f * u), radius = 60f * u
    )
    val hindFill = Brush.radialGradient(
        0f to Color(0xFFFFF0C2), 0.4f to Color(0xFFFFA9B8), 0.8f to Color(0xFFD86BD0), 1f to Color(0xFF7B4BD6),
        center = Offset(2f * u, 4f * u), radius = 46f * u
    )
    val edge = Stroke(width = 2.2f * u)
    val vein = WingEdge.copy(alpha = 0.35f * alpha)
    translate(center.x, center.y) {
        rotate(tilt, pivot = Offset.Zero) {
            for (side in intArrayOf(-1, 1)) {
                withTransform({ scale(side * open.coerceIn(0.12f, 1f), 1f, pivot = Offset.Zero) }) {
                    drawPath(hindWing, hindFill, alpha = alpha)
                    drawPath(hindWing, WingEdge, alpha = alpha, style = edge)
                    drawPath(foreWing, foreFill, alpha = alpha)
                    for (tip in FORE_VEINS) {
                        drawLine(vein, Offset(3f * u, -4f * u), Offset(tip.x * u, tip.y * u), 0.9f * u, StrokeCap.Round)
                    }
                    for (tip in HIND_VEINS) {
                        drawLine(vein, Offset(3f * u, 4f * u), Offset(tip.x * u, tip.y * u), 0.9f * u, StrokeCap.Round)
                    }
                    drawPath(foreWing, WingEdge, alpha = alpha, style = edge)
                    for (dot in WING_DOTS) {
                        drawCircle(Color.White, 1.5f * u, Offset(dot.x * u, dot.y * u), alpha = 0.9f * alpha)
                    }
                    drawCircle(Color(0xFFFFE08A), 3.4f * u, Offset(24f * u, 20f * u), alpha = alpha)
                    drawCircle(WingEdge, 1.7f * u, Offset(24f * u, 20f * u), alpha = alpha)
                }
                val antenna = Path().apply {
                    moveTo(side * 0.8f * u, -15f * u)
                    quadraticTo(side * 3f * u, -28f * u, side * 11f * u, -33f * u)
                }
                drawPath(antenna, WingEdge, alpha = alpha, style = Stroke(1.2f * u, cap = StrokeCap.Round))
                drawCircle(WingEdge, 1.6f * u, Offset(side * 11f * u, -33f * u), alpha = alpha)
            }
            drawOval(WingEdge, Offset(-2.2f * u, -2f * u), Size(4.4f * u, 26f * u), alpha = alpha)
            drawOval(WingEdge, Offset(-2.9f * u, -11f * u), Size(5.8f * u, 13f * u), alpha = alpha)
            drawCircle(WingEdge, 3f * u, Offset(0f, -13f * u), alpha = alpha)
        }
    }
}

private val FORE_VEINS = listOf(Offset(40f, -37f), Offset(45f, -26f), Offset(39f, -11f))
private val HIND_VEINS = listOf(Offset(33f, 13f), Offset(22f, 30f))
private val WING_DOTS = listOf(
    Offset(43f, -36.5f), Offset(46f, -29f), Offset(44f, -21f), Offset(40f, -13f), Offset(33.5f, 14f), Offset(32.5f, 23f)
)

/** A five-petal flower of radius [r]. */
internal fun DrawScope.flower(center: Offset, r: Float, colors: PetalColors, turn: Float = 0f, alpha: Float = 1f) {
    if (r <= 0f || alpha <= 0f) return
    // Rounded, with the small notch of a cherry blossom at the tip.
    val petal = Path().apply {
        moveTo(0f, 0f)
        cubicTo(-0.62f * r, -0.30f * r, -0.50f * r, -1.02f * r, -0.12f * r, -1f * r)
        quadraticTo(-0.03f * r, -0.98f * r, 0f, -0.90f * r)
        quadraticTo(0.03f * r, -0.98f * r, 0.12f * r, -1f * r)
        cubicTo(0.50f * r, -1.02f * r, 0.62f * r, -0.30f * r, 0f, 0f)
        close()
    }
    val fill = Brush.radialGradient(listOf(colors.outer, colors.inner, colors.outer), center = Offset.Zero, radius = r * 1.15f)
    translate(center.x, center.y) {
        repeat(5) { i ->
            rotate(turn + i * 72f, pivot = Offset.Zero) {
                drawPath(petal, fill, alpha = alpha)
                drawPath(petal, colors.outer, alpha = alpha * 0.7f, style = Stroke(r * 0.03f))
            }
        }
        repeat(10) { i ->
            val angle = (turn + i * 36f) * PI.toFloat() / 180f
            val tip = Offset(cos(angle) * r * 0.36f, sin(angle) * r * 0.36f)
            drawLine(Color(0xFFE9A23B), Offset.Zero, tip, r * 0.025f, alpha = alpha)
            drawCircle(Color(0xFFF5B63F), r * 0.045f, tip, alpha = alpha)
        }
        drawCircle(Color(0xFFFFD257), r * 0.17f, Offset.Zero, alpha = alpha)
    }
}

internal fun DrawScope.stem(from: Offset, to: Offset, bend: Offset, width: Float) {
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(bend.x, bend.y, to.x, to.y)
    }
    drawPath(path, LeafDark, style = Stroke(width, cap = StrokeCap.Round))
}

/** A leaf growing from [base] towards [angle] (degrees, 0 = end side, clockwise). */
internal fun DrawScope.leaf(base: Offset, length: Float, angle: Float, alpha: Float = 1f) {
    val path = Path().apply {
        moveTo(0f, 0f)
        quadraticTo(length * 0.45f, -length * 0.38f, length, 0f)
        quadraticTo(length * 0.45f, length * 0.30f, 0f, 0f)
        close()
    }
    translate(base.x, base.y) {
        rotate(angle, pivot = Offset.Zero) {
            drawPath(path, Brush.linearGradient(listOf(LeafDark, LeafLight), Offset.Zero, Offset(length, 0f)), alpha = alpha)
            drawLine(LeafDark, Offset.Zero, Offset(length * 0.85f, 0f), length * 0.03f, alpha = alpha * 0.6f)
        }
    }
}

/** A cherry petal with a small notch at its tip; [flutter] (-1..1) turns it edge-on and back. */
private fun DrawScope.fallingPetal(center: Offset, r: Float, angle: Float, flutter: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + r)
        cubicTo(center.x - r * 1.1f, center.y + r * 0.2f, center.x - r * 0.8f, center.y - r, center.x - r * 0.2f, center.y - r)
        lineTo(center.x, center.y - r * 0.7f)
        lineTo(center.x + r * 0.2f, center.y - r)
        cubicTo(center.x + r * 0.8f, center.y - r, center.x + r * 1.1f, center.y + r * 0.2f, center.x, center.y + r)
        close()
    }
    withTransform({
        rotate(angle, pivot = center)
        scale(0.35f + 0.65f * kotlin.math.abs(flutter), 1f, pivot = center)
    }) { drawPath(path, color.copy(alpha = 0.85f)) }
}

private fun DrawScope.petalDot(center: Offset, r: Float, angle: Float, color: Color) {
    rotate(angle, pivot = center) {
        drawOval(color, Offset(center.x - r, center.y - r * 0.55f), Size(r * 2f, r * 1.1f))
    }
}
