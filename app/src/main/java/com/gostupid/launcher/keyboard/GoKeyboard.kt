package com.gostupid.launcher.keyboard

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.res.ResourcesCompat
import com.gostupid.launcher.R

// ---------- What's on the keyboard ----------

/** Keys that do something other than type their own label. */
enum class Special { Shift, Backspace, Symbols, MoreSymbols, Letters, Space, Enter }

/** One key. [weight] is its share of the row's width; letters are 1. */
data class Key(val label: String, val special: Special? = null, val weight: Float = 1f)

enum class Page { Letters, Symbols, MoreSymbols }

private fun letters(s: String) = s.map { Key(it.toString()) }

/** The rows for a page, top to bottom. */
fun keyboardRows(page: Page): List<List<Key>> {
    val bottom = { switchLabel: String, switchTo: Special ->
        listOf(Key(switchLabel, switchTo, 1.5f), Key(","), Key("space", Special.Space, 4.5f), Key("."), Key("enter", Special.Enter, 1.5f))
    }
    return when (page) {
        Page.Letters -> listOf(
            letters("qwertyuiop"),
            letters("asdfghjkl"),
            listOf(Key("shift", Special.Shift, 1.5f)) + letters("zxcvbnm") + Key("back", Special.Backspace, 1.5f),
            bottom("123", Special.Symbols),
        )
        Page.Symbols -> listOf(
            letters("1234567890"),
            letters("@#\$_&-+()/"),
            listOf(Key("=\\<", Special.MoreSymbols, 1.5f)) + letters("*\"':;!?") + Key("back", Special.Backspace, 1.5f),
            bottom("abc", Special.Letters),
        )
        Page.MoreSymbols -> listOf(
            letters("~`|\\{}[]<>"),
            letters("^%=÷×€£¥•°"),
            listOf(Key("123", Special.Symbols, 1.5f)) + letters("…©™✓§¿¡") + Key("back", Special.Backspace, 1.5f),
            bottom("abc", Special.Letters),
        )
    }
}

/** A key with the rectangle it occupies. */
class Placed(val key: Key, val rect: RectF)

/** Lays the rows out across [width], each row centred, [rowHeight] tall, starting at [top]. */
fun placeKeys(rows: List<List<Key>>, width: Float, top: Float, rowHeight: Float, side: Float): List<Placed> {
    // Every page shares one key width: a tenth of the usable width, so rows of nine sit inset like a real keyboard.
    val unit = (width - side * 2) / 10f
    return rows.flatMapIndexed { r, row ->
        val total = row.sumOf { it.weight.toDouble() }.toFloat() * unit
        var x = (width - total) / 2f
        row.map { k ->
            val w = k.weight * unit
            Placed(k, RectF(x, top + r * rowHeight, x + w, top + (r + 1) * rowHeight)).also { x += w }
        }
    }
}

/**
 * The key a touch means. Every touch lands on a key: one in a gap, off the end of a row, or just
 * above or below the keys goes to the nearest key, so there are no dead spots between them.
 */
fun keyAt(placed: List<Placed>, x: Float, y: Float): Placed? {
    placed.firstOrNull { it.rect.contains(x, y) }?.let { return it }
    if (placed.isEmpty()) return null
    val top = placed.minOf { it.rect.top }; val bottom = placed.maxOf { it.rect.bottom }
    val row = y.coerceIn(top, bottom - 1f)
    return placed.filter { row >= it.rect.top && row < it.rect.bottom }.minByOrNull { kotlin.math.abs(it.rect.centerX() - x) }
}

