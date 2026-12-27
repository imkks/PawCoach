package com.krish.pawcoach.ui.art

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.krish.pawcoach.ui.theme.PawColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class PawIconName {
    Today, Train, Dog, Care, Tools, Walk, Clicker, Whistle, Search, Lock,
    Check, Star, Flame, Bell, Settings, Back, Play, Pause, Plus, Minus,
    Timer, Calendar, Book, Trophy, ChevronRight, Close, Heart, Sound, Moon,
    Download, Upload, Trash, Sparkle, Target, Chart
}

// ---------------------------------------------------------------------------
// Visual specificity (Lane D). One happy dog cannot illustrate biting, a
// breed guide and a trick lesson. Every illustration now carries a mood
// (face, ears, tail, motion), a context (backdrop, accessory) and one
// quiet motif drawn from the subject itself — a shield for biting, sound
// arcs for barking, a bowl for feeding. No words added; the picture says
// which problem this is before the title is read.
// ---------------------------------------------------------------------------

/** Face/ears/tail/motion register. Serious never smiles, wags or blushes. */
enum class DogMood { Joyful, Focused, Calm, Serious, Resting }

/** Where the illustration sits; sets backdrop shape and accessory. */
enum class ArtContext { Lesson, Solver, Breed, Course, Article, Health, Celebration, Empty, Profile }

/** One subject glyph in the backdrop corner. None = the dog is the subject. */
enum class ArtMotif {
    None, Sound, Door, Leash, Bowl, Ball, Moon, Heart, Shield, PawTrail, Book, Target,
    // Lane E: the subjects Lane D's twelve glyphs could not say — grooming
    // articles wore a book, certificates wore a book, chewing wore a bowl,
    // humping wore nothing, and every empty state wore the same moonless dog.
    Brush, Ribbon, House, Hand, Friends, Bone, Cross, Search, Chart, Camera, Box
}

/** Stable, well-spread seed for an id/title (hashCode clusters by prefix). */
fun artSeedFor(key: String): Int {
    var hash = -375076303 // FNV-1a offset basis, as signed Int
    for (ch in key.lowercase()) {
        hash = hash xor ch.code
        hash *= 16777619
    }
    return hash
}

private fun String.hasAny(vararg words: String): Boolean = words.any { contains(it) }

/**
 * Mood from the subject's own words. Safety subjects (biting, reactivity,
 * anxiety) are Serious; nuisance behaviours are Calm — the dog in the
 * picture is the state the owner is working toward, not the problem.
 */
fun artMoodFor(text: String, context: ArtContext = ArtContext.Lesson): DogMood {
    val t = text.lowercase()
    return when {
        // A tick-bite article is health reading, not a biting solver:
        // the word "bite" must not put a worried dog on vaccination.
        (context == ArtContext.Health ||
            (context == ArtContext.Article &&
                t.hasAny("vaccin", "tick", "flea", "worm", "deworm", "vet"))) &&
            !t.hasAny("aggress", "biting") -> DogMood.Calm
        t.hasAny(
            "biting", "bite", "nip", "mouthing", "aggress", "growl", "snap", "guard",
            "reactiv", "fear", "anxiet", "anxious", "separation", "home alone",
            "territorial", "safety", "emergency"
        ) -> DogMood.Serious
        // "Calm" in a title is the goal state with eyes open ("Calm at
        // the Front Door"), not sleep — it lives in the Calm list below.
        t.hasAny("sleep", "settle", "rest", "relax", "quiet", "crate", "massage") ->
            DogMood.Resting
        t.hasAny(
            "bark", "pull", "jump", "chew", "steal", "toilet", "potty",
            "accident", "dig", "hump", "health", "vet", "pain", "sick",
            "vaccin", "tick", "worm", "feeding", "food", "calm", "muzzle",
            "groom", "brush", "bath", "hygiene"
        ) -> DogMood.Calm
        t.hasAny(
            "trick", "game", "play", "fetch", "celebrat", "complete",
            "meet your dog", "welcome", "puppy", "social", "bonding",
            "love", "circus", "frisbee"
        ) -> DogMood.Joyful
        // Looking-for-it states: search misses, quizzes, hand signals.
        t.hasAny(
            "search", "matches", "not found", "quiz", "exam",
            "certificate", "hand signal", "deaf"
        ) -> DogMood.Focused
        else -> when (context) {
            ArtContext.Solver, ArtContext.Health -> DogMood.Calm
            ArtContext.Celebration, ArtContext.Profile -> DogMood.Joyful
            ArtContext.Empty -> DogMood.Resting
            else -> DogMood.Focused
        }
    }
}

/**
 * Subject glyph from the same words; breed/profile need none.
 * Order is the specificity: doorbell before barking (the door is the
 * trigger), home-alone before anxiety (the moon, not a shield), health
 * before bite ("tick bites" is a cross), barking before reactivity
 * (sound arcs say which reactivity), chewing before food (a bone).
 */
fun artMotifFor(text: String, context: ArtContext = ArtContext.Lesson): ArtMotif {
    val t = text.lowercase()
    return when {
        // " door", not "door": "Take it Outdoors" is a pulling solver.
        t.hasAny("doorbell", " door", "visitor", "guest") -> ArtMotif.Door
        t.hasAny(
            "separation", "home alone", "crate", "sleep", "settle",
            "relax", "massage", "quiet"
        ) -> ArtMotif.Moon
        t.hasAny("vaccin", "tick", "flea", "worm", "deworm", "vet", "health") ->
            ArtMotif.Cross
        t.hasAny(
            "biting", "bite", "nip", "mouthing", "aggress", "growl", "snap",
            "guard", "muzzle", "safety", "safe", "emergency"
        ) -> ArtMotif.Shield
        t.hasAny("bark", "whistle", "audio", "music", "noise", "sound") ->
            ArtMotif.Sound
        t.hasAny("reactiv", "fear", "anxiet", "territorial") -> ArtMotif.Shield
        t.hasAny("leash", "pull", "walk", "heel") -> ArtMotif.Leash
        t.hasAny("chew", "bone") -> ArtMotif.Bone
        t.hasAny(
            "food", "feed", "treat", "bowl", "steal", "nutrition",
            "beggar", "begging"
        ) -> ArtMotif.Bowl
        t.hasAny("groom", "brush", "bath", "hygiene", "nail", "coat") ->
            ArtMotif.Brush
        t.hasAny("certificate", "exam", "quiz", "graduate", "complete") ->
            ArtMotif.Ribbon
        t.hasAny("hand signal", "signals", "deaf", "touch", "high five") ->
            ArtMotif.Hand
        t.hasAny(
            "adopt", "first days", "new dog", "welcome", "intro",
            "home preparation", "house"
        ) -> ArtMotif.House
        t.hasAny("social", "introduce", "friends", "children", "playdate") ->
            ArtMotif.Friends
        t.hasAny(
            "love", "bonding", "licking", "kiss", "hug", "trust", "emotions",
            "good dog", "favourite",
            "favorite", "heart", "meet your dog", "no dog"
        ) -> ArtMotif.Heart
        t.hasAny(
            "fetch", "frisbee", "trick", "circus", "spin", "roll over",
            "bow", "game", "play", "ball"
        ) -> ArtMotif.Ball
        t.hasAny(
            "search", "matches", "not found", "nothing", "find it", "signs",
            "hide", "sniff", "nose"
        ) -> ArtMotif.Search
        t.hasAny("trend", "weight", "progress", "chart") -> ArtMotif.Chart
        t.hasAny("moment", "photo", "camera") -> ArtMotif.Camera
        t.hasAny("pack", "collection", "download", "import") -> ArtMotif.Box
        t.hasAny(
            "name", "focus", "attention", "look", "recall", "come",
            "sit", "stay", "down", "wait", "place", "hump",
            "jumping up", "jump up", "target", "leave it", "drop it", "plan", "stage"
        ) -> ArtMotif.Target
        t.hasAny("entries", "journal", "log above", "tips", "rules") -> ArtMotif.Book
        t.hasAny(
            "toilet", "potty", "accident", "transport", "travel",
            "swim", "forest", "ride"
        ) -> ArtMotif.PawTrail
        context == ArtContext.Article -> ArtMotif.Book
        context == ArtContext.Health -> ArtMotif.Cross
        context == ArtContext.Course -> ArtMotif.Target
        context == ArtContext.Lesson -> ArtMotif.PawTrail
        context == ArtContext.Empty -> ArtMotif.PawTrail
        else -> ArtMotif.None
    }
}

// ---------------------------------------------------------------------------
// Icon drawing helpers. Everything is authored on a 24x24 grid, stroke-based,
// round caps/joins, one consistent weight — so the set reads as one family at
// any size. `u` is the scale factor from grid units to pixels.
// ---------------------------------------------------------------------------

private class Pen(val scope: DrawScope, val tint: Color) {
    val u: Float = scope.size.minDimension / 24f
    val sw: Float = 1.9f * u
    private val ox: Float = (scope.size.width - 24f * u) / 2f
    private val oy: Float = (scope.size.height - 24f * u) / 2f

    fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = sw, color: Color = tint) {
        scope.drawLine(color, p(x1, y1), p(x2, y2), strokeWidth = width, cap = StrokeCap.Round)
    }

    fun circle(cx: Float, cy: Float, r: Float, filled: Boolean = false, color: Color = tint) {
        if (filled) scope.drawCircle(color, r * u, p(cx, cy))
        else scope.drawCircle(color, r * u, p(cx, cy), style = Stroke(sw, cap = StrokeCap.Round))
    }

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, filled: Boolean = false, color: Color = tint) {
        val topLeft = p(cx - rx, cy - ry)
        val sz = Size(rx * 2f * u, ry * 2f * u)
        if (filled) scope.drawOval(color, topLeft, sz)
        else scope.drawOval(color, topLeft, sz, style = Stroke(sw, cap = StrokeCap.Round))
    }

    fun roundRect(x: Float, y: Float, w: Float, h: Float, r: Float, filled: Boolean = false, color: Color = tint) {
        if (filled) {
            scope.drawRoundRect(color, p(x, y), Size(w * u, h * u), CornerRadius(r * u, r * u))
        } else {
            scope.drawRoundRect(
                color, p(x, y), Size(w * u, h * u), CornerRadius(r * u, r * u),
                style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float, color: Color = tint) {
        scope.drawArc(
            color = color, startAngle = start, sweepAngle = sweep, useCenter = false,
            topLeft = p(cx - r, cy - r), size = Size(r * 2f * u, r * 2f * u),
            style = Stroke(sw, cap = StrokeCap.Round)
        )
    }

    /** Stroke (or fill) a path authored in grid coordinates. */
    fun path(filled: Boolean = false, color: Color = tint, build: Pen.(Path) -> Unit) {
        val path = Path().apply { this@Pen.build(this) }
        if (filled) scope.drawPath(path, color)
        else scope.drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    fun move(path: Path, x: Float, y: Float) = path.moveTo(p(x, y).x, p(x, y).y)
    fun to(path: Path, x: Float, y: Float) = path.lineTo(p(x, y).x, p(x, y).y)
    fun curve(path: Path, cx1: Float, cy1: Float, cx2: Float, cy2: Float, x: Float, y: Float) =
        path.cubicTo(p(cx1, cy1).x, p(cx1, cy1).y, p(cx2, cy2).x, p(cx2, cy2).y, p(x, y).x, p(x, y).y)
}

private fun DrawScope.drawPawIcon(name: PawIconName, tint: Color) {
    val pen = Pen(this, tint)
    with(pen) {
        when (name) {
            PawIconName.Today -> { // calendar with a proud dot for today
                roundRect(3.5f, 5f, 17f, 15.5f, 3f)
                line(3.5f, 9.5f, 20.5f, 9.5f)
                line(7.5f, 3f, 7.5f, 6.5f); line(16.5f, 3f, 16.5f, 6.5f)
                circle(12f, 14.8f, 2.1f, filled = true)
            }
            PawIconName.Train -> { // graduation cap
                path {
                    move(it, 12f, 5f); to(it, 21.5f, 9.5f); to(it, 12f, 14f); to(it, 2.5f, 9.5f); it.close()
                }
                path {
                    move(it, 6.5f, 11.8f); curve(it, 6.5f, 15.5f, 9f, 17.5f, 12f, 17.5f)
                    curve(it, 15f, 17.5f, 17.5f, 15.5f, 17.5f, 11.8f)
                }
                line(21.5f, 9.5f, 21.5f, 15f)
                circle(21.5f, 17f, 1.1f, filled = true)
            }
            PawIconName.Dog -> { // paw
                ellipse(12f, 15.6f, 4.6f, 3.9f)
                ellipse(5.2f, 10.6f, 1.9f, 2.5f)
                ellipse(9.2f, 7.2f, 2f, 2.7f)
                ellipse(14.8f, 7.2f, 2f, 2.7f)
                ellipse(18.8f, 10.6f, 1.9f, 2.5f)
            }
            PawIconName.Care -> heartPath(pen)
            PawIconName.Tools -> { // wrench + screwdriver, crossed
                path {
                    move(it, 14.8f, 4.2f)
                    curve(it, 12.6f, 4.6f, 11f, 6.6f, 11.2f, 9f)
                    to(it, 4.6f, 15.6f)
                    curve(it, 3.6f, 16.6f, 3.6f, 18.4f, 4.6f, 19.4f)
                    curve(it, 5.6f, 20.4f, 7.4f, 20.4f, 8.4f, 19.4f)
                    to(it, 15f, 12.8f)
                    curve(it, 17.4f, 13f, 19.4f, 11.4f, 19.8f, 9.2f)
                    to(it, 16.6f, 12.4f); to(it, 13.4f, 9.2f); to(it, 16.6f, 6f)
                    curve(it, 16f, 5.1f, 15.4f, 4.5f, 14.8f, 4.2f)
                    it.close()
                }
            }
            PawIconName.Walk -> { // person mid-stride, leash arm forward
                circle(13.5f, 4.6f, 2.2f)
                line(13f, 7.5f, 11.5f, 13f)
                line(12.4f, 9.5f, 16.5f, 11.5f) // arm forward (leash hand)
                line(12.4f, 9.5f, 9f, 12f)      // arm back
                line(11.5f, 13f, 14.5f, 16.5f); line(14.5f, 16.5f, 14.2f, 20.5f)
                line(11.5f, 13f, 8.2f, 16f); line(8.2f, 16f, 6.2f, 20f)
            }
            PawIconName.Clicker -> { // clicker box, button, sound arcs
                roundRect(4f, 9f, 11f, 10f, 3.5f)
                circle(9.5f, 14f, 2.4f, filled = true)
                arc(9.5f, 14f, 7.6f, -52f, 52f)
                arc(9.5f, 14f, 10.4f, -46f, 46f)
            }
            PawIconName.Whistle -> {
                path {
                    move(it, 3f, 8.5f); to(it, 12.5f, 8.5f)
                    curve(it, 16.5f, 8.5f, 20f, 11f, 20f, 14.5f)
                    curve(it, 20f, 18f, 17f, 20.5f, 13.5f, 20.5f)
                    curve(it, 10f, 20.5f, 7.5f, 18.2f, 7.5f, 15f)
                    to(it, 7.5f, 12.5f); to(it, 3f, 12.5f); it.close()
                }
                circle(14f, 15.2f, 2.2f)
                line(7.5f, 12.5f, 12.5f, 12.5f)
            }
            PawIconName.Search -> {
                circle(10.5f, 10.5f, 6.5f)
                line(15.4f, 15.4f, 20.5f, 20.5f, width = sw * 1.15f)
            }
            PawIconName.Lock -> {
                roundRect(5f, 10.5f, 14f, 9.5f, 2.8f)
                arc(12f, 10.5f, 4.6f, 180f, 180f)
                circle(12f, 14.6f, 1.5f, filled = true)
                line(12f, 15.6f, 12f, 17.4f)
            }
            PawIconName.Check -> path {
                move(it, 4.5f, 12.8f); to(it, 9.8f, 18f); to(it, 19.5f, 6.5f)
            }
            PawIconName.Star -> starPath(pen, 12f, 12.2f, 8.6f, 3.9f)
            PawIconName.Flame -> flamePath(pen, filled = false)
            PawIconName.Bell -> {
                path {
                    move(it, 6f, 16.5f)
                    curve(it, 7.5f, 14.5f, 8f, 12f, 8f, 9.5f)
                    curve(it, 8f, 6.2f, 9.8f, 4f, 12f, 4f)
                    curve(it, 14.2f, 4f, 16f, 6.2f, 16f, 9.5f)
                    curve(it, 16f, 12f, 16.5f, 14.5f, 18f, 16.5f)
                    it.close()
                }
                line(4.5f, 16.5f, 19.5f, 16.5f)
                arc(12f, 16.8f, 2.6f, 15f, 150f)
            }
            PawIconName.Settings -> {
                circle(12f, 12f, 3.2f)
                for (i in 0 until 8) {
                    val a = i * PI / 4.0
                    val x1 = 12f + (cos(a) * 5.6).toFloat()
                    val y1 = 12f + (sin(a) * 5.6).toFloat()
                    val x2 = 12f + (cos(a) * 8.2).toFloat()
                    val y2 = 12f + (sin(a) * 8.2).toFloat()
                    line(x1, y1, x2, y2, width = sw * 1.25f)
                }
            }
            PawIconName.Back -> path {
                move(it, 19.5f, 12f); to(it, 5f, 12f)
                move(it, 11f, 5.5f); to(it, 4.5f, 12f); to(it, 11f, 18.5f)
            }
            PawIconName.Play -> path(filled = true) {
                move(it, 8f, 5.2f); to(it, 19f, 12f); to(it, 8f, 18.8f); it.close()
            }
            PawIconName.Pause -> {
                roundRect(6.5f, 5f, 3.6f, 14f, 1.6f, filled = true)
                roundRect(13.9f, 5f, 3.6f, 14f, 1.6f, filled = true)
            }
            PawIconName.Plus -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            PawIconName.Minus -> line(5f, 12f, 19f, 12f)
            PawIconName.Timer -> {
                circle(12f, 13.5f, 7.5f)
                line(12f, 13.5f, 12f, 9.5f)
                line(12f, 13.5f, 15.2f, 15.2f)
                line(9.5f, 3.2f, 14.5f, 3.2f)
                line(12f, 3.2f, 12f, 6f)
            }
            PawIconName.Calendar -> {
                roundRect(3.5f, 5f, 17f, 15.5f, 3f)
                line(3.5f, 9.5f, 20.5f, 9.5f)
                line(7.5f, 3f, 7.5f, 6.5f); line(16.5f, 3f, 16.5f, 6.5f)
                circle(8f, 13.5f, 1.05f, filled = true)
                circle(12f, 13.5f, 1.05f, filled = true)
                circle(16f, 13.5f, 1.05f, filled = true)
                circle(8f, 17.2f, 1.05f, filled = true)
                circle(12f, 17.2f, 1.05f, filled = true)
            }
            PawIconName.Book -> { // open book
                path {
                    move(it, 12f, 6.5f)
                    curve(it, 10f, 5f, 6.8f, 4.4f, 4f, 5f)
                    to(it, 4f, 18.5f)
                    curve(it, 6.8f, 17.9f, 10f, 18.5f, 12f, 20f)
                    curve(it, 14f, 18.5f, 17.2f, 17.9f, 20f, 18.5f)
                    to(it, 20f, 5f)
                    curve(it, 17.2f, 4.4f, 14f, 5f, 12f, 6.5f)
                    it.close()
                }
                line(12f, 6.5f, 12f, 20f)
            }
            PawIconName.Trophy -> {
                path {
                    move(it, 7f, 4.5f); to(it, 17f, 4.5f)
                    curve(it, 17f, 9.5f, 15.2f, 12.5f, 12f, 12.5f)
                    curve(it, 8.8f, 12.5f, 7f, 9.5f, 7f, 4.5f)
                    it.close()
                }
                path { move(it, 7f, 6f); curve(it, 4.2f, 6f, 3.8f, 9.8f, 7.4f, 10.6f) }
                path { move(it, 17f, 6f); curve(it, 19.8f, 6f, 20.2f, 9.8f, 16.6f, 10.6f) }
                line(12f, 12.5f, 12f, 16f)
                line(8.2f, 19.8f, 15.8f, 19.8f)
                path { move(it, 9.6f, 19.8f); curve(it, 10f, 17.6f, 11f, 16.4f, 12f, 16.4f); curve(it, 13f, 16.4f, 14f, 17.6f, 14.4f, 19.8f) }
            }
            PawIconName.ChevronRight -> path {
                move(it, 9f, 4.8f); to(it, 16.2f, 12f); to(it, 9f, 19.2f)
            }
            PawIconName.Close -> {
                line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f)
            }
            PawIconName.Heart -> heartPath(pen)
            PawIconName.Sound -> {
                path(filled = true) {
                    move(it, 4f, 9.5f); to(it, 8f, 9.5f); to(it, 14f, 4.8f)
                    to(it, 14f, 19.2f); to(it, 8f, 14.5f); to(it, 4f, 14.5f); it.close()
                }
                arc(15.5f, 12f, 3.6f, -55f, 110f)
                arc(15.5f, 12f, 6.4f, -52f, 104f)
            }
            PawIconName.Moon -> path {
                move(it, 19.5f, 14.8f)
                curve(it, 17.8f, 18f, 14.8f, 20f, 11.4f, 20f)
                curve(it, 6.8f, 20f, 3.5f, 16.4f, 3.5f, 12f)
                curve(it, 3.5f, 7.6f, 6.8f, 4f, 11.4f, 4f)
                curve(it, 12.3f, 4f, 13.2f, 4.2f, 14f, 4.5f)
                curve(it, 11.6f, 6f, 10.2f, 8.6f, 10.2f, 11.6f)
                curve(it, 10.2f, 15.4f, 13.2f, 18f, 16.8f, 18f)
                curve(it, 17.8f, 18f, 18.7f, 17.6f, 19.5f, 17f)
                curve(it, 19.6f, 16.2f, 19.6f, 15.5f, 19.5f, 14.8f)
                it.close()
            }
            PawIconName.Download -> {
                line(12f, 4f, 12f, 15f)
                path { move(it, 6.8f, 10.2f); to(it, 12f, 15.4f); to(it, 17.2f, 10.2f) }
                path { move(it, 4.5f, 17f); to(it, 4.5f, 19.2f); curve(it, 4.5f, 20.2f, 5.3f, 20.8f, 6.3f, 20.8f); to(it, 17.7f, 20.8f); curve(it, 18.7f, 20.8f, 19.5f, 20.2f, 19.5f, 19.2f); to(it, 19.5f, 17f) }
            }
            PawIconName.Upload -> {
                line(12f, 15f, 12f, 4f)
                path { move(it, 6.8f, 8.8f); to(it, 12f, 3.6f); to(it, 17.2f, 8.8f) }
                path { move(it, 4.5f, 17f); to(it, 4.5f, 19.2f); curve(it, 4.5f, 20.2f, 5.3f, 20.8f, 6.3f, 20.8f); to(it, 17.7f, 20.8f); curve(it, 18.7f, 20.8f, 19.5f, 20.2f, 19.5f, 19.2f); to(it, 19.5f, 17f) }
            }
            PawIconName.Trash -> {
                line(4f, 6.5f, 20f, 6.5f)
                path {
                    move(it, 6.2f, 6.5f); to(it, 7.2f, 19f)
                    curve(it, 7.3f, 20f, 8.1f, 20.6f, 9.1f, 20.6f)
                    to(it, 14.9f, 20.6f)
                    curve(it, 15.9f, 20.6f, 16.7f, 20f, 16.8f, 19f)
                    to(it, 17.8f, 6.5f)
                }
                path { move(it, 9.2f, 6.5f); curve(it, 9.2f, 4.8f, 10.4f, 3.6f, 12f, 3.6f); curve(it, 13.6f, 3.6f, 14.8f, 4.8f, 14.8f, 6.5f) }
                line(10f, 10.5f, 10.4f, 16.8f)
                line(14f, 10.5f, 13.6f, 16.8f)
            }
            PawIconName.Sparkle -> {
                sparklePath(pen, 10.5f, 11f, 7.5f)
                sparklePath(pen, 18.2f, 5.6f, 3.1f)
                sparklePath(pen, 18.6f, 16.8f, 2.5f)
            }
            PawIconName.Target -> {
                circle(12f, 12f, 8.4f)
                circle(12f, 12f, 5f)
                circle(12f, 12f, 1.7f, filled = true)
            }
            PawIconName.Chart -> {
                line(4f, 4f, 4f, 20f)
                line(4f, 20f, 20.5f, 20f)
                path {
                    move(it, 7f, 15.5f); to(it, 10.8f, 11f); to(it, 13.8f, 13.4f); to(it, 18.6f, 7.2f)
                }
                circle(18.6f, 7.2f, 1.15f, filled = true)
            }
        }
    }
}

private fun heartPath(pen: Pen) {
    pen.path {
        move(it, 12f, 20.2f)
        curve(it, 7f, 16.4f, 3.8f, 13.2f, 3.8f, 9.7f)
        curve(it, 3.8f, 6.9f, 5.9f, 4.8f, 8.5f, 4.8f)
        curve(it, 10.1f, 4.8f, 11.4f, 5.7f, 12f, 7f)
        curve(it, 12.6f, 5.7f, 13.9f, 4.8f, 15.5f, 4.8f)
        curve(it, 18.1f, 4.8f, 20.2f, 6.9f, 20.2f, 9.7f)
        curve(it, 20.2f, 13.2f, 17f, 16.4f, 12f, 20.2f)
        it.close()
    }
}

private fun starPath(pen: Pen, cx: Float, cy: Float, outer: Float, inner: Float) {
    pen.path {
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val a = -PI / 2.0 + i * PI / 5.0
            val x = cx + (cos(a) * r).toFloat()
            val y = cy + (sin(a) * r).toFloat()
            if (i == 0) move(it, x, y) else to(it, x, y)
        }
        it.close()
    }
}

