package com.gostupid.launcher.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** The predictive strip, against the real word list that ships in the app. */
class PredictTest {
    companion object {
        lateinit var words: Lexicon
        @BeforeClass @JvmStatic fun load() { words = Lexicon.load(File("src/main/assets/keyboard/en.txt").inputStream()) }
    }

    /** Android's packaging unpacks and renames .gz assets, so one would not be found under its own name on the phone. */
    @Test
    fun noAssetIsGzipped() {
        assertTrue(File("src/main/assets").walk().none { it.isFile && it.extension == "gz" })
    }

    @Test
    fun theListIsThere() {
        assertTrue(words.size > 80_000)
        assertTrue(words.has("the")); assertTrue(words.has("The")); assertTrue(words.has("sourdough"))
        assertFalse(words.has("teh"))
        assertEquals("I", words.written("i"))
        assertEquals("London", words.written("london"))
        assertEquals("I'm", words.written("i'm"))
    }

    @Test
    fun aWordBeingTypedIsFinished() {
        assertEquals("the", words.completions("th", 1).single())
        assertTrue("tomorrow" in words.completions("tomo", 3))
        assertTrue("because" in words.completions("beca", 3))
        assertTrue(words.completions("zzzz").isEmpty())
        // The strip puts the likeliest in the middle.
        val strip = suggest("tomo", words)
        assertEquals("tomorrow", strip.words[strip.best])
        assertNull("a word on its way to being one isn't corrected", strip.fix)
        // Capitals carry over.
        assertEquals("Tomorrow", suggest("Tomo", words).let { it.words[it.best] })
    }

    @Test
    fun slipsOfTheThumbAreFixed() {
        fun fix(s: String) = suggest(s, words).fix
        assertEquals("the", fix("teh"))            // two letters swapped
        assertEquals("The", fix("Teh"))
        assertEquals("hello", fix("hrllo"))        // the key next door
        assertEquals("because", fix("becuase"))
        assertNull("part of a word isn't mistaken for a short one", fix("tomo"))
        assertEquals("don't", fix("dont"))         // the apostrophe left out
        assertEquals("I'm", fix("im"))
        assertEquals("I", fix("i"))
        assertEquals("message", fix("mesage"))     // a letter missed
        assertEquals("really", fix("reallly"))     // a letter doubled
        // Real words are left alone, however rare, and so is anything with nothing common nearby.
        assertNull(fix("their")); assertNull(fix("cant").takeIf { it != "can't" }); assertNull(fix("xqzvk"))
        // What you typed stays on offer, on the left, with the fix in the middle.
        assertEquals(listOf("teh", "the"), suggest("teh", words).words.take(2))
    }

    @Test
    fun namesAreOfferedNotForced() {
        val strip = suggest("london", words)
        assertNull(strip.fix)
        assertTrue("London" in strip.words)
    }

    @Test
    fun yourOwnWordsAreLearned() {
        var saved = emptyMap<String, Int>()
        val mine = UserWords { saved = it }
        assertFalse(mine.has("gostupid"))
        mine.learn("gostupid")
        assertFalse("once could be a typo", mine.has("gostupid"))
        mine.learn("GoStupid")
        assertTrue(mine.has("gostupid"))
        assertEquals(2, saved["gostupid"])
        // Kept on purpose after a correction: counts straight away, and is no longer corrected.
        mine.learn("priya", kept = true)
        assertTrue(mine.has("priya"))
        assertNull(suggest("priya", words, mine).fix)
        assertTrue("gostupid" in suggest("gost", words, mine).words)
        // Numbers and odd strings aren't words.
        mine.learn("abc123"); assertFalse(mine.all().containsKey("abc123"))
    }

    @Test
    fun neighbouringKeys() {
        assertTrue(Lexicon.near('q', 'w')); assertTrue(Lexicon.near('g', 't')); assertTrue(Lexicon.near('s', 'x'))
        assertFalse(Lexicon.near('q', 'p')); assertFalse(Lexicon.near('a', 'm'))
    }
}
