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

/** The key under a touch, or the nearest one in that row if the touch lands in a gap. */
fun keyAt(placed: List<Placed>, x: Float, y: Float): Placed? =
    placed.firstOrNull { it.rect.contains(x, y) }
        ?: placed.filter { y >= it.rect.top && y < it.rect.bottom }.minByOrNull { kotlin.math.abs(it.rect.centerX() - x) }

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
 * The keyboard as a plain drawn view: black, round keys, Outfit. Letter keys are circles; the wide
 * keys are the same shape stretched. A pressed key turns white. No pop-ups, no suggestions.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val onKey: (Key) -> Unit) : View(context) {
    var page = Page.Letters
        set(value) { field = value; relayout(); invalidate() }
    /** 0 = lower case, 1 = next letter capital, 2 = caps lock. */
    var shift = 0
        set(value) { field = value; invalidate() }
    var actionLabel = "↵"
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density
    private val rowHeight = 54 * density
    private val padTop = 10 * density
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
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (padTop + rowHeight * 4 + padBottom).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = relayout()

    private fun relayout() {
        if (width > 0) placed = placeKeys(keyboardRows(page), width.toFloat(), padTop, rowHeight, 6 * density)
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
        val gap = 3.5f * density
        for (p in placed) {
            val down = pressed.containsValue(p)
            val lit = down || (p.key.special == Special.Shift && shift > 0) || (p.key.special == Special.Enter && !down && actionLabel != "↵")
            // Round keys: a circle for a letter, the same height stretched for a wide key.
            val h = minOf(p.rect.height(), p.rect.width()) - gap * 2
            val r = RectF(p.rect.left + gap, p.rect.centerY() - h / 2, p.rect.right - gap, p.rect.centerY() + h / 2)
            fill.color = when {
                down -> Color.WHITE
                lit -> Color.WHITE
                p.key.special == null || p.key.special == Special.Space -> 0xFF161616.toInt()
                else -> 0xFF0C0C0C.toInt()
            }
            canvas.drawRoundRect(r, h / 2, h / 2, fill)
            val label = shown(p.key)
            if (label.isEmpty()) continue
            val special = p.key.special != null
            text.typeface = if (special && label.length == 1 && !label[0].isLetterOrDigit()) Typeface.DEFAULT else outfit
            text.textSize = (if (special && label.length > 1) 14 else 21) * density
            text.color = if (down || lit) Color.BLACK else if (special) 0xFF9A9A9A.toInt() else 0xFFF4F4F4.toInt()
            canvas.drawText(label, r.centerX(), r.centerY() - (text.descent() + text.ascent()) / 2, text)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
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

/** GoStupid's own keyboard: Android shows it wherever there's something to type into. */
class GoKeyboard : InputMethodService() {
    private var view: KeyboardView? = null
    private var manualShift = false
    private var lastShiftTap = 0L

    override fun onCreateInputView(): View = KeyboardView(this, ::press).also { view = it }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val v = view ?: return
        val type = info?.inputType ?: 0
        v.page = startPage(type)
        manualShift = false
        v.actionLabel = when (enterAction(info?.imeOptions ?: 0, type)) {
            EditorInfo.IME_ACTION_SEARCH -> "⌕"
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_SEND, EditorInfo.IME_ACTION_NEXT -> "→"
            EditorInfo.IME_ACTION_DONE -> "✓"
            else -> "↵"
        }
        autoCapitalise()
        runCatching { window?.window?.navigationBarColor = Color.BLACK }
        // Ask Android not to draw its own keyboard buttons under ours. Newer versions allow this;
        // where they don't, the keys simply sit above the strip.
        runCatching { window?.window?.insetsController?.hide(android.view.WindowInsets.Type.captionBar()) }
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        autoCapitalise()
    }

    /** A capital at the start of a sentence, when the field asks for it and shift isn't held by hand. */
    private fun autoCapitalise() {
        val v = view ?: return
        if (v.shift == 2 || manualShift) return
        val info = currentInputEditorInfo ?: return
        val caps = runCatching { currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0 }.getOrDefault(0)
        v.shift = if (caps != 0) 1 else 0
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
            Special.Backspace -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            Special.Symbols -> v.page = Page.Symbols
            Special.MoreSymbols -> v.page = Page.MoreSymbols
            Special.Letters -> { v.page = Page.Letters; autoCapitalise() }
            Special.Space -> { ic.commitText(" ", 1); manualShift = false }
            Special.Enter -> {
                val info = currentInputEditorInfo
                val action = enterAction(info?.imeOptions ?: 0, info?.inputType ?: 0)
                if (action != null) ic.performEditorAction(action) else ic.commitText("\n", 1)
            }
            null -> {
                val upper = v.page == Page.Letters && v.shift > 0
                ic.commitText(if (upper) key.label.uppercase() else key.label, 1)
                if (v.shift == 1) { v.shift = 0 }
                manualShift = false
            }
        }
    }.onFailure { Log.w("GoKeyboard", "Key failed", it) }.let { }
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