private fun sparklePath(pen: Pen, cx: Float, cy: Float, r: Float) {
    val w = r * 0.24f
    pen.path {
        move(it, cx, cy - r)
        curve(it, cx + w, cy - w, cx + w, cy - w, cx + r, cy)
        curve(it, cx + w, cy + w, cx + w, cy + w, cx, cy + r)
        curve(it, cx - w, cy + w, cx - w, cy + w, cx - r, cy)
        curve(it, cx - w, cy - w, cx - w, cy - w, cx, cy - r)
        it.close()
    }
}

/** Flame outline on the 24-grid; shared by the icon and the streak flame. */
private fun flamePath(pen: Pen, filled: Boolean, color: Color = pen.tint) {
    pen.path(filled = filled, color = color) {
        move(it, 12f, 2.8f)
        curve(it, 13.4f, 6f, 18.2f, 8.8f, 18.2f, 14f)
        curve(it, 18.2f, 17.9f, 15.5f, 20.8f, 12f, 20.8f)
        curve(it, 8.5f, 20.8f, 5.8f, 17.9f, 5.8f, 14.2f)
        curve(it, 5.8f, 11.6f, 7.2f, 9.8f, 8.6f, 8.2f)
        curve(it, 8.8f, 10.2f, 9.6f, 11.4f, 10.8f, 12f)
        curve(it, 10.4f, 9.4f, 10.9f, 5.8f, 12f, 2.8f)
        it.close()
    }
}

/**
 * Canvas stroke icon, 24dp by default (a size in [modifier] wins).
 * Decorative: parents provide the content description.
 */
@Composable
fun PawIcon(
    name: PawIconName,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Canvas(modifier = modifier.size(24.dp).clearAndSetSemantics { }) {
        drawPawIcon(name, tint)
    }
}

/** Filled paw print — the brand motif. 24dp by default. */
@Composable
fun PawPrint(
    modifier: Modifier = Modifier,
    color: Color = PawColors.Berry
) {
    Canvas(modifier = modifier.size(24.dp).clearAndSetSemantics { }) {
        drawPawPrint(color, center, size.minDimension)
    }
}

/** Draws a filled paw centred on [centre] inside a square of [extent] px. */
private fun DrawScope.drawPawPrint(color: Color, centre: Offset, extent: Float, alpha: Float = 1f) {
    val u = extent / 24f
    fun at(x: Float, y: Float) = Offset(centre.x + (x - 12f) * u, centre.y + (y - 12f) * u)
    fun toe(x: Float, y: Float, rx: Float, ry: Float, angle: Float) {
        rotate(angle, pivot = at(x, y)) {
            drawOval(
                color = color, alpha = alpha,
                topLeft = Offset(at(x, y).x - rx * u, at(x, y).y - ry * u),
                size = Size(rx * 2f * u, ry * 2f * u)
            )
        }
    }
    // Main pad: a rounded, slightly heart-like blob.
    val pad = Path().apply {
        val a = at(12f, 12.6f); val b = at(17.6f, 15.2f); val c = at(17.2f, 19.6f)
        val d = at(14.4f, 21.2f); val e = at(9.6f, 21.2f); val f = at(6.8f, 19.6f)
        val g = at(6.4f, 15.2f)
        moveTo(a.x, a.y)
        cubicTo(at(14.8f, 12.6f).x, at(14.8f, 12.6f).y, b.x, b.y, b.x, b.y)
        cubicTo(c.x, c.y, c.x, c.y, d.x, d.y)
        cubicTo(at(13f, 21.8f).x, at(13f, 21.8f).y, at(11f, 21.8f).x, at(11f, 21.8f).y, e.x, e.y)
        cubicTo(f.x, f.y, f.x, f.y, g.x, g.y)
        cubicTo(g.x, g.y, at(9.2f, 12.6f).x, at(9.2f, 12.6f).y, a.x, a.y)
        close()
    }
    drawPath(pad, color, alpha = alpha)
    toe(4.9f, 10.8f, 1.85f, 2.6f, -24f)
    toe(8.9f, 6.9f, 2f, 2.85f, -8f)
    toe(15.1f, 6.9f, 2f, 2.85f, 8f)
    toe(19.1f, 10.8f, 1.85f, 2.6f, 24f)
}