/** What the action key does in this field: one of the EditorInfo.IME_ACTION_* values, or null for a new line. */
fun enterAction(imeOptions: Int, inputType: Int): Int? {
    if (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return null
    if (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0 && imeOptions and EditorInfo.IME_MASK_ACTION == EditorInfo.IME_ACTION_UNSPECIFIED) return null
    return when (val action = imeOptions and EditorInfo.IME_MASK_ACTION) {
        EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEARCH, EditorInfo.IME_ACTION_SEND, EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_DONE -> action
        else -> null
    }
}

/** Number and phone fields open on the numbers page. */
fun startPage(inputType: Int): Page = when (inputType and InputType.TYPE_MASK_CLASS) {
    InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> Page.Symbols
    else -> Page.Letters
}

// ---------- The keys, drawn ----------

/**
 * The keyboard as a plain drawn view: black, round-ended keys, Outfit. A pressed key turns white and
 * shows its letter above your thumb. Above the keys, where the field allows it, a strip of up to
 * three words: the likeliest in the middle.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val onKey: (Key) -> Unit, private val onSuggestion: (Int) -> Unit = {}) : View(context) {
    /** The words above the keys, or null where the field takes no suggestions (the strip then isn't there at all). */
    var strip: Strip? = null
        set(value) {
            val resize = (field == null) != (value == null)
            field = value
            if (resize) { requestLayout(); relayout() }
            invalidate()
        }
    private var stripDown = -1
    var page = Page.Letters
        set(value) { field = value; relayout(); invalidate() }
    /** 0 = lower case, 1 = next letter capital, 2 = caps lock. */
    var shift = 0
        set(value) { field = value; invalidate() }
    var actionLabel = "↵"
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density
    private val rowHeight = 58 * density
    private val padTop = 6 * density
    private val stripHeight get() = if (strip != null) 44 * density else 0f
    // Android draws its own strip along the bottom while a keyboard is up (switch keyboard, hide
    // keyboard, the home gesture bar). The keys stop above it, however tall it is on this phone.
    private var systemStrip = 0
    private val padBottom get() = maxOf(14 * density, systemStrip + 6 * density)
    private var placed: List<Placed> = emptyList()
    private val pressed = HashMap<Int, Placed>()   // pointer id → key
    private val repeat = Handler(Looper.getMainLooper())
    private var repeating: Runnable? = null

    private val outfit: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.outfit_400) }.getOrNull() ?: Typeface.DEFAULT
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    init {
        setBackgroundColor(Color.BLACK)
        setOnApplyWindowInsetsListener { _, insets -> noteStrip(insets); insets }
    }

    private fun noteStrip(insets: android.view.WindowInsets?) {
        val types = android.view.WindowInsets.Type.navigationBars() or android.view.WindowInsets.Type.tappableElement() or android.view.WindowInsets.Type.captionBar()
        val bottom = insets?.getInsets(types)?.bottom ?: return
        if (bottom != systemStrip) { systemStrip = bottom; requestLayout() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        noteStrip(rootWindowInsets)
        requestApplyInsets()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        noteStrip(rootWindowInsets)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (stripHeight + padTop + rowHeight * 4 + padBottom).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = relayout()

    private fun relayout() {
        if (width > 0) placed = placeKeys(keyboardRows(page), width.toFloat(), stripHeight + padTop, rowHeight, 4 * density)
    }

    private fun shown(key: Key): String = when (key.special) {
        Special.Shift -> if (shift == 2) "⇪" else "⇧"
        Special.Backspace -> "⌫"
        Special.Space -> ""
        Special.Enter -> actionLabel
        null -> if (page == Page.Letters && shift > 0) key.label.uppercase() else key.label
        else -> key.label
    }

    override fun onDraw(canvas: Canvas) {
        drawStrip(canvas)
        val gapX = 2.5f * density
        val gapY = 5f * density
        for (p in placed) {
            val down = pressed.containsValue(p)
            val lit = down || (p.key.special == Special.Shift && shift > 0) || (p.key.special == Special.Enter && !down && actionLabel != "↵")
            // Round-ended keys that fill their space: tall enough for a thumb, with only a sliver between them.
            val r = RectF(p.rect.left + gapX, p.rect.top + gapY, p.rect.right - gapX, p.rect.bottom - gapY)
            val radius = minOf(r.width(), r.height()) / 2
            fill.color = when {
                down -> Color.WHITE
                lit -> Color.WHITE
                p.key.special == null || p.key.special == Special.Space -> 0xFF181818.toInt()
                else -> 0xFF0C0C0C.toInt()
            }
            canvas.drawRoundRect(r, radius, radius, fill)
            val label = shown(p.key)
            if (label.isEmpty()) continue
            val special = p.key.special != null
            text.typeface = if (special && label.length == 1 && !label[0].isLetterOrDigit()) Typeface.DEFAULT else outfit
            text.textSize = (if (special && label.length > 1) 15 else 23) * density
            text.color = if (down || lit) Color.BLACK else if (special) 0xFF9A9A9A.toInt() else 0xFFF4F4F4.toInt()
            canvas.drawText(label, r.centerX(), r.centerY() - (text.descent() + text.ascent()) / 2, text)
        }
        // The letter under your thumb, shown above it.
        for (p in pressed.values) {
            if (p.key.special != null) continue
            val w = maxOf(p.rect.width() + 10 * density, 46 * density)
            val h = 54 * density
            val left = (p.rect.centerX() - w / 2).coerceIn(2 * density, width - w - 2 * density)
            val top = (p.rect.top - h + 2 * density).coerceAtLeast(2 * density)
            val bubble = RectF(left, top, left + w, top + h)
            fill.color = Color.WHITE
            canvas.drawRoundRect(bubble, 16 * density, 16 * density, fill)
            text.typeface = outfit; text.textSize = 28 * density; text.color = Color.BLACK
            canvas.drawText(shown(p.key), bubble.centerX(), bubble.centerY() - (text.descent() + text.ascent()) / 2, text)
        }
    }

    /** Where each suggestion sits: three equal slots across the top. */
    private fun slot(i: Int) = RectF(width / 3f * i, 0f, width / 3f * (i + 1), stripHeight)

    private fun drawStrip(canvas: Canvas) {
        val s = strip ?: return
        val words = s.words
        // One word takes the middle; two or three read left to right with the likeliest in the middle.
        words.forEachIndexed { n, word ->
            val i = if (words.size == 1) 1 else n
            val r = slot(i)
            val best = n == s.best
            if (stripDown == i) { fill.color = 0xFF202020.toInt(); canvas.drawRoundRect(RectF(r.left + 4 * density, r.top + 5 * density, r.right - 4 * density, r.bottom - 3 * density), 16 * density, 16 * density, fill) }
            text.typeface = outfit
            text.textSize = 18 * density
            text.color = if (best) 0xFFF4F4F4.toInt() else 0xFF8C8C8C.toInt()
            val label = if (text.measureText(word) > r.width() - 12 * density) word.take(((r.width() - 12 * density) / text.measureText("n")).toInt().coerceAtLeast(3)) + "…" else word
            canvas.drawText(label, r.centerX(), r.centerY() + 1 * density - (text.descent() + text.ascent()) / 2, text)
        }
    }

    /** Which suggestion a touch in the strip is on: its index in [Strip.words], or -1. */
    private fun suggestionAt(x: Float): Int {
        val words = strip?.words ?: return -1
        val i = (x / (width / 3f)).toInt().coerceIn(0, 2)
        return when { words.size == 1 -> if (i == 1) 0 else -1; i < words.size -> i; else -> -1 }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        // A touch that starts in the strip picks a word; it never becomes a key press.
        if (strip != null && e.actionMasked == MotionEvent.ACTION_DOWN && e.y < stripHeight) {
            stripDown = (e.x / (width / 3f)).toInt().coerceIn(0, 2); invalidate(); return true
        }
        if (stripDown >= 0) {
            if (e.actionMasked == MotionEvent.ACTION_UP) {
                val picked = if (e.y < stripHeight + 12 * density) suggestionAt(e.x) else -1
                stripDown = -1
                if (picked >= 0) { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onSuggestion(picked) }
            } else if (e.actionMasked == MotionEvent.ACTION_CANCEL) stripDown = -1
            invalidate()
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val k = keyAt(placed, e.getX(i), e.getY(i)) ?: return true
                pressed[e.getPointerId(i)] = k
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                if (k.key.special == Special.Backspace) {
                    // Hold backspace: it fires straight away, then repeats.
                    onKey(k.key)
                    repeating = object : Runnable { override fun run() { onKey(k.key); repeat.postDelayed(this, 45) } }.also { repeat.postDelayed(it, 380) }
                }
            }
            MotionEvent.ACTION_MOVE -> for (n in 0 until e.pointerCount) {
                // Sliding off a key onto its neighbour before lifting types the neighbour.
                val id = e.getPointerId(n)
                val was = pressed[id] ?: continue
                if (was.key.special == Special.Backspace) continue
                keyAt(placed, e.getX(n), e.getY(n))?.let { if (it !== was) pressed[id] = it }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val k = pressed.remove(e.getPointerId(i))
                if (k?.key?.special == Special.Backspace) stopRepeat() else k?.let { onKey(it.key) }
            }
            MotionEvent.ACTION_CANCEL -> { pressed.clear(); stopRepeat() }
        }
        invalidate()
        return true
    }

    private fun stopRepeat() { repeating?.let(repeat::removeCallbacks); repeating = null }

    override fun onDetachedFromWindow() { stopRepeat(); super.onDetachedFromWindow() }
}

