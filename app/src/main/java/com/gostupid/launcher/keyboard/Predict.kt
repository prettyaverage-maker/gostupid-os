package com.gostupid.launcher.keyboard

import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * The keyboard's words: what counts as a word, what the start of one could become, and what a slip
 * of the thumb was meant to be. Built from the English list in Android's own keyboard (see
 * tools/keyboard/build-wordlist.py). Everything here works on the phone; nothing typed is sent anywhere.
 */
class Lexicon(entries: List<Entry>, private val slips: Map<String, String> = emptyMap()) {
    /** A word as it is written ("I'm", "London"), how common it is (1-255), and whether it may be offered. */
    data class Entry(val word: String, val freq: Int, val hidden: Boolean = false)

    private val sorted = entries.sortedBy { it.word.lowercase() }
    private val keys = Array(sorted.size) { sorted[it].word.lowercase() }
    private val shown = Array(sorted.size) { sorted[it].word }
    private val freq = IntArray(sorted.size) { if (sorted[it].hidden) 0 else sorted[it].freq }

    val size get() = keys.size

    private fun index(lower: String): Int = keys.binarySearch(lower)

    fun has(word: String) = index(word.lowercase()) >= 0

    /** The word as it's normally written ("i" is "I", "london" is "London"), or null if it isn't one. */
    fun written(word: String): String? = index(word.lowercase()).takeIf { it >= 0 }?.let { shown[it] }

    fun freqOf(word: String): Int = index(word.lowercase()).let { if (it >= 0) freq[it] else 0 }

    /** The commonest words that start with [prefix], commonest first. The prefix itself is left out. */
    fun completions(prefix: String, limit: Int = 3): List<String> {
        val p = prefix.lowercase()
        if (p.isEmpty()) return emptyList()
        var i = index(p).let { if (it >= 0) it else -it - 1 }
        val best = ArrayList<Int>()
        while (i < keys.size && keys[i].startsWith(p)) {
            if (keys[i] != p && freq[i] > 0) best += i
            i++
        }
        // A longer word has to be a good deal commoner to beat a short one: "the" before "thermodynamics".
        return best.sortedByDescending { freq[it] * 4 - (keys[it].length - p.length) }.take(limit).map { shown[it] }
    }

    /**
     * What [typed] was probably meant to be, if it isn't a word: a known slip ("im" for "I'm"), or a
     * common word one slip away: two letters swapped, a neighbouring key hit, a letter missed or
     * doubled, an apostrophe left out. Null if it's already a word or nothing common is that close.
     */
    fun correction(typed: String): String? {
        val t = typed.lowercase()
        if (t.length < 2 || t.length > 24) return null
        slips[t]?.let { return it }
        if (has(t)) return null
        var best = -1
        var bestScore = 0
        fun offer(candidate: String, bonus: Int) {
            val i = index(candidate)
            if (i < 0 || freq[i] < MIN_FREQ) return
            val score = freq[i] + bonus - if (candidate[0] != t[0]) 20 else 0
            if (score > bestScore) { bestScore = score; best = i }
        }
        val chars = t.toCharArray()
        // Two letters the wrong way round.
        for (i in 0 until chars.size - 1) if (chars[i] != chars[i + 1]) {
            val c = chars.clone(); c[i] = chars[i + 1]; c[i + 1] = chars[i]
            offer(String(c), 45)
        }
        // One wrong letter. The key next door is a slip; a key across the keyboard only counts in a long
        // word, where landing on a real word by chance is unlikely.
        if (t.length >= 3) for (i in chars.indices) for (l in LETTERS) if (l != chars[i]) {
            val close = near(chars[i], l)
            if (!close && t.length < 6) continue
            val c = chars.clone(); c[i] = l
            offer(String(c), if (close) 35 else 0)
        }
        // The apostrophe left out, or (in a word long enough to tell) a letter missed.
        for (i in 1..t.length) offer(t.substring(0, i) + '\'' + t.substring(i), 55)
        if (t.length >= 4) for (i in 0..t.length) for (l in LETTERS) offer(t.substring(0, i) + l + t.substring(i), 10)
        // A letter too many: a double tap, or the neighbour caught on the way past.
        if (t.length >= 4) for (i in chars.indices) {
            val slip = (i > 0 && chars[i] == chars[i - 1]) || (i > 0 && near(chars[i], chars[i - 1])) || (i < chars.size - 1 && near(chars[i], chars[i + 1]))
            if (!slip && t.length < 6) continue
            offer(t.removeRange(i, i + 1), if (slip) 30 else 5)
        }
        return if (best >= 0 && bestScore >= MIN_SCORE) shown[best] else null
    }