// ---------------------------------------------------------------------------
// Dog illustration — a flat, friendly sitting dog drawn entirely in Canvas.
// Seed picks coat / ear / spot / collar / ear-shape so every dog in the app
// (Milo, programme heroes, breed cards, empty states) feels like an individual.
// Gentle breathing, tail wag and blinking keep it alive without distraction.
// ---------------------------------------------------------------------------

private data class Coat(
    val main: Color, val dark: Color, val cream: Color,
    val spot: Color, val collar: Color, val backdrop: Color
)

private val Coats = listOf(
    // Golden (Milo)
    Coat(Color(0xFFE8B06A), Color(0xFFC98A44), Color(0xFFFFF3DF), Color(0xFFB97736), PawColors.Berry, Color(0xFFF3E3E8)),
    // Chocolate lab
    Coat(Color(0xFF8A5A3B), Color(0xFF6B4127), Color(0xFFF3E2D3), Color(0xFF5A3520), Color(0xFFB07D2B), Color(0xFFF6E7D8)),
    // Cream / white
    Coat(Color(0xFFF2E4CC), Color(0xFFD9BE96), Color(0xFFFFFBF2), Color(0xFFC9A26B), PawColors.Berry, Color(0xFFF1ECE4)),
    // Slate (husky, terrier) — plum-grey backdrop, never blue-green
    Coat(Color(0xFF8B8496), Color(0xFF655D73), Color(0xFFF0EBF2), Color(0xFF4E465E), Color(0xFF201A1C), Color(0xFFECE6EF)),
    // Black & tan
    Coat(Color(0xFF4A4038), Color(0xFF332B25), Color(0xFFE8C9A0), Color(0xFFC98A44), PawColors.Berry, Color(0xFFF3E3E8)),
    // Rusty red
    Coat(Color(0xFFC96F4A), Color(0xFFA65333), Color(0xFFFBE9DC), Color(0xFF8F4527), Color(0xFF201A1C), Color(0xFFF6E7D8)),
    // Butter puppy
    Coat(Color(0xFFF0C987), Color(0xFFD9A45C), Color(0xFFFFF8E8), Color(0xFFC98A44), Color(0xFFA84A28), Color(0xFFFBF0DC)),
    // Cocoa & cream parti
    Coat(Color(0xFF6E4A35), Color(0xFF4E3222), Color(0xFFF7EBDD), Color(0xFFF7EBDD), PawColors.Berry, Color(0xFFF1ECE4)),
    // Silver-cream senior
    Coat(Color(0xFFD8CFC4), Color(0xFFB3A693), Color(0xFFFFFBF4), Color(0xFF9A8B76), Color(0xFF5C1830), Color(0xFFECE6EF)),
    // Berry-brown (spaniel, setter)
    Coat(Color(0xFF9A4A3A), Color(0xFF74352A), Color(0xFFFBE9DC), Color(0xFF5E2A20), Color(0xFFB07D2B), Color(0xFFF3E3E8))
)

/** Coat/ear/snout a breed name implies, so a husky never wears a pug. */
private data class BreedLook(
    val coat: Int, val earStyle: Int, // 0 floppy, 1 pointy, 2 round
    val snout: Float = 1f, val headWidth: Float = 1f, val spots: Boolean = false,
    // The traits that make a breed read at thumbnail size: a spitz mane,
    // a schnauzer beard, a shar-pei's forehead wrinkles.
    val mane: Boolean = false, val beard: Boolean = false, val wrinkle: Boolean = false
)

/**
 * Breed-true look from the name alone (815 breeds in the pack, most of
 * them mixes). Specific before generic: a Labrador Retriever is not a
 * golden, an Afghan Hound is a sighthound before it is a hound, and
 * "Dobermann"/"St. Bernard" spellings in the data must still match.
 * Mixed/Other returns null — a seeded individual, honestly not a breed.
 */
private fun breedLookFor(name: String): BreedLook? {
    val n = name.lowercase()
    return when {
        n.hasAny("dalmatian") -> BreedLook(2, 0, spots = true)
        // Sighthounds: narrow head, long snout, folded ears.
        n.hasAny(
            "greyhound", "whippet", "saluki", "borzoi", "afghan hound",
            "ibizan", "pharaoh", "azawakh", "sloughi", "deerhound",
            "wolfhound", "lurcher"
        ) -> BreedLook(8, 2, snout = 1.35f, headWidth = 0.82f)
        // Spitz manes.
        n.hasAny("chow") -> BreedLook(5, 1, mane = true)
        n.hasAny(
            "samoyed", "pomeranian", "keeshond", "spitz", "eskimo",
            "eurasier", "volpino"
        ) -> BreedLook(2, 1, snout = 0.85f, mane = true)
        n.hasAny("old english sheepdog") -> BreedLook(3, 0, mane = true)
        // Flat faces with wrinkles.
        n.hasAny("shar-pei", "shar pei", "sharpei") ->
            BreedLook(6, 2, snout = 0.6f, headWidth = 1.15f, wrinkle = true)
        n.hasAny("pug", "bulldog", "bully", "boxer", "boston", "frenchton") ->
            BreedLook(5, 2, snout = 0.55f, headWidth = 1.18f, wrinkle = true)
        n.hasAny("bloodhound") ->
            BreedLook(1, 0, snout = 1.15f, headWidth = 1.1f, wrinkle = true)
        n.hasAny("basenji") -> BreedLook(5, 1, snout = 0.9f, wrinkle = true)
        // Beards.
        n.hasAny(
            "schnauzer", "scottish terrier", "scottie", "westie",
            "west highland", "cairn", "airedale", "griffon",
            "wirehaired", "wire-haired", "wire haired"
        ) -> BreedLook(3, 1, snout = 1.05f, beard = true)
        n.hasAny("husky", "malamute", "laika", "elkhound", "klee") ->
            BreedLook(3, 1)
        n.hasAny("corgi") -> BreedLook(5, 1, snout = 0.95f, headWidth = 1.05f)
        n.hasAny(
            "shepherd", "sheepdog", "malinois", "kelpie", "cattle dog",
            "heeler", "collie"
        ) -> BreedLook(4, 1, snout = 1.12f)
        n.hasAny("shiba", "akita", "jindo", "kishu", "shikoku", "hokkaido") ->
            BreedLook(5, 1)
        n.hasAny("jack russell", "parson russell", "russell terrier") ->
            BreedLook(2, 1, snout = 0.95f)
        // Soft small coats and doodle mixes.
        n.hasAny(
            "doodle", "poodle", "bichon", "maltese", "havanese", "shih",
            "lhasa", "coton", "bolonka", "lowchen", "cockapoo", "cavapoo"
        ) -> BreedLook(2, 0, snout = 0.85f)
        // Retrievers, in the order the data spells them.
        n.hasAny("black lab") -> BreedLook(4, 0)
        n.hasAny("chocolate lab") -> BreedLook(1, 0)
        n.hasAny("labrador", "labmaraner", "labrabull", "labsky") ->
            BreedLook(6, 0)
        n.hasAny("flat-coated", "flat coated", "curly-coated", "curly coated") ->
            BreedLook(4, 0)
        n.hasAny("duck tolling") -> BreedLook(5, 0)
        n.hasAny("golden", "retriever") -> BreedLook(0, 0)
        n.hasAny("dachshund", "basset", "beagle", "cocker", "spaniel", "setter") ->
            BreedLook(9, 0, snout = 1.1f)
        n.hasAny("vizsla") -> BreedLook(5, 0, snout = 1.15f)
        n.hasAny("weimaraner") -> BreedLook(8, 0, snout = 1.15f)
        n.hasAny("hound", "pointer") -> BreedLook(1, 0, snout = 1.15f)
        n.hasAny("doberman", "dobermann", "rottweiler") ->
            BreedLook(4, 1, snout = 1.12f)
        n.hasAny("terrier", "pinscher") -> BreedLook(3, 1, snout = 1.1f)
        n.hasAny("chihuahua", "papillon", "yorkshire", "yorkie", "russian toy") ->
            BreedLook(6, 1, snout = 0.8f, headWidth = 0.9f)
        // Giants: cream guardians before the dark heavy breeds.
        n.hasAny("pyrenees", "akbash", "kuvasz", "maremma") ->
            BreedLook(2, 0, headWidth = 1.12f)
        n.hasAny(
            "great dane", "mastiff", "bernese", "newfoundland",
            "saint bernard", "st. bernard", "corso", "kangal",
            "leonberger", "landseer"
        ) -> BreedLook(4, 0, headWidth = 1.15f)
        else -> null
    }
}