// ---------- The keyboard service ----------

/**
 * GoStupid's own keyboard: Android shows it wherever there's something to type into. Where the field
 * allows, it offers words as you type, fixes a slip when you press space, and puts back what you
 * typed if you press backspace straight after. What it learns of your own words stays on the phone.
 */
class GoKeyboard : InputMethodService() {
    private var view: KeyboardView? = null
    private var manualShift = false
    private var lastShiftTap = 0L

    @Volatile private var lexicon: Lexicon? = null
    private var mine: UserWords? = null
    /** Whether this field takes suggestions at all, and whether what's typed in it may be learned. */
    private var predicting = false
    private var learning = false
    /** The last correction made: what was typed, what it became. Backspace straight after undoes it. */
    private var lastFix: Pair<String, String>? = null
    /** Words kept after a correction was undone: not corrected again while the keyboard lives. */
    private val keep = HashSet<String>()

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("keyboard_words", Context.MODE_PRIVATE)
        mine = UserWords(
            prefs.all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap(),
        ) { all -> prefs.edit().clear().apply { all.forEach { (k, v) -> putInt(k, v) } }.apply() }
        // The list is read off the main thread; until it's there the keyboard simply offers nothing.
        Thread({
            runCatching { lexicon = Lexicon.load(assets.open("keyboard/en.txt.gz")) }.onFailure { Log.w("GoKeyboard", "No word list", it) }
            // Your contacts' first names are words too.
            runCatching { com.gostupid.launcher.contacts.ContactsRepository(this).all().forEach { c -> c.name.split(' ').firstOrNull()?.let { keep += it.lowercase() } } }
        }, "keyboard-words").start()
    }

    override fun onCreateInputView(): View = KeyboardView(this, ::press, ::pick).also { view = it }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val v = view ?: return
        val type = info?.inputType ?: 0
        v.page = startPage(type)
        manualShift = false
        lastFix = null
        predicting = KeyboardSetup.suggestions(this) && takesSuggestions(type)
        learning = predicting && (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0
        v.strip = if (predicting) Strip() else null
        v.actionLabel = when (enterAction(info?.imeOptions ?: 0, type)) {
            EditorInfo.IME_ACTION_SEARCH -> "⌕"
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEND, EditorInfo.IME_ACTION_NEXT -> "→"
            EditorInfo.IME_ACTION_DONE -> "✓"
            else -> "↵"
        }
        autoCapitalise()
        offer()
        runCatching { window?.window?.navigationBarColor = Color.BLACK }
        // Ask Android not to draw its own keyboard buttons under ours. Newer versions allow this;
        // where they don't, the keys simply sit above the strip.
        runCatching { window?.window?.insetsController?.hide(android.view.WindowInsets.Type.captionBar()) }
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        autoCapitalise()
        offer()
    }

    /** A capital at the start of a sentence, when the field asks for it and shift isn't held by hand. */
    private fun autoCapitalise() {
        val v = view ?: return
        if (v.shift == 2 || manualShift) return
        val info = currentInputEditorInfo ?: return
        val caps = runCatching { currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0 }.getOrDefault(0)
        v.shift = if (caps != 0) 1 else 0
    }

    /** The word the cursor is at the end of, or "" if it's mid-word or after a space. */
    private fun word(): String {
        val ic = currentInputConnection ?: return ""
        val after = runCatching { ic.getTextAfterCursor(1, 0) }.getOrNull()
        if (!after.isNullOrEmpty() && (after[0].isLetter() || after[0] == '\'')) return ""
        return wordAtEnd(runCatching { ic.getTextBeforeCursor(40, 0) }.getOrNull()?.toString().orEmpty())
    }

    /** Refreshes the strip for wherever the cursor now is. */
    private fun offer() {
        val v = view ?: return
        if (!predicting) return
        val words = lexicon
        v.strip = if (words == null) Strip() else suggest(word(), words, mine, keep)
    }

    /** A word from the strip was tapped: it takes the place of what's being typed, with a space after. */
    private fun pick(index: Int) = runCatching {
        val ic = currentInputConnection ?: return@runCatching
        val chosen = view?.strip?.words?.getOrNull(index) ?: return@runCatching
        val typed = word()
        // Choosing what you typed over its correction keeps it, for good.
        if (chosen == typed && lexicon?.has(typed) != true) { keep += typed.lowercase(); if (learning) mine?.learn(typed, kept = true) }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(typed.length, 0)
        ic.commitText("$chosen ", 1)
        ic.endBatchEdit()
        lastFix = null
        manualShift = false
        offer()
    }.onFailure { Log.w("GoKeyboard", "Suggestion failed", it) }.let { }

    /**
     * The word just finished (space, punctuation or return follows): a slip is put right, and a word
     * the list doesn't know is noted so that, typed again, it becomes one of yours.
     */
    private fun finishWord(ic: android.view.inputmethod.InputConnection) {
        if (!predicting) return
        val words = lexicon ?: return
        val typed = word()
        if (typed.isEmpty()) return
        val fix = if (KeyboardSetup.fixes(this)) suggest(typed, words, mine, keep).fix else null
        if (fix != null && fix != typed) {
            ic.deleteSurroundingText(typed.length, 0)
            ic.commitText(fix, 1)
            lastFix = typed to fix
        } else {
            lastFix = null
            if (learning && !words.has(typed)) mine?.learn(typed)
        }
    }

    /** Backspace straight after a correction puts back what you typed, and remembers not to change it again. */
    private fun undoFix(ic: android.view.inputmethod.InputConnection): Boolean {
        val (typed, fix) = lastFix ?: return false
        lastFix = null
        val before = runCatching { ic.getTextBeforeCursor(fix.length + 1, 0) }.getOrNull()?.toString() ?: return false
        if (before.length != fix.length + 1 || !before.startsWith(fix) || before.last().isLetterOrDigit()) return false
        ic.beginBatchEdit()
        ic.deleteSurroundingText(fix.length + 1, 0)
        ic.commitText(typed, 1)
        ic.endBatchEdit()
        keep += typed.lowercase()
        if (learning) mine?.learn(typed, kept = true)
        return true
    }

    private fun press(key: Key) = runCatching {
        val v = view ?: return@runCatching
        val ic = currentInputConnection ?: return@runCatching
        when (key.special) {
            Special.Shift -> {
                val now = System.currentTimeMillis()
                // Tap for one capital, tap twice quickly for caps lock, tap again to release.
                v.shift = when {
                    v.shift == 2 -> 0
                    v.shift == 1 && now - lastShiftTap < 350 -> 2
                    v.shift == 1 -> 0
                    else -> 1
                }
                manualShift = v.shift == 1
                lastShiftTap = now
            }
            // A real key event, so fields that listen for the delete key on an empty line hear it.
            Special.Backspace -> if (!undoFix(ic)) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            Special.Symbols -> v.page = Page.Symbols
            Special.MoreSymbols -> v.page = Page.MoreSymbols
            Special.Letters -> { v.page = Page.Letters; autoCapitalise() }
            Special.Space -> { ic.beginBatchEdit(); finishWord(ic); ic.commitText(" ", 1); ic.endBatchEdit(); manualShift = false }
            Special.Enter -> {
                finishWord(ic); lastFix = null
                val info = currentInputEditorInfo
                val action = enterAction(info?.imeOptions ?: 0, info?.inputType ?: 0)
                if (action != null) ic.performEditorAction(action) else ic.commitText("\n", 1)
            }
            null -> {
                val upper = v.page == Page.Letters && v.shift > 0
                val out = if (upper) key.label.uppercase() else key.label
                // Punctuation ends a word like a space does.
                if (out.length == 1 && out[0] in ",.!?;:") { ic.beginBatchEdit(); finishWord(ic); ic.commitText(out, 1); ic.endBatchEdit() }
                else { ic.commitText(out, 1); lastFix = null }
                if (v.shift == 1) { v.shift = 0 }
                manualShift = false
            }
        }
        if (key.special != Special.Shift) offer()
    }.onFailure { Log.w("GoKeyboard", "Key failed", it) }.let { }
}