    companion object {
        private const val MIN_FREQ = 70      // a correction has to be to a common word
        private const val MIN_SCORE = 95
        private val LETTERS = ('a'..'z').toList()
        private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        // Where each letter's key is, in key widths: the second row sits half a key in, the third a key and a half.
        private val AT: Map<Char, Pair<Float, Float>> = ROWS.flatMapIndexed { r, row ->
            row.mapIndexed { i, c -> c to (i + listOf(0f, .5f, 1.5f)[r] to r.toFloat()) }
        }.toMap()

        /** Whether two letters' keys touch. */
        fun near(a: Char, b: Char): Boolean {
            val (ax, ay) = AT[a] ?: return false
            val (bx, by) = AT[b] ?: return false
            return kotlin.math.abs(ax - bx) <= 1.1f && kotlin.math.abs(ay - by) <= 1f
        }

        /** Reads the list the build script wrote (gzipped lines of word, frequency and flags). */
        fun load(stream: InputStream): Lexicon = GZIPInputStream(stream).bufferedReader().use { parse(it.lineSequence()) }

        fun parse(lines: Sequence<String>): Lexicon {
            val entries = ArrayList<Entry>(100_000)
            val slips = HashMap<String, String>()
            for (line in lines) {
                val parts = line.split('\t')
                if (parts.size < 2) continue
                if (parts[1] == "=") { if (parts.size >= 3) slips[parts[0]] = parts[2] }
                else parts[1].toIntOrNull()?.let { entries += Entry(parts[0], it, parts.getOrNull(2) == "x") }
            }
            return Lexicon(entries, slips)
        }
    }
}

/**
 * Words you use that the list doesn't have: names, slang, anything typed more than once or kept
 * after a correction. Kept on the phone only. [save] is called with the whole set when it changes.
 */
class UserWords(initial: Map<String, Int> = emptyMap(), private val save: (Map<String, Int>) -> Unit = {}) {
    private val counts = HashMap(initial)

    /** A word counts as yours once it has been typed twice, or kept once on purpose. */
    fun has(word: String) = (counts[word.lowercase()] ?: 0) >= 2

    /** Notes a word that isn't in the list. [kept] means you chose it over a correction, so it counts at once. */
    fun learn(word: String, kept: Boolean = false) {
        val w = word.lowercase()
        if (w.length < 2 || w.length > 24 || w.any { !it.isLetter() && it != '\'' }) return
        counts[w] = minOf(999, (counts[w] ?: 0) + if (kept) 2 else 1)
        // Forget the least used once there are too many.
        if (counts.size > MAX) counts.entries.sortedBy { it.value }.take(counts.size - MAX + 200).forEach { counts.remove(it.key) }
        save(HashMap(counts))
    }

    fun completions(prefix: String, limit: Int = 2): List<String> {
        val p = prefix.lowercase()
        return counts.entries.filter { it.value >= 2 && it.key.startsWith(p) && it.key != p }.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    fun all(): Map<String, Int> = HashMap(counts)

    companion object { private const val MAX = 3000 }
}

/** What the strip above the keys shows: up to three words, the likeliest in the middle. */
data class Strip(val words: List<String> = emptyList(), val best: Int = -1, val fix: String? = null)

/** [word] in the case of what was typed: "Teh" gives "The", "TEH" gives "THE", "i" gives "I". */
fun inCaseOf(typed: String, word: String): String = when {
    typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase()
    typed.isNotEmpty() && typed[0].isUpperCase() -> word.replaceFirstChar { it.uppercase() }
    else -> word
}

/**
 * The suggestions for the word being typed. A word that isn't one gets its likely correction in the
 * middle (what space will change it to, as [Strip.fix]) with what you typed on the left to keep it.
 * Otherwise the likeliest ways the word could finish, best in the middle.
 */
fun suggest(typed: String, lexicon: Lexicon, user: UserWords? = null, keep: Set<String> = emptySet()): Strip {
    if (typed.isEmpty() || typed.none { it.isLetter() }) return Strip()
    val lower = typed.lowercase()
    val known = lexicon.has(lower) || user?.has(lower) == true || lower in keep
    val written = lexicon.written(lower)
    // A word normally written with a capital: "I" always is; a name ("london") is only offered, since "turkey" is also a bird.
    val proper = written?.takeIf { typed == lower && it != lower && it.lowercase() == lower }
    val fix = when {
        proper != null && (lower == "i" || lower.startsWith("i'")) -> proper
        known -> null
        else -> lexicon.correction(lower)?.let { inCaseOf(typed, it) }
    }
    val more = (listOfNotNull(proper) + user?.completions(lower).orEmpty() + lexicon.completions(lower, 4))
        .map { if (it === proper) it else inCaseOf(typed, it) }.filter { it != typed && it != fix }.distinct()
    return if (fix != null) {
        // Keep what you typed · the correction · the next likeliest.
        Strip(listOf(typed, fix) + more.take(1), best = 1, fix = fix)
    } else when (more.size) {
        0 -> Strip()
        1 -> Strip(more, best = 0)
        2 -> Strip(listOf(more[1], more[0]), best = 1)
        else -> Strip(listOf(more[1], more[0], more[2]), best = 1)
    }
}