@Composable
fun DogIllustration(
    modifier: Modifier = Modifier,
    seed: Int = 0,
    happy: Boolean = true,
    /** Null derives from [title]/[context]; [happy] is the legacy switch. */
    mood: DogMood? = null,
    context: ArtContext = ArtContext.Lesson,
    /** Subject words ("Stop Biting", "Barking") driving mood + motif. */
    title: String = "",
    /** Breed name: picks coat/ears/snout a breed actually has. */
    breedName: String = ""
) {
    val resolvedMood = mood ?: if (title.isNotBlank()) {
        artMoodFor(title, context)
    } else if (happy) DogMood.Joyful else DogMood.Calm
    val motif = artMotifFor(title, context)
    val joyful = resolvedMood == DogMood.Joyful
    val transition = rememberInfiniteTransition(label = "dogLife")
    val breath by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val wag by transition.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (joyful) 380 else 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wag"
    )
    val blinkPhase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    Canvas(modifier = modifier.size(220.dp).clearAndSetSemantics { }) {
        // Decorrelate the seed: coat, ears, spots and tilt must not move
        // in lockstep (seed.mod(6) + seed.mod(3) gave six dogs, forever).
        val mix = seed * -1640531527 // golden-ratio spread, overflow is fine
        val breedLook = breedLookFor(breedName)
        val coat = Coats[breedLook?.coat ?: mix.mod(Coats.size)]
        val earStyle = breedLook?.earStyle ?: (mix / 16).mod(3) // 0 floppy, 1 pointy, 2 round
        val hasEyeSpot = breedLook?.spots == true || (mix / 64).mod(3) == 1
        val snout = breedLook?.snout ?: 1f
        val headWidth = breedLook?.headWidth ?: 1f
        val serious = resolvedMood == DogMood.Serious
        val resting = resolvedMood == DogMood.Resting
        val extent = size.minDimension
        val u = extent / 200f
        val cx = size.width / 2f
        val cy = size.height / 2f
        fun p(x: Float, y: Float) = Offset(cx + (x - 100f) * u, cy + (y - 100f) * u)
        fun oval(x: Float, y: Float, w: Float, h: Float, color: Color, alpha: Float = 1f) {
            drawOval(color, topLeft = p(x, y), size = Size(w * u, h * u), alpha = alpha)
        }
        fun blob(color: Color, alpha: Float = 1f, build: Path.() -> Unit) {
            drawPath(Path().apply(build), color, alpha = alpha)
        }
        fun Path.m(x: Float, y: Float) = moveTo(p(x, y).x, p(x, y).y)
        fun Path.l(x: Float, y: Float) = lineTo(p(x, y).x, p(x, y).y)
        fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) =
            cubicTo(p(x1, y1).x, p(x1, y1).y, p(x2, y2).x, p(x2, y2).y, p(x, y).x, p(x, y).y)

        val bob = -1.6f * breath            // head rises a touch as it breathes in
        val squash = 1f + 0.012f * breath   // chest expands

        // --- backdrop: a doorway arch (home), ground shadow, one motif ---
        // Serious subjects sit on quiet biscuit, no decoration at all.
        val backdrop = if (serious) Color(0xFFE9E1D6) else coat.backdrop
        if (context == ArtContext.Profile) {
            drawCircle(backdrop, radius = 88f * u, center = p(100f, 100f))
        } else {
            val arch = Path().apply {
                m(24f, 186f); l(24f, 88f)
                c(24f, 40f, 56f, 14f, 100f, 14f)
                c(144f, 14f, 176f, 40f, 176f, 88f)
                l(176f, 186f); close()
            }
            drawPath(arch, backdrop)
        }
        oval(48f, 168f, 104f, 16f, PawColors.Ink, alpha = 0.10f)
        drawArtMotif(
            motif, p(158f, 46f), 30f * u,
            if (serious) PawColors.InkSoft else PawColors.Berry
        )
        if (joyful) {
            drawPawPrint(PawColors.Berry, p(32f, 58f), 15f * u, alpha = 0.18f)
        }

        // --- tail (behind body), wagging from its base ---
        rotate(degrees = if (serious || resting) -16f else wag * (if (joyful) 14f else 5f), pivot = p(140f, 162f)) {
            val tail = Path().apply {
                m(138f, 164f)
                c(158f, 166f, 172f, 154f, 174f, 136f)
            }
            drawPath(
                tail, coat.dark,
                style = Stroke(width = 13f * u, cap = StrokeCap.Round)
            )
            drawCircle(coat.cream, radius = 7.5f * u, center = p(174f, 134f))
        }

        // --- haunches + body ---
        oval(52f, 128f, 40f, 48f, coat.dark)
        oval(108f, 128f, 40f, 48f, coat.dark)
        withTransform({ scale(squash, 1f, pivot = p(100f, 176f)) }) {
            blob(coat.main) {
                m(100f, 96f)
                c(72f, 96f, 60f, 122f, 62f, 150f)
                c(63f, 168f, 78f, 178f, 100f, 178f)
                c(122f, 178f, 137f, 168f, 138f, 150f)
                c(140f, 122f, 128f, 96f, 100f, 96f)
                close()
            }
            // cream chest bib
            blob(coat.cream) {
                m(100f, 112f)
                c(86f, 112f, 79f, 130f, 81f, 150f)
                c(82f, 166f, 90f, 174f, 100f, 174f)
                c(110f, 174f, 118f, 166f, 119f, 150f)
                c(121f, 130f, 114f, 112f, 100f, 112f)
                close()
            }
            // body spot (seeded)
            if ((mix / 256).mod(3) == 2) oval(112f, 126f, 26f, 20f, coat.spot, alpha = 0.85f)
            if (breedLook?.spots == true) {
                oval(70f, 118f, 13f, 11f, coat.spot, alpha = 0.9f)
                oval(118f, 148f, 15f, 12f, coat.spot, alpha = 0.9f)
                oval(84f, 156f, 10f, 9f, coat.spot, alpha = 0.9f)
            }
        }

        // --- front legs + paws ---
        for (legX in listOf(79f, 107f)) {
            drawRoundRect(
                coat.main, topLeft = p(legX, 140f), size = Size(14f * u, 34f * u),
                cornerRadius = CornerRadius(7f * u, 7f * u)
            )
            oval(legX - 3f, 168f, 20f, 11f, coat.cream)
            // toe lines
            for (t in 0..1) {
                val tx = legX + 3.5f + t * 6.5f
                drawLine(
                    coat.dark.copy(alpha = 0.45f), p(tx, 171f), p(tx, 176f),
                    strokeWidth = 1.6f * u, cap = StrokeCap.Round
                )
            }
        }

        // --- ears (behind head) ---
        val headY = bob
        if (breedLook?.mane == true) {
            // Spitz ruff: one soft disc behind the whole head, a shade
            // deeper than the coat so the face still reads first.
            drawCircle(coat.dark, radius = 49f * u, center = p(100f, 74f + headY), alpha = 0.55f)
            drawCircle(coat.main, radius = 45f * u, center = p(100f, 74f + headY), alpha = 0.65f)
        }
        when (earStyle) {
            1 -> { // pointy
                blob(coat.dark) {
                    m(66f, 62f + headY); l(58f, (if (serious) 40f else 26f) + headY); c(72f, 32f + headY, 82f, 40f + headY, 86f, 50f + headY)
                    c(78f, 58f + headY, 71f, 62f + headY, 66f, 62f + headY); close()
                }
                blob(coat.dark) {
                    m(134f, 62f + headY); l(142f, (if (serious) 40f else 26f) + headY); c(128f, 32f + headY, 118f, 40f + headY, 114f, 50f + headY)
                    c(122f, 58f + headY, 129f, 62f + headY, 134f, 62f + headY); close()
                }
                blob(Color(0xFFF3B8C6)) {
                    m(67f, 54f + headY); l(63f, 35f + headY); c(71f, 39f + headY, 77f, 44f + headY, 80f, 50f + headY)
                    c(75f, 54f + headY, 70f, 55f + headY, 67f, 54f + headY); close()
                }
                blob(Color(0xFFF3B8C6)) {
                    m(133f, 54f + headY); l(137f, 35f + headY); c(129f, 39f + headY, 123f, 44f + headY, 120f, 50f + headY)
                    c(125f, 54f + headY, 130f, 55f + headY, 133f, 54f + headY); close()
                }
            }
            2 -> { // round teddy ears
                drawCircle(coat.dark, radius = 17f * u, center = p(63f, 48f + headY))
                drawCircle(coat.dark, radius = 17f * u, center = p(137f, 48f + headY))
                drawCircle(Color(0xFFF3B8C6), radius = 9f * u, center = p(63f, 48f + headY))
                drawCircle(Color(0xFFF3B8C6), radius = 9f * u, center = p(137f, 48f + headY))
            }
            else -> { // long floppy ears, swaying slightly with the breath
                val sway = if (serious || resting) 0f else 2.2f * breath
                blob(coat.dark) {
                    m(70f, 44f + headY)
                    c(52f, 48f + headY, 46f, 74f + headY, 50f + sway, 98f + headY)
                    c(52f, 112f + headY, 66f, 114f + headY, 72f, 102f + headY)
                    c(78f, 88f + headY, 78f, 58f + headY, 70f, 44f + headY)
                    close()
                }
                blob(coat.dark) {
                    m(130f, 44f + headY)
                    c(148f, 48f + headY, 154f, 74f + headY, 150f - sway, 98f + headY)
                    c(148f, 112f + headY, 134f, 114f + headY, 128f, 102f + headY)
                    c(122f, 88f + headY, 122f, 58f + headY, 130f, 44f + headY)
                    close()
                }
            }
        }

        // --- head ---
        oval(100f - 40f * headWidth, 36f + headY, 80f * headWidth, 74f, coat.main)
        // forehead blaze
        blob(coat.cream, alpha = 0.9f) {
            m(100f, 38f + headY)
            c(92f, 52f + headY, 90f, 66f + headY, 92f, 80f + headY)
            c(96f, 86f + headY, 104f, 86f + headY, 108f, 80f + headY)
            c(110f, 66f + headY, 108f, 52f + headY, 100f, 38f + headY)
            close()
        }
        if (hasEyeSpot) oval(104f, 52f + headY, 34f, 34f, coat.spot, alpha = 0.9f)
        if (breedLook?.wrinkle == true) {
            // Two quiet forehead folds — shar-pei/pug, not a frown:
            // they sit above the brows and curve with the skull.
            for (foldY in listOf(50f, 56f)) {
                val fold = Path().apply {
                    m(79f, foldY + headY)
                    c(88f, foldY + 5f + headY, 112f, foldY + 5f + headY, 121f, foldY + headY)
                }
                drawPath(
                    fold, coat.dark.copy(alpha = 0.35f),
                    style = Stroke(width = 2f * u, cap = StrokeCap.Round)
                )
            }
        }

        // muzzle
        oval(100f - 22f * snout, 76f + headY, 44f * snout, 32f, coat.cream)
        if (breedLook?.beard == true) {
            // Chin fringe under the muzzle; nose and mouth draw over it.
            oval(81f, 88f + headY, 38f, 27f, coat.cream)
            oval(86f, 96f + headY, 28f, 18f, coat.dark, alpha = 0.18f)
        }
        // nose
        blob(Color(0xFF3A2E28)) {
            m(91f, 80f + headY)
            c(91f, 76f + headY, 95f, 74f + headY, 100f, 74f + headY)
            c(105f, 74f + headY, 109f, 76f + headY, 109f, 80f + headY)
            c(109f, 85f + headY, 104f, 88.5f + headY, 100f, 88.5f + headY)
            c(96f, 88.5f + headY, 91f, 85f + headY, 91f, 80f + headY)
            close()
        }
        drawCircle(Color.White, radius = 2.2f * u, center = p(96.5f, 78.5f + headY), alpha = 0.75f)

        // mouth: smile only when joyful/focused; a flat, calm line for
        // serious and resting subjects — never a grin on a biting solver.
        val mouth = Path().apply {
            m(100f, 88.5f + headY); l(100f, 93f + headY)
            if (serious || resting || resolvedMood == DogMood.Calm) {
                m(91f, 95f + headY); l(109f, 95f + headY)
            } else {
                m(100f, 93f + headY); c(96f, 97f + headY, 90f, 97.5f + headY, 87f, 94.5f + headY)
                m(100f, 93f + headY); c(104f, 97f + headY, 110f, 97.5f + headY, 113f, 94.5f + headY)
            }
        }
        drawPath(
            mouth, Color(0xFF3A2E28),
            style = Stroke(width = 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        if (joyful) {
            val tongueDrop = 1.2f * breath
            blob(Color(0xFFF28BA8)) {
                m(93f, 95f + headY)
                c(93f, 104f + headY + tongueDrop, 96f, 108f + headY + tongueDrop, 100f, 108f + headY + tongueDrop)
                c(104f, 108f + headY + tongueDrop, 107f, 104f + headY + tongueDrop, 107f, 95f + headY)
                c(103f, 97.5f + headY, 97f, 97.5f + headY, 93f, 95f + headY)
                close()
            }
            drawLine(
                Color(0xFFD96C8C), p(100f, 99f + headY), p(100f, 105f + headY + tongueDrop),
                strokeWidth = 1.8f * u, cap = StrokeCap.Round
            )
        }

        // eyes (blink near the end of each cycle; resting stays closed)
        val blinking = resting || blinkPhase > 0.94f
        for (eyeX in listOf(82f, 118f)) {
            if (blinking) {
                drawLine(
                    Color(0xFF2E2620), p(eyeX - 4.5f, 66f + headY), p(eyeX + 4.5f, 66f + headY),
                    strokeWidth = 2.6f * u, cap = StrokeCap.Round
                )
            } else {
                drawCircle(Color(0xFF2E2620), radius = 5.2f * u, center = p(eyeX, 66f + headY))
                drawCircle(Color.White, radius = 1.8f * u, center = p(eyeX - 1.8f, 63.8f + headY))
            }
            // Brow: gentle arc, or angled down-in when serious (worried,
            // not angry — this dog needs help, it is not the villain).
            val brow = Path().apply {
                if (serious) {
                    val inner = if (eyeX < 100f) eyeX + 6f else eyeX - 6f
                    val outer = if (eyeX < 100f) eyeX - 6f else eyeX + 6f
                    m(outer, 53f + headY); l(inner, 57.5f + headY)
                } else {
                    m(eyeX - 6f, 56.5f + headY)
                    c(eyeX - 2f, 53.5f + headY, eyeX + 3f, 53.5f + headY, eyeX + 6.5f, 56f + headY)
                }
            }
            drawPath(
                brow, coat.dark.copy(alpha = 0.55f),
                style = Stroke(width = 2.4f * u, cap = StrokeCap.Round)
            )
        }
        // Blush is a celebration mark only.
        if (joyful) {
            oval(64f, 80f + headY, 13f, 8f, Color(0xFFF5A3A3), alpha = 0.45f)
            oval(123f, 80f + headY, 13f, 8f, Color(0xFFF5A3A3), alpha = 0.45f)
        }

        // --- collar + tag (over chest, under chin) ---
        val collar = Path().apply {
            m(72f, 104f + headY * 0.4f)
            c(84f, 116f, 116f, 116f, 128f, 104f + headY * 0.4f)
            c(116f, 124f, 84f, 124f, 72f, 104f + headY * 0.4f)
            close()
        }
        drawPath(collar, coat.collar)
        if (context == ArtContext.Course || context == ArtContext.Celebration) {
            // Treat-pouch bandana: this dog is in training, not on a poster.
            val bandana = Path().apply {
                m(78f, 110f); c(90f, 120f, 110f, 120f, 122f, 110f)
                l(100f, 140f); close()
            }
            drawPath(bandana, PawColors.Berry)
            drawPawPrint(Color.White, p(100f, 122f), 10f * u, alpha = 0.9f)
        } else if (context != ArtContext.Solver) {
            drawCircle(Color(0xFFF0C987), radius = 6f * u, center = p(100f, 122f))
            drawCircle(Color(0xFFB07D2B), radius = 6f * u, center = p(100f, 122f),
                style = Stroke(width = 1.4f * u))
            drawPawPrint(Color(0xFF8A5A10), p(100f, 122f), 7.5f * u)
        }
    }
}

