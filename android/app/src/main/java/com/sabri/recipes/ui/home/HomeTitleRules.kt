package com.sabri.recipes.ui.home

import androidx.compose.animation.core.Easing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.ui.theme.Motion
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.PI

// The rules of Home's title (HomeTitle.kt), without a phone around them, so they can be tested.

/** What a list on Home was loaded for: a category (null = All) and what's typed in the search. */
internal data class ListPlace(val category: Long?, val query: String) {
    val searching: Boolean get() = query.isNotBlank()
}

/** The line under the title: only its number rolls, [word] doesn't move. */
internal data class CountLine(val count: Int, val word: String) {
    override fun toString() = "$count $word"
}

internal object HomeSelection {
    /** [selected], or null (All) when that category is gone. [existing] is null while the categories load. */
    fun stillThere(selected: Long?, existing: Set<Long>?): Long? =
        selected?.takeIf { existing == null || it in existing }
}

internal object HomeTitleText {
    private const val All = "My stash"

    /** The title for the [selected] category (null = All). Null when it isn't among [categories] (yet). */
    fun title(selected: Long?, categories: List<CategoryName>): String? =
        if (selected == null) All else categories.firstOrNull { it.id == selected }?.name?.trim()

    /**
     * The line for [count] recipes in [place], out of [total] in the whole library; null = empty.
     * [count] and [total] are null while they load.
     */
    fun line(count: Int?, place: ListPlace, total: Int?): CountLine? = when {
        count == null -> null
        // "No recipes match." is already in the list.
        place.searching -> if (count == 0) null else CountLine(count, "found")
        // Nothing saved at all: the empty library says so.
        count == 0 && (place.category == null || total == null || total == 0) -> null
        else -> CountLine(count, if (count == 1) "recipe" else "recipes")
    }

    /** The title's style: big, small, or small and cut off with "…". */
    enum class Fit { BIG, SMALL, SMALL_CUT }

    /** Which style fits a word [big] or [small] px wide into [room] px. */
    fun fit(big: Float, small: Float, room: Float): Fit = when {
        big <= room -> Fit.BIG
        small <= room -> Fit.SMALL
        else -> Fit.SMALL_CUT
    }

    /**
     * Where [word] is cut into pieces that move one after another: the start of each piece, and the
     * end. A piece is what a person sees as one letter, with its accents. Only Latin, Greek and
     * Cyrillic names are cut; in other scripts letters can be joined, and an emoji can be several
     * characters, so there the whole word is one piece.
     */
    fun pieces(word: String): List<Int> {
        if (word.isEmpty()) return emptyList()
        return if (word.codePoints().allMatch(::canCut)) letters(word) else listOf(0, word.length)
    }

    /** [word] cut off with "…", as long as [fits] allows. Never in the middle of what looks like one letter. */
    fun cut(word: String, fits: (String) -> Boolean): String {
        val cuts = letters(word).drop(1).dropLast(1)
        fun until(end: Int) = word.substring(0, end).trimEnd() + "…"
        // The longest one that fits, by halving: names have no limit.
        var low = 0
        var high = cuts.size
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (fits(until(cuts[middle - 1]))) low = middle else high = middle - 1
        }
        return if (low == 0) "…" else until(cuts[low - 1])
    }

    private fun letters(word: String): List<Int> {
        val letters = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(word) }
        return generateSequence(letters.first()) { letters.next().takeIf { it != BreakIterator.DONE } }.toList()
    }

    private fun canCut(c: Int): Boolean = when (Character.UnicodeScript.of(c)) {
        Character.UnicodeScript.LATIN, Character.UnicodeScript.GREEK, Character.UnicodeScript.CYRILLIC -> true
        // Accents, but not the marks that turn a character into an emoji.
        Character.UnicodeScript.INHERITED -> Character.getType(c) == Character.NON_SPACING_MARK.toInt() && c !in 0xFE00..0xFE0F
        Character.UnicodeScript.COMMON -> Character.getType(c).toByte() in PlainTypes && Character.getDirectionality(c) !in RightToLeft
        else -> false
    }

    /** Digits, spaces, punctuation and signs. Emoji are other types. */
    private val PlainTypes = setOf(
        Character.DECIMAL_DIGIT_NUMBER, Character.SPACE_SEPARATOR, Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION,
        Character.START_PUNCTUATION, Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION,
        Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION, Character.MATH_SYMBOL, Character.CURRENCY_SYMBOL,
    )

    private val RightToLeft = setOf(
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC, Character.DIRECTIONALITY_ARABIC_NUMBER,
    )
}

/**
 * What Home's title remembers as long as the app runs, also while Home isn't on screen: whether it
 * has fallen in, how many recipes there were when I last saw Home, and the line under the title.
 */
