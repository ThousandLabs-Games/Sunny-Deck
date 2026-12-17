package com.thousandlabs.sunnydeck.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.thousandlabs.sunnydeck.data.Prefs
import kotlin.math.abs

@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val ime: SunnyKeyboardService) : View(context) {

    private enum class Layer { LETTERS, SYMBOLS, MORE, ACCENTS }

    private sealed class Action {
        data class Text(val value: String) : Action()
        object Shift : Action()
        object Delete : Action()
        object Enter : Action()
        object Space : Action()
        data class Switch(val layer: Layer) : Action()
    }

    private class Key(val label: String, val action: Action, val weight: Float = 1f, val special: Boolean = false) {
        val rect = RectF()
    }

    private val prefs = Prefs.get(context)
    private val density = resources.displayMetrics.density
    private val stripH = 34 * density
    private val keyH = 50 * density
    private val gap = 4 * density
    private val handler = Handler(Looper.getMainLooper())

    private var theme = KeyboardThemes.byId(prefs.getString(Prefs.KB_THEME, null))
    private var layer = Layer.LETTERS
    private var shift = false
    private var capsLock = false
    private var lastShiftTap = 0L
    private var info: EditorInfo? = null
    private var rows: List<List<Key>> = emptyList()

    private val pressed = HashMap<Int, Key>()
    private var spaceDownX = -1f
    private var spaceSwiped = false
    private val themeRect = RectF()
    private val hideRect = RectF()

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    private val repeatDelete = object : Runnable {
        override fun run() {
            deleteOne()
            handler.postDelayed(this, 50)
        }
    }

    init {
        buildRows()
    }

    // ------------------------------------------------------------------ disposition

    private fun letters(s: String) = s.map { c -> Key(c.toString(), Action.Text(c.toString())) }

    private fun buildRows() {
        val sw = Key("123", Action.Switch(Layer.SYMBOLS), 1.5f, true)
        val back = Key("ABC", Action.Switch(Layer.LETTERS), 1.5f, true)
        val enter = Key("", Action.Enter, 1.5f, true)
        val del = Key("", Action.Delete, 1.5f, true)
        val shiftKey = Key("", Action.Shift, 1.5f, true)
        rows = when (layer) {
            Layer.LETTERS -> listOf(
                letters("azertyuiop"),
                letters("qsdfghjklm"),
                listOf(shiftKey) + letters("wxcvbn") + listOf(Key("'", Action.Text("'")), del),
                listOf(sw, Key("é à", Action.Switch(Layer.ACCENTS), 1.2f, true), Key(",", Action.Text(",")),
                    Key(theme.name, Action.Space, 4f), Key(".", Action.Text(".")), enter),
            )
            Layer.ACCENTS -> listOf(
                letters("éèêëàâäùûü"),
                letters("çôöîïœæÿñ") + listOf(Key("€", Action.Text("€"))),
                listOf(shiftKey) + letters("«»–…°") + listOf(Key("’", Action.Text("’")), del),
                listOf(sw, back, Key(",", Action.Text(",")), Key(theme.name, Action.Space, 4f), Key(".", Action.Text(".")), enter),
            )
            Layer.SYMBOLS -> listOf(
                letters("1234567890"),
                letters("@#€&_-()=%"),
                listOf(Key("=\\<", Action.Switch(Layer.MORE), 1.5f, true)) + letters("\"*:;!?") + listOf(Key("/", Action.Text("/")), del),
                listOf(back, Key("é à", Action.Switch(Layer.ACCENTS), 1.2f, true), Key(",", Action.Text(",")),
                    Key(theme.name, Action.Space, 4f), Key(".", Action.Text(".")), enter),
            )
            Layer.MORE -> listOf(
                letters("~`|•√π÷×¶∆"),
                letters("£$¥^°={}[]"),
                listOf(Key("?123", Action.Switch(Layer.SYMBOLS), 1.5f, true)) + letters("\\<>+©®") + listOf(Key("™", Action.Text("™")), del),
                listOf(back, Key("é à", Action.Switch(Layer.ACCENTS), 1.2f, true), Key(",", Action.Text(",")),
                    Key(theme.name, Action.Space, 4f), Key(".", Action.Text(".")), enter),
            )
        }
        layoutKeys()
        invalidate()
    }

    private fun layoutKeys() {
        val w = width.toFloat()
        if (w <= 0f) return
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            val unit = (w - gap) / total
            var x = gap / 2f
            val top = stripH + r * keyH
            row.forEach { k ->
                val kw = unit * k.weight
                k.rect.set(x + gap / 2f, top + gap / 2f, x + kw - gap / 2f, top + keyH - gap / 2f)
                x += kw
            }
        }
        themeRect.set(0f, 0f, w * 0.6f, stripH)
        hideRect.set(w - stripH * 1.6f, 0f, w, stripH)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (stripH + 4 * keyH + gap).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    // ------------------------------------------------------------------ état

    fun start(editorInfo: EditorInfo) {
        info = editorInfo
        theme = KeyboardThemes.byId(prefs.getString(Prefs.KB_THEME, null))
        capsLock = false
        val cls = editorInfo.inputType and InputType.TYPE_MASK_CLASS
        layer = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME) {
            Layer.SYMBOLS
        } else {
            Layer.LETTERS
        }
        buildRows()
        updateAutoShift()
    }

    fun updateAutoShift() {
        if (capsLock) return
        val ei = info ?: return
        val ic = ime.currentInputConnection ?: return
        val auto = ei.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            ic.getCursorCapsMode(ei.inputType) != 0
        if (auto != shift) {
            shift = auto
            invalidate()
        }
    }

    // ------------------------------------------------------------------ dessin

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.background)
        // Bandeau : nom du thème et bouton pour masquer le clavier.
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.textSize = 13 * density
        textPaint.color = theme.accent
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("SUNNY DECK  ·  ${theme.name.uppercase()}", 12 * density, stripH / 2f + 5 * density, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        iconPaint.color = theme.accent
        val cx = hideRect.centerX()
        val cy = hideRect.centerY()
        val s = 6 * density
        path.reset()
        path.moveTo(cx - s, cy - s / 2)
        path.lineTo(cx, cy + s / 2)
        path.lineTo(cx + s, cy - s / 2)
        canvas.drawPath(path, iconPaint)

        val radius = 8 * density
        rows.forEach { row ->
            row.forEach { k ->
                val isPressed = pressed.containsValue(k)
                keyPaint.color = when {
                    isPressed -> theme.pressed
                    k.action is Action.Enter -> theme.accent
                    k.special -> theme.special
                    else -> theme.key
                }
                canvas.drawRoundRect(k.rect, radius, radius, keyPaint)
                drawKeyContent(canvas, k)
            }
        }
    }

    private fun drawKeyContent(canvas: Canvas, k: Key) {
        val r = k.rect
        val cx = r.centerX()
        val cy = r.centerY()
        val s = 7 * density
        when (k.action) {
            is Action.Shift -> {
                iconPaint.color = if (shift || capsLock) theme.accent else theme.text
                path.reset()
                path.moveTo(cx, cy - s)
                path.lineTo(cx + s, cy)
                path.lineTo(cx + s / 2, cy)
                path.lineTo(cx + s / 2, cy + s)
                path.lineTo(cx - s / 2, cy + s)
                path.lineTo(cx - s / 2, cy)
                path.lineTo(cx - s, cy)
                path.close()
                canvas.drawPath(path, iconPaint)
                if (capsLock) canvas.drawLine(cx - s / 2, cy + s + 4 * density, cx + s / 2, cy + s + 4 * density, iconPaint)
            }
            is Action.Delete -> {
                iconPaint.color = theme.text
                path.reset()
                path.moveTo(cx - s * 1.4f, cy)
                path.lineTo(cx - s / 2, cy - s)
                path.lineTo(cx + s * 1.3f, cy - s)
                path.lineTo(cx + s * 1.3f, cy + s)
                path.lineTo(cx - s / 2, cy + s)
                path.close()
                canvas.drawPath(path, iconPaint)
                canvas.drawLine(cx - s * 0.1f, cy - s / 2, cx + s * 0.8f, cy + s / 2, iconPaint)
                canvas.drawLine(cx + s * 0.8f, cy - s / 2, cx - s * 0.1f, cy + s / 2, iconPaint)
            }
            is Action.Enter -> {
                textPaint.color = theme.background
                textPaint.typeface = Typeface.DEFAULT_BOLD
                textPaint.textSize = 14 * density
                canvas.drawText(enterLabel(), cx, cy + 5 * density, textPaint)
            }
            is Action.Space -> {
                textPaint.color = theme.accent
                textPaint.typeface = Typeface.DEFAULT_BOLD
                textPaint.textSize = 13 * density
                canvas.drawText(theme.name, cx, cy + 5 * density, textPaint)
            }
            else -> {
                val upper = (shift || capsLock) && k.action is Action.Text
                val label = if (upper) k.label.uppercase() else k.label
                textPaint.color = theme.text
                textPaint.typeface = if (k.special) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                textPaint.textSize = (if (k.special) 14 else 21) * density
                canvas.drawText(label, cx, cy + textPaint.textSize / 3f, textPaint)
            }
        }
    }

    private fun enterLabel(): String {
        val ei = info ?: return "Entrée"
        if (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return "Entrée"
        return when (ei.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "Aller"
            EditorInfo.IME_ACTION_SEARCH -> "Chercher"
            EditorInfo.IME_ACTION_SEND -> "Envoyer"
            EditorInfo.IME_ACTION_NEXT -> "Suivant"
            EditorInfo.IME_ACTION_DONE -> "OK"
            else -> "Entrée"
        }
    }

    // ------------------------------------------------------------------ toucher

    private fun keyAt(x: Float, y: Float): Key? {
        rows.forEach { row -> row.forEach { k -> if (y >= k.rect.top - gap && y <= k.rect.bottom + gap && x >= k.rect.left - gap / 2 && x <= k.rect.right + gap / 2) return k } }
        return null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val idx = e.actionIndex
        val id = e.getPointerId(idx)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = e.getX(idx)
                val y = e.getY(idx)
                if (y < stripH) {
                    if (hideRect.contains(x, y)) ime.requestHideSelf(0)
                    else if (themeRect.contains(x, y)) changeTheme()
                    return true
                }
                // Une nouvelle touche valide la précédente (frappe rapide).
                pressed.keys.toList().forEach { other -> if (other != id) release(other) }
                val k = keyAt(x, y) ?: return true
                pressed[id] = k
                feedback()
                when (k.action) {
                    is Action.Delete -> {
                        deleteOne()
                        handler.postDelayed(repeatDelete, 400)
                    }
                    is Action.Space -> {
                        spaceDownX = x
                        spaceSwiped = false
                    }
                    else -> {}
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val k = pressed[e.getPointerId(0)]
                if (k?.action is Action.Space && spaceDownX >= 0 && !spaceSwiped) {
                    if (abs(e.getX(0) - spaceDownX) > 90 * density) {
                        spaceSwiped = true
                        changeTheme()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> release(id)
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(repeatDelete)
                pressed.clear()
                invalidate()
            }
        }
        return true
    }

    private fun release(pointerId: Int) {
        val k = pressed.remove(pointerId) ?: return
        handler.removeCallbacks(repeatDelete)
        when (val a = k.action) {
            is Action.Text -> {
                commit(if (shift || capsLock) a.value.uppercase() else a.value)
                if (shift && !capsLock) shift = false
                if (a.value == "'" || a.value == "’") updateAutoShift()
            }
            is Action.Space -> if (!spaceSwiped) commit(" ")
            is Action.Enter -> enter()
            is Action.Shift -> toggleShift()
            is Action.Switch -> {
                layer = a.layer
                buildRows()
            }
            is Action.Delete -> {}
        }
        spaceDownX = -1f
        updateAutoShift()
        invalidate()
    }

    private fun toggleShift() {
        val now = System.currentTimeMillis()
        when {
            capsLock -> {
                capsLock = false
                shift = false
            }
            shift && now - lastShiftTap < 400 -> capsLock = true
            else -> shift = !shift
        }
        lastShiftTap = now
    }

    private fun commit(text: String) {
        ime.currentInputConnection?.commitText(text, 1)
    }

    private fun deleteOne() {
        val ic = ime.currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val before = ic.getTextBeforeCursor(2, 0)
            val n = if (before != null && before.length == 2 && Character.isSurrogatePair(before[0], before[1])) 2 else 1
            ic.deleteSurroundingText(n, 0)
        }
    }

    private fun enter() {
        val ic = ime.currentInputConnection ?: return
        val ei = info
        val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun changeTheme() {
        theme = KeyboardThemes.next(theme.id)
        prefs.edit().putString(Prefs.KB_THEME, theme.id).apply()
        buildRows()
    }

    private fun feedback() {
        if (prefs.getBoolean(Prefs.KB_VIBRATE, true)) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}