/** One quiet subject glyph, line-drawn in the backdrop corner. */
private fun DrawScope.drawArtMotif(motif: ArtMotif, centre: Offset, extent: Float, color: Color) {
    if (motif == ArtMotif.None) return
    val u = extent / 24f
    fun at(x: Float, y: Float) = Offset(centre.x + (x - 12f) * u, centre.y + (y - 12f) * u)
    val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(color, at(x1, y1), at(x2, y2), strokeWidth = 1.9f * u, cap = StrokeCap.Round)
    fun path(filled: Boolean = false, build: Path.() -> Unit) {
        val path = Path().apply(build)
        if (filled) drawPath(path, color) else drawPath(path, color, style = stroke)
    }
    fun Path.m(x: Float, y: Float) = moveTo(at(x, y).x, at(x, y).y)
    fun Path.l(x: Float, y: Float) = lineTo(at(x, y).x, at(x, y).y)
    fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) =
        cubicTo(at(x1, y1).x, at(x1, y1).y, at(x2, y2).x, at(x2, y2).y, at(x, y).x, at(x, y).y)
    when (motif) {
        ArtMotif.Sound -> {
            line(6f, 4f, 6f, 20f); line(11f, 7f, 11f, 17f)
            line(16f, 9.5f, 16f, 14.5f); line(20.5f, 11f, 20.5f, 13f)
        }
        ArtMotif.Door -> {
            path { m(6f, 21f); l(6f, 4f); l(18f, 4f); l(18f, 21f) }
            drawCircle(color, radius = 1.3f * u, center = at(15f, 12.5f))
            line(3.5f, 21f, 20.5f, 21f)
        }
        ArtMotif.Leash -> {
            path { m(5f, 4f); c(5f, 12f, 10f, 14f, 15f, 15f); c(18f, 15.6f, 19f, 18f, 17.5f, 20f) }
            drawCircle(color, radius = 2.6f * u, center = at(5f, 5f), style = stroke)
            drawCircle(color, radius = 1.6f * u, center = at(17.5f, 20.5f))
        }
        ArtMotif.Bowl -> {
            path { m(3.5f, 10f); l(20.5f, 10f); c(19.5f, 16.5f, 16f, 20f, 12f, 20f); c(8f, 20f, 4.5f, 16.5f, 3.5f, 10f); close() }
            drawCircle(color, radius = 1.7f * u, center = at(8.5f, 6.5f))
            drawCircle(color, radius = 1.7f * u, center = at(13f, 5f))
            drawCircle(color, radius = 1.7f * u, center = at(16.5f, 7f))
        }
        ArtMotif.Ball -> {
            drawCircle(color, radius = 8.5f * u, center = at(12f, 12f), style = stroke)
            path { m(5f, 7f); c(9f, 11f, 15f, 11f, 19f, 7f) }
            path { m(5f, 17f); c(9f, 13f, 15f, 13f, 19f, 17f) }
        }
        ArtMotif.Moon -> path {
            m(19f, 15f); c(17.5f, 18.5f, 14.5f, 20.5f, 11f, 20.5f)
            c(6.5f, 20.5f, 3.5f, 16.8f, 3.5f, 12f); c(3.5f, 7.2f, 6.5f, 3.5f, 11f, 3.5f)
            c(8.5f, 5.5f, 7f, 8.5f, 7f, 12f); c(7f, 16f, 10f, 19f, 14.5f, 19f)
            c(16.2f, 19f, 17.8f, 18.4f, 19f, 17f); close()
        }
        ArtMotif.Heart -> path {
            m(12f, 20f); c(7f, 16.2f, 4f, 13f, 4f, 9.8f)
            c(4f, 7f, 6f, 5f, 8.5f, 5f); c(10.2f, 5f, 11.4f, 5.9f, 12f, 7.2f)
            c(12.6f, 5.9f, 13.8f, 5f, 15.5f, 5f); c(18f, 5f, 20f, 7f, 20f, 9.8f)
            c(20f, 13f, 17f, 16.2f, 12f, 20f); close()
        }
        ArtMotif.Shield -> {
            path {
                m(12f, 3.5f); l(19f, 6f); c(19f, 13f, 16.5f, 18f, 12f, 20.5f)
                c(7.5f, 18f, 5f, 13f, 5f, 6f); close()
            }
            path { m(8.8f, 11.8f); l(11.2f, 14.2f); l(15.4f, 9.6f) }
        }
        ArtMotif.PawTrail -> {
            drawPawPrint(color, at(8f, 16f), 11f * u, alpha = 0.85f)
            drawPawPrint(color, at(16.5f, 8f), 9f * u, alpha = 0.5f)
        }
        ArtMotif.Book -> {
            path {
                m(12f, 6.5f); c(10f, 5f, 6.8f, 4.4f, 4f, 5f); l(4f, 18.5f)
                c(6.8f, 17.9f, 10f, 18.5f, 12f, 20f); c(14f, 18.5f, 17.2f, 17.9f, 20f, 18.5f)
                l(20f, 5f); c(17.2f, 4.4f, 14f, 5f, 12f, 6.5f); close()
            }
            line(12f, 6.5f, 12f, 20f)
        }
        ArtMotif.Target -> {
            drawCircle(color, radius = 8.4f * u, center = at(12f, 12f), style = stroke)
            drawCircle(color, radius = 4.8f * u, center = at(12f, 12f), style = stroke)
            drawCircle(color, radius = 1.7f * u, center = at(12f, 12f))
        }
        ArtMotif.Brush -> { // grooming brush: handle, head, bristle ticks
            path {
                m(14.5f, 3f); l(19f, 7.5f); l(12.5f, 14f); l(8f, 9.5f); close()
            }
            line(8f, 9.5f, 4.5f, 15.5f); line(10.2f, 11.8f, 7f, 18f)
            line(12.5f, 14f, 9.8f, 20.2f)
            drawCircle(color, radius = 1.2f * u, center = at(16.8f, 5.2f))
        }
        ArtMotif.Ribbon -> { // certificate rosette, paw at its heart
            drawCircle(color, radius = 6.2f * u, center = at(12f, 10f), style = stroke)
            drawPawPrint(color, at(12f, 10f), 7f * u, alpha = 0.9f)
            path { m(8.8f, 15.2f); l(7f, 21f); l(12f, 18.2f); l(17f, 21f); l(15.2f, 15.2f) }
        }
        ArtMotif.House -> { // first days home: roof, walls, arched door
            path { m(3.5f, 11f); l(12f, 3.8f); l(20.5f, 11f) }
            path { m(6.2f, 9.2f); l(6.2f, 20.2f); l(17.8f, 20.2f); l(17.8f, 9.2f) }
            path {
                m(9.8f, 20.2f); l(9.8f, 14.5f)
                c(9.8f, 12.8f, 14.2f, 12.8f, 14.2f, 14.5f); l(14.2f, 20.2f)
            }
            drawCircle(color, radius = 1.1f * u, center = at(13.2f, 17f))
        }
        ArtMotif.Hand -> { // hand signal / touch target: palm, four fingers
            line(7.8f, 12f, 7.8f, 6.2f); line(11f, 11f, 11f, 4.2f)
            line(14.2f, 11f, 14.2f, 5f); line(17.2f, 12f, 17.2f, 7f)
            path {
                m(6.6f, 12f); c(6.6f, 17.5f, 9f, 20.5f, 12.5f, 20.5f)
                c(16f, 20.5f, 18.4f, 17.5f, 18.4f, 12f)
            }
            line(6.8f, 14.5f, 4f, 11.8f) // thumb
        }
        ArtMotif.Friends -> { // two companions, heads and shoulders
            drawCircle(color, radius = 3.4f * u, center = at(8f, 9.5f), style = stroke)
            drawCircle(color, radius = 3.4f * u, center = at(16f, 9.5f), style = stroke)
            path { m(3.2f, 20.2f); c(3.8f, 15.8f, 12.2f, 15.8f, 12.8f, 20.2f) }
            path { m(11.2f, 20.2f); c(11.8f, 15.8f, 20.2f, 15.8f, 20.8f, 20.2f) }
            line(5.4f, 7.2f, 4.4f, 4.8f); line(18.6f, 7.2f, 19.6f, 4.8f) // ears up
        }
        ArtMotif.Bone -> { // chew, not dinner: knobbly ends, thick shaft
            drawLine(color, at(7.2f, 7.2f), at(16.8f, 16.8f),
                strokeWidth = 3.4f * u, cap = StrokeCap.Round)
            drawCircle(color, radius = 2.9f * u, center = at(5.6f, 8.6f))
            drawCircle(color, radius = 2.9f * u, center = at(8.6f, 5.6f))
            drawCircle(color, radius = 2.9f * u, center = at(15.4f, 18.4f))
            drawCircle(color, radius = 2.9f * u, center = at(18.4f, 15.4f))
        }
        ArtMotif.Cross -> { // vet cross in a ring
            drawCircle(color, radius = 8.6f * u, center = at(12f, 12f), style = stroke)
            line(12f, 7.8f, 12f, 16.2f); line(7.8f, 12f, 16.2f, 12f)
        }
        ArtMotif.Search -> {
            drawCircle(color, radius = 6.2f * u, center = at(10.5f, 10.5f), style = stroke)
            drawLine(color, at(15.2f, 15.2f), at(20.2f, 20.2f),
                strokeWidth = 2.2f * u, cap = StrokeCap.Round)
        }
        ArtMotif.Chart -> { // trend / weight, rising
            line(4f, 4f, 4f, 20f); line(4f, 20f, 20.5f, 20f)
            path { m(7f, 15.5f); l(10.8f, 11f); l(13.8f, 13.4f); l(18.6f, 7.2f) }
            drawCircle(color, radius = 1.4f * u, center = at(18.6f, 7.2f))
        }
        ArtMotif.Camera -> { // moments worth keeping
            path { m(8.5f, 7f); l(10f, 4.5f); l(14f, 4.5f); l(15.5f, 7f) }
            path {
                m(5.5f, 7f); l(18.5f, 7f); c(19.8f, 7f, 20.5f, 7.8f, 20.5f, 9.2f)
                l(20.5f, 17.8f); c(20.5f, 19.2f, 19.8f, 20f, 18.5f, 20f)
                l(5.5f, 20f); c(4.2f, 20f, 3.5f, 19.2f, 3.5f, 17.8f)
                l(3.5f, 9.2f); c(3.5f, 7.8f, 4.2f, 7f, 5.5f, 7f); close()
            }
            drawCircle(color, radius = 3.6f * u, center = at(12f, 13.5f), style = stroke)
            drawCircle(color, radius = 1.1f * u, center = at(17.8f, 10f))
        }
        ArtMotif.Box -> { // a pack, sealed: lid lines to the middle
            path {
                m(4f, 8f); l(12f, 4f); l(20f, 8f); l(20f, 16f)
                l(12f, 20f); l(4f, 16f); close()
            }
            path { m(4f, 8f); l(12f, 12f); l(20f, 8f) }
            line(12f, 12f, 12f, 20f)
        }
        ArtMotif.None -> Unit
    }
}