internal class HomeTitleMemory {
    private var started = false

    /** The recipes in total when Home was last seen; null = not known yet. */
    private var seenTotal: Int? = null

    /** The line that's shown, for the list in [linePlace] (null: nothing has been loaded yet). */
    var line by mutableStateOf<CountLine?>(null)
        private set
    private var linePlace: ListPlace? = null

    /** Which way the number in [line] rolls. */
    var roll by mutableStateOf(Motion.Roll.NONE)
        private set

    /** The title hasn't fallen in yet: it stays hidden until [start]. */
    val startPending: Boolean get() = !started

    /** A shared link or a notification opened the app: the title is just there when I get to Home. */
    fun skipStart() {
        started = true
    }

    /** True once: the title falls in now. */
    fun start(): Boolean = startPending.also { started = true }

    /**
     * The recipes there were when the app started. Then an import from a shared link counts as new,
     * although Home was never on screen before it.
     */
    fun appStartedWith(total: Int) {
        if (seenTotal == null) seenTotal = total
    }

    /**
     * There are [total] recipes now. True when the yolk jumps for a new one: once, however many came,
     * and only when Home is [fullyVisible]; until then it waits. While [searching], or with the title
     * scrolled away, the new total is just taken over.
     */
    fun added(total: Int, fullyVisible: Boolean, searching: Boolean, titleVisible: Boolean): Boolean {
        val before = seenTotal
        if (before != null && !searching && !fullyVisible) return false
        seenTotal = total
        return before != null && total > before && !searching && titleVisible
    }

    /**
     * The list for [place] has loaded (null: not yet), and [now] is its line. A new number for the
     * same list waits until Home is [fullyVisible], so I see it roll.
     */
    fun show(now: CountLine?, place: ListPlace?, fullyVisible: Boolean) {
        if (place == null || (place == linePlace && !fullyVisible)) return
        roll = Motion.rollDirection(line?.count, now?.count)
        line = now
        linePlace = place
    }

    /** Home was opened anew. It starts at All, so another list's number would be wrong. */
    fun newHome() {
        if (linePlace == ListPlace(null, "")) return
        line = null
        linePlace = null
    }
}

/** One letter of the title: [y] dp below its place, [tall] of its height (its foot stays), [alpha] visible. */
internal data class LetterPose(val y: Float = 0f, val tall: Float = 1f, val alpha: Float = 1f)

/**
 * The yolk: [x] dp to the right of its place, [up] dp above the ground, [wide] times its width and
 * [tall] times its height (its bottom stays), turned by [turn] degrees.
 */
internal data class YolkPose(
    val x: Float = 0f,
    val up: Float = 0f,
    val wide: Float = 1f,
    val tall: Float = 1f,
    val turn: Float = 0f,
)

/** What the yolk can do, and how long it takes. */
internal enum class YolkMotion(val millis: Int) {
    /** A category was picked. */
    HOP(Motion.YolkHop),

    /** A recipe was added: high, then once more, small. */
    JUMP(Motion.YolkJump + Motion.YolkSmallHop),

    /** The app starts. */
    FALL(Motion.YolkFallDelay + Motion.YolkFall),

    /** The yolk was tapped. */
    ROLL(Motion.YolkRoll),

    /** The yolk was tapped, but there's no room to roll. */
    SMALL_HOP(Motion.YolkSmallHop),
}

/** Where the letters and the yolk are, for each moment (ms) since they started. */
internal object HomeTitleMotion {
    fun leaveDelay(letter: Int): Int = minOf(letter, Motion.TitleLetters - 1) * Motion.TitleLetterOutStep

    fun arriveDelay(letter: Int): Int = Motion.TitleLetterInStart + minOf(letter, Motion.TitleLetters - 1) * Motion.TitleLetterInStep

    /** When everything has arrived, for this many letters: the last letter, or the yolk at its new place. */
    fun lettersEnd(leaving: Int, arriving: Int): Int = maxOf(
        if (leaving == 0) 0 else leaveDelay(leaving - 1) + Motion.TitleLetterOut,
        if (arriving == 0) 0 else arriveDelay(arriving - 1) + Motion.TitleLetterIn,
        Motion.YolkMoveDelay + Motion.YolkMove,
    )

    fun leaving(letter: Int, millis: Float): LetterPose {
        val p = Motion.Exit.transform(progress(millis - leaveDelay(letter), Motion.TitleLetterOut))
        return LetterPose(y = mix(0f, -Motion.TitleLetterOutDp.toFloat(), p), tall = mix(1f, Motion.TitleLetterOutTall, p), alpha = 1f - p)
    }