/** The letters (and apostrophes) at the very end of some text: the word being typed. */
fun wordAtEnd(before: String): String = before.takeLastWhile { it.isLetter() || it == '\'' }.trimStart('\'')

/**
 * Whether a field should get suggestions: ordinary text only. Not passwords, addresses or anything
 * the app marked as taking none (the say-it line, which has suggestions of its own).
 */
fun takesSuggestions(inputType: Int): Boolean {
    if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
    if (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0) return false
    return when (inputType and InputType.TYPE_MASK_VARIATION) {
        InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_URI, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_FILTER -> false
        else -> true
    }
}

// ---------- Making it the phone's keyboard ----------

/**
 * Switches GoStupid's keyboard on as the phone's keyboard, or hands back to the one before it.
 * This writes Android's own keyboard settings, which GoStupid may do on GoStupidOS; elsewhere it
 * fails quietly and the keyboard can be chosen in Android's settings instead.
 */
object KeyboardSetup {
    private const val PREFS = "layout"
    private const val ENABLED = "enabled_input_methods"
    private const val DEFAULT = "default_input_method"

    fun id(context: Context) = ComponentName(context, GoKeyboard::class.java).flattenToShortString()

    fun wanted(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("go_keyboard", true)

    /** The strip of words above the keys. */
    fun suggestions(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("keyboard_suggest", true)
    fun setSuggestions(context: Context, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("keyboard_suggest", on).apply()
    /** Putting slips right when you press space. */
    fun fixes(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("keyboard_fix", true)
    fun setFixes(context: Context, on: Boolean) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("keyboard_fix", on).apply()

    fun isCurrent(context: Context) = runCatching { Settings.Secure.getString(context.contentResolver, DEFAULT) == id(context) }.getOrDefault(false)

    /** Adds an id to Android's colon-separated list of enabled keyboards, once. */
    fun withEnabled(list: String?, id: String): String {
        val parts = list.orEmpty().split(':').filter { it.isNotBlank() }
        return if (parts.any { it.substringBefore(';') == id }) parts.joinToString(":") else (parts + id).joinToString(":")
    }

    fun apply(context: Context, on: Boolean = wanted(context)): Boolean = runCatching {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("go_keyboard", on).apply()
        val resolver = context.contentResolver
        val mine = id(context)
        val current = Settings.Secure.getString(resolver, DEFAULT)
        if (on) {
            if (current == mine) return@runCatching true
            if (!current.isNullOrBlank()) prefs.edit().putString("keyboard_before", current).apply()
            Settings.Secure.putString(resolver, ENABLED, withEnabled(Settings.Secure.getString(resolver, ENABLED), mine))
            Settings.Secure.putString(resolver, DEFAULT, mine)
        } else if (current == mine) {
            // Back to the keyboard that was there before, which stays enabled the whole time.
            val before = prefs.getString("keyboard_before", null)
                ?: Settings.Secure.getString(resolver, ENABLED).orEmpty().split(':').map { it.substringBefore(';') }.firstOrNull { it.isNotBlank() && it != mine }
            if (before != null) Settings.Secure.putString(resolver, DEFAULT, before)
        }
        true
    }.onFailure { Log.w("GoKeyboard", "Couldn't change the phone's keyboard", it) }.getOrDefault(false)
}