/**
 * Round dog avatar: gradient disc, the dog's illustrated face (seeded by
 * name, so Milo always looks like Milo), a clean ring, and the initial as a
 * small badge. Falls back gracefully for a blank name.
 */
@Composable
fun DogAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp
) {
    val seed = remember(name) { abs(name.trim().lowercase().hashCode()) }
    // Breed cards pass the breed name as the avatar name: those dogs must
    // be breed-true (a husky avatar, not a seeded random coat). A pet's
    // own name matches no breed and keeps its seeded individual look.
    val breedLook = remember(name) { breedLookFor(name) }
    val coat = Coats[breedLook?.coat ?: seed.mod(Coats.size)]
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) { contentDescription = if (name.isBlank()) "Dog avatar" else "$name's avatar" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(coat.backdrop)
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            DogIllustration(
                seed = seed,
                happy = true,
                context = ArtContext.Profile,
                breedName = if (breedLook != null) name else "",
                modifier = Modifier.fillMaxSize()
            )
        }
        if (name.isNotBlank() && size >= 44.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.34f)
                    .clip(CircleShape)
                    .background(PawColors.Berry)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Designed fallback for an image slot whose pack image has not arrived
 * (or never will — Woofz lessons, most articles, breeds today). The
 * slot is never empty or broken: biscuit paper, the seeded dog, done.
 * No spinner, no "downloading" text, no download button — when the
 * pack lands, PackImage swaps the real image in over this.
 * Size comes from the caller's modifier, exactly like the real image.
 */
@Composable
fun PackImageFallback(
    modifier: Modifier = Modifier,
    seed: Int = 0,
    contentDescription: String? = null,
    context: ArtContext = ArtContext.Lesson,
    title: String = "",
    breedName: String = ""
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Wide slots (lesson covers, article headers) used to be a small
        // dog marooned in biscuit. The subject glyph now echoes faintly
        // at both sides and a paw trail crosses the floor — berry on
        // biscuit, never decoration on a serious subject.
        val mood = artMoodFor(title, context)
        val motif = artMotifFor(title, context)
        if (mood != DogMood.Serious) {
            Canvas(modifier = Modifier.fillMaxSize().clearAndSetSemantics { }) {
                if (size.width > size.height * 1.25f) {
                    val glyph = size.height * 0.46f
                    if (motif != ArtMotif.None) {
                        drawArtMotif(
                            motif, Offset(size.width * 0.13f, size.height * 0.42f),
                            glyph, PawColors.Berry.copy(alpha = 0.16f)
                        )
                        drawArtMotif(
                            motif, Offset(size.width * 0.87f, size.height * 0.42f),
                            glyph, PawColors.Berry.copy(alpha = 0.10f)
                        )
                    } else {
                        drawPawPrint(
                            PawColors.Berry, Offset(size.width * 0.13f, size.height * 0.42f),
                            glyph * 0.8f, alpha = 0.14f
                        )
                        drawPawPrint(
                            PawColors.Berry, Offset(size.width * 0.87f, size.height * 0.42f),
                            glyph * 0.8f, alpha = 0.09f
                        )
                    }
                    val trailY = size.height * 0.88f
                    val step = size.width / 7f
                    for (i in 0..6) {
                        drawPawPrint(
                            PawColors.Berry,
                            Offset(step * (i + 0.5f), trailY + if (i % 2 == 0) 0f else size.height * 0.045f),
                            size.height * 0.11f,
                            alpha = 0.10f + 0.02f * (i % 3)
                        )
                    }
                }
            }
        }
        DogIllustration(
            seed = seed,
            context = context,
            title = title,
            breedName = breedName,
            modifier = Modifier.fillMaxSize(0.72f)
        )
    }
}

/**
 * Onboarding stage art, ready to wire when Onboarding.kt is free
 * (it was mid-compile-fix during this lane, so no call site was
 * touched). Each stage says where the owner is: home for welcome,
 * a heart for the name, the breed's own dog for the breed step,
 * a target while the plan builds, a ribbon when it is ready.
 * Suggested call sites, one line each:
 *   WelcomeStep  -> OnboardingArt(stage = "welcome", modifier = size(190.dp))
 *   name step    -> OnboardingArt(stage = "name", dogName = name, size(72.dp))
 *   breed step   -> OnboardingArt(stage = "breed", breedName = breed, size(120.dp))
 *   BuildingStep -> OnboardingArt(stage = "building", dogName = dogName, size(180.dp))
 *   plan ready   -> OnboardingArt(stage = "ready", dogName = dog.name, size(104.dp))
 */