    fun arriving(letter: Int, millis: Float): LetterPose {
        val p = Motion.SmallSpring.transform(progress(millis - arriveDelay(letter), Motion.TitleLetterIn))
        return LetterPose(y = Motion.TitleLetterInDp * (1f - p), tall = mix(Motion.TitleLetterInTall, 1f, p), alpha = p.coerceIn(0f, 1f))
    }

    /** How far the yolk has moved from the end of the old word (0) to the end of the new one (1). */
    fun yolkMoved(millis: Float): Float = Motion.Enter.transform(progress(millis - Motion.YolkMoveDelay, Motion.YolkMove))

    /** Tapping the yolk with [roomDp] to its right: it rolls, or only hops. */
    fun onTap(roomDp: Float): YolkMotion = if (roomDp >= Motion.YolkRollRoomDp) YolkMotion.ROLL else YolkMotion.SMALL_HOP

    /**
     * The yolk [millis] into [motion]. When it was still moving before ([from]), it goes on from
     * there and is in the new motion after [Motion.Short].
     */
    fun yolk(motion: YolkMotion, millis: Float, from: YolkPose = YolkPose()): YolkPose {
        val pose = when (motion) {
            YolkMotion.HOP -> hop(Motion.YolkHopDp, millis, Motion.YolkHop)
            YolkMotion.SMALL_HOP -> hop(Motion.YolkSmallHopDp, millis, Motion.YolkSmallHop)
            YolkMotion.JUMP ->
                if (millis < Motion.YolkJump) hop(Motion.YolkJumpDp, millis, Motion.YolkJump)
                else hop(Motion.YolkSmallHopDp, millis - Motion.YolkJump, Motion.YolkSmallHop)
            YolkMotion.FALL -> fall(progress(millis - Motion.YolkFallDelay, Motion.YolkFall))
            YolkMotion.ROLL -> roll(progress(millis, Motion.YolkRoll))
        }
        if (from == YolkPose() || millis >= Motion.Short) return pose
        return mix(from, pose, Motion.Settle.transform(progress(millis, Motion.Short)))
    }

    /** One moment of a yolk's movement; [easing] leads to the next one. */
    private class Key(val at: Float, val pose: YolkPose, val easing: Easing = Motion.Settle)

    /** Flat on the ground: [amount] 1 is the flattest. */
    private fun flat(amount: Float) = YolkPose(wide = mix(1f, Motion.YolkWide, amount), tall = mix(1f, Motion.YolkFlat, amount))

    private fun hop(height: Int, millis: Float, duration: Int): YolkPose = between(
        progress(millis, duration),
        Key(0f, YolkPose()),
        Key(0.13f, flat(0.75f), Motion.Toss),
        // A little long in the air.
        Key(0.47f, YolkPose(up = height.toFloat(), wide = 0.92f, tall = 1.1f), Motion.Fall),
        Key(0.76f, YolkPose()),
        Key(0.84f, flat(1f)),
        Key(1f, YolkPose()),
    )

    private fun fall(p: Float): YolkPose = between(
        p,
        Key(0f, YolkPose(up = Motion.YolkFallDp.toFloat()), Motion.Fall),
        Key(0.42f, YolkPose()),
        Key(0.5f, flat(1f), Motion.Toss),
        Key(0.7f, YolkPose(up = Motion.YolkBounceDp.toFloat()), Motion.Fall),
        Key(0.9f, YolkPose()),
        Key(0.95f, flat(0.375f)),
        Key(1f, YolkPose()),
    )

    private fun roll(p: Float): YolkPose = between(
        p,
        Key(0f, YolkPose()),
        Key(0.45f, rolled(Motion.YolkRollDp), Motion.Gentle),
        Key(0.85f, rolled(-Motion.YolkRollBackDp)),
        Key(1f, YolkPose()),
    )

    /** Rolled [dp] to the right without slipping: a good half turn at the far end. */
    private fun rolled(dp: Int) = YolkPose(x = dp.toFloat(), turn = dp / (PI.toFloat() * YolkSizeDp) * 360f)

    private fun between(p: Float, vararg keys: Key): YolkPose {
        val next = keys.indexOfFirst { it.at >= p }.coerceAtLeast(1)
        val a = keys[next - 1]
        val b = keys[next]
        return mix(a.pose, b.pose, a.easing.transform(((p - a.at) / (b.at - a.at)).coerceIn(0f, 1f)))
    }

    private fun progress(millis: Float, duration: Int): Float = (millis / duration).coerceIn(0f, 1f)

    private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun mix(a: YolkPose, b: YolkPose, t: Float) =
        if (t >= 1f) b
        else YolkPose(mix(a.x, b.x, t), mix(a.up, b.up, t), mix(a.wide, b.wide, t), mix(a.tall, b.tall, t), mix(a.turn, b.turn, t))
}

/** The yolk's size with the normal font size, in dp. It grows with the title. */
internal const val YolkSizeDp = 13