@Composable
fun OnboardingArt(
    stage: String,
    modifier: Modifier = Modifier,
    dogName: String = "",
    breedName: String = ""
) {
    val s = stage.lowercase()
    val (title, context) = when {
        s.hasAny("welcome", "home") -> "Welcome home" to ArtContext.Profile
        s.hasAny("name") -> "Love, $dogName" to ArtContext.Profile
        s.hasAny("breed") -> "" to ArtContext.Breed
        s.hasAny("build", "plan") -> "Building the plan" to ArtContext.Course
        s.hasAny("ready", "done", "complete") -> "Plan complete" to ArtContext.Celebration
        else -> "Welcome home" to ArtContext.Profile
    }
    DogIllustration(
        // Stable while the name is being typed; once the plan builds,
        // the same seeded dog as the profile avatar (DogAvatar's seed).
        seed = when {
            s.hasAny("build", "plan", "ready", "done", "complete") &&
                dogName.isNotBlank() ->
                abs(dogName.trim().lowercase().hashCode())
            breedName.isNotBlank() -> artSeedFor(breedName)
            else -> artSeedFor(stage)
        },
        context = context,
        title = title,
        breedName = breedName,
        modifier = modifier
    )
}

// ---------------------------------------------------------------------------
// Celebration burst — paws, confetti and sparkles fountain up when `trigger`
// changes to a new positive value. Deterministic per trigger, fades out and
// leaves nothing behind. Overlay it (fillMaxSize) above the celebration card.
// ---------------------------------------------------------------------------

private data class Particle(
    val angle: Float, val speed: Float, val size: Float,
    val color: Color, val kind: Int, val spin: Float, val delay: Float
)

@Composable
fun CelebrationBurst(
    trigger: Int,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(durationMillis = 1900, easing = LinearEasing))
        }
    }
    val particles = remember(trigger) {
        val random = Random(trigger * 7919 + 13)
        val palette = listOf(
            PawColors.Berry, Color(0xFFB07D2B), Color(0xFFA84A28),
            PawColors.BerryBright, Color(0xFFF0C987), PawColors.InkSoft
        )
        List(46) { i ->
            Particle(
                angle = (-90f + random.nextFloat() * 130f - 65f), // fountain upward
                speed = 0.55f + random.nextFloat() * 0.75f,
                size = 0.018f + random.nextFloat() * 0.030f,
                color = palette[i % palette.size],
                kind = i % 4, // 0 paw, 1 circle, 2 confetti rect, 3 sparkle
                spin = (random.nextFloat() - 0.5f) * 540f,
                delay = random.nextFloat() * 0.16f
            )
        }
    }

    if (trigger <= 0 || progress.value <= 0f || progress.value >= 1f) {
        Box(modifier = modifier.clearAndSetSemantics { })
        return
    }

    Canvas(modifier = modifier.fillMaxSize().clearAndSetSemantics { }) {
        val t = progress.value
        val origin = Offset(size.width * 0.5f, size.height * 0.62f)
        val reach = size.minDimension

        // expanding halo ring
        val ringT = (t / 0.45f).coerceIn(0f, 1f)
        drawCircle(
            color = PawColors.Berry,
            radius = reach * 0.42f * FastOutSlowInEasing.transform(ringT),
            center = origin,
            alpha = 0.35f * (1f - ringT),
            style = Stroke(width = 3.dp.toPx() * (1f - ringT) + 1f)
        )

        for (particle in particles) {
            val local = ((t - particle.delay) / (1f - particle.delay)).coerceIn(0f, 1f)
            if (local <= 0f) continue
            val rad = particle.angle * PI.toFloat() / 180f
            val dist = reach * 0.52f * particle.speed * FastOutSlowInEasing.transform(local)
            val gravity = reach * 0.34f * local * local
            val pos = Offset(
                origin.x + cos(rad) * dist,
                origin.y + sin(rad) * dist + gravity
            )
            val alpha = (1f - local * local).coerceIn(0f, 1f)
            val extent = reach * particle.size * (0.7f + 0.3f * sin(local * PI.toFloat()))
            rotate(degrees = particle.spin * local, pivot = pos) {
                when (particle.kind) {
                    0 -> drawPawPrint(particle.color, pos, extent * 1.7f, alpha = alpha)
                    1 -> drawCircle(particle.color, radius = extent * 0.5f, center = pos, alpha = alpha)
                    2 -> drawRoundRect(
                        color = particle.color, alpha = alpha,
                        topLeft = Offset(pos.x - extent * 0.35f, pos.y - extent * 0.7f),
                        size = Size(extent * 0.7f, extent * 1.4f),
                        cornerRadius = CornerRadius(extent * 0.2f, extent * 0.2f)
                    )
                    else -> {
                        // Sparkle authored around the particle, in absolute pixels.
                        val r = extent
                        val w = r * 0.24f
                        val path = Path().apply {
                            moveTo(pos.x, pos.y - r)
                            cubicTo(pos.x + w, pos.y - w, pos.x + w, pos.y - w, pos.x + r, pos.y)
                            cubicTo(pos.x + w, pos.y + w, pos.x + w, pos.y + w, pos.x, pos.y + r)
                            cubicTo(pos.x - w, pos.y + w, pos.x - w, pos.y + w, pos.x - r, pos.y)
                            cubicTo(pos.x - w, pos.y - w, pos.x - w, pos.y - w, pos.x, pos.y - r)
                            close()
                        }
                        drawPath(path, particle.color, alpha = alpha)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Streak flame — flickering gradient flame in a warm pill with the day count.
// Zero streaks render muted (an invitation, not a punishment).
// ---------------------------------------------------------------------------

@Composable
fun StreakFlame(
    streak: Int,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "flameFlicker")
    val flicker by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flicker"
    )
    val lit = streak > 0
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (lit) Color(0xFFFBF0DC) else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = when {
                    streak <= 0 -> "No streak yet. Train today to start one."
                    streak == 1 -> "1 day streak"
                    else -> "$streak day streak"
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size(22.dp).clearAndSetSemantics { }) {
            val pen = Pen(this, if (lit) Color(0xFF8A5A10) else PawColors.InkSoft)
            // Flame leans and stretches with the flicker, anchored at its base.
            val lean = (flicker - 0.5f) * 5f
            val stretch = 1f + (flicker - 0.5f) * 0.10f
            withTransform({
                rotate(lean, pivot = pen.p(12f, 20f))
                scale(1f, stretch, pivot = pen.p(12f, 20f))
            }) {
                if (lit) {
                    // Outer flame in amber-orange, inner heart in bright gold.
                    val outer = Path().apply {
                        val a = pen.p(12f, 2.4f)
                        moveTo(a.x, a.y)
                        cubicTo(pen.p(13.6f, 5.8f).x, pen.p(13.6f, 5.8f).y, pen.p(18.6f, 8.6f).x, pen.p(18.6f, 8.6f).y, pen.p(18.6f, 14.1f).x, pen.p(18.6f, 14.1f).y)
                        cubicTo(pen.p(18.6f, 18.1f).x, pen.p(18.6f, 18.1f).y, pen.p(15.6f, 21f).x, pen.p(15.6f, 21f).y, pen.p(12f, 21f).x, pen.p(12f, 21f).y)
                        cubicTo(pen.p(8.4f, 21f).x, pen.p(8.4f, 21f).y, pen.p(5.4f, 18.1f).x, pen.p(5.4f, 18.1f).y, pen.p(5.4f, 14.3f).x, pen.p(5.4f, 14.3f).y)
                        cubicTo(pen.p(5.4f, 11.6f).x, pen.p(5.4f, 11.6f).y, pen.p(6.9f, 9.7f).x, pen.p(6.9f, 9.7f).y, pen.p(8.4f, 8f).x, pen.p(8.4f, 8f).y)
                        cubicTo(pen.p(8.6f, 10.1f).x, pen.p(8.6f, 10.1f).y, pen.p(9.5f, 11.4f).x, pen.p(9.5f, 11.4f).y, pen.p(10.8f, 12f).x, pen.p(10.8f, 12f).y)
                        cubicTo(pen.p(10.3f, 9.2f).x, pen.p(10.3f, 9.2f).y, pen.p(10.9f, 5.6f).x, pen.p(10.9f, 5.6f).y, a.x, a.y)
                        close()
                    }
                    drawPath(outer, Color(0xFFC96A3E))
                    val inner = Path().apply {
                        val a = pen.p(12f, 10.5f)
                        moveTo(a.x, a.y)
                        cubicTo(pen.p(13.8f, 13f).x, pen.p(13.8f, 13f).y, pen.p(15.2f, 14.8f).x, pen.p(15.2f, 14.8f).y, pen.p(15.2f, 16.6f).x, pen.p(15.2f, 16.6f).y)
                        cubicTo(pen.p(15.2f, 18.8f).x, pen.p(15.2f, 18.8f).y, pen.p(13.8f, 20.2f).x, pen.p(13.8f, 20.2f).y, pen.p(12f, 20.2f).x, pen.p(12f, 20.2f).y)
                        cubicTo(pen.p(10.2f, 20.2f).x, pen.p(10.2f, 20.2f).y, pen.p(8.8f, 18.8f).x, pen.p(8.8f, 18.8f).y, pen.p(8.8f, 16.6f).x, pen.p(8.8f, 16.6f).y)
                        cubicTo(pen.p(8.8f, 14.8f).x, pen.p(8.8f, 14.8f).y, pen.p(10.2f, 13f).x, pen.p(10.2f, 13f).y, a.x, a.y)
                        close()
                    }
                    drawPath(inner, Color(0xFFFFE9B8))
                } else {
                    flamePath(pen, filled = false)
                }
            }
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = streak.coerceAtLeast(0).toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = if (lit) Color(0xFF8A5A10) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
