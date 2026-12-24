package id.ransapos.pos

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.text.NumberFormat
import java.util.Locale

object PosUiKit {
    // Artisanal Roast POS Palette (Stitch Design System)
    const val COLOR_BG_DARK = 0xFF0B2A3C.toInt()
    const val COLOR_BG_DARK_CARD = 0xFF123A52.toInt()
    const val COLOR_SURFACE = 0xFFF9FAFB.toInt()
    const val COLOR_BG_LIGHT = 0xFFEEF2F5.toInt()
    const val COLOR_BG_MUTED = 0xFFE2E8EE.toInt()
    const val COLOR_BORDER = 0xFFCBD5DE.toInt()
    const val COLOR_PRIMARY_RED = 0xFFB91C1C.toInt()
    const val COLOR_BRAND = 0xFF005C8F.toInt()
    const val COLOR_BRAND_SOFT = 0xFFD6EAF5.toInt()
    const val COLOR_GOLD = 0xFFFFC93C.toInt()
    const val COLOR_GOLD_LIGHT = 0xFFF4F8FB.toInt()
    const val COLOR_EMERALD = 0xFF15803D.toInt()
    const val COLOR_EMERALD_SOFT = 0xFFD1FAE5.toInt()
    const val COLOR_AMBER = 0xFFD97706.toInt()
    const val COLOR_AMBER_SOFT = 0xFFFEF3C7.toInt()
    const val COLOR_RED_SOFT = 0xFFFEE2E2.toInt()
    const val COLOR_SLATE = 0xFF0B2A3C.toInt()
    const val COLOR_TEXT_DARK = 0xFF14212B.toInt()
    const val COLOR_TEXT_MUTED = 0xFF44525E.toInt()

    private val rupiahFormatter: NumberFormat by lazy {
        NumberFormat.getNumberInstance(Locale("id", "ID")).apply {
            maximumFractionDigits = 0
        }
    }

    fun formatRupiah(amount: Double): String = "Rp ${rupiahFormatter.format(kotlin.math.round(amount))}"

    /** Format raw digit string with Indonesian thousands dots (e.g. "50000" -> "50.000"). */
    fun formatThousandsDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        val trimmed = digits.trimStart('0').ifEmpty { "0" }
        val sb = StringBuilder(trimmed.length + trimmed.length / 3)
        var count = 0
        for (i in trimmed.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append('.')
            }
            sb.append(trimmed[i])
            count++
        }
        return sb.reverse().toString()
    }

    fun parseMaskedAmount(text: String): Double {
        return text.filter { it.isDigit() }.toDoubleOrNull() ?: 0.0
    }

    fun appendPosDigits(current: String, addition: String, maxDigits: Int = 12): String {
        val combined = (current + addition).filter { it.isDigit() }.take(maxDigits)
        if (combined.isEmpty()) return ""
        return combined.trimStart('0').ifEmpty { "0" }
    }

    fun attachRupiahMask(editText: EditText) {
        editText.keyListener = DigitsKeyListener.getInstance("0123456789.")
        val initialFormatted = formatThousandsDigits(editText.text?.toString().orEmpty())
        editText.setText(initialFormatted)
        editText.setSelection(initialFormatted.length)

        editText.addTextChangedListener(object : TextWatcher {
            private var editing = false
            private var digitsBeforeCursor = 0

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (editing || s == null) return
                val cursor = editText.selectionStart.coerceIn(0, s.length)
                digitsBeforeCursor = s.subSequence(0, cursor).count { it.isDigit() }
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (editing || s == null) return
                val cursor = editText.selectionStart.coerceIn(0, s.length)
                digitsBeforeCursor = s.subSequence(0, cursor).count { it.isDigit() }
            }

            override fun afterTextChanged(s: Editable?) {
                if (editing || s == null) return
                editing = true
                val formatted = formatThousandsDigits(s.toString())
                if (s.toString() != formatted) {
                    s.replace(0, s.length, formatted)
                }
                var targetPos = 0
                var seen = 0
                while (targetPos < formatted.length && seen < digitsBeforeCursor) {
                    if (formatted[targetPos].isDigit()) seen++
                    targetPos++
                }
                editText.setSelection(targetPos.coerceIn(0, formatted.length))
                editing = false
            }
        })
    }

    fun formatQty(qty: Double): String {
        val rounded = kotlin.math.round(qty)
        return if (kotlin.math.abs(qty - rounded) < 0.001) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", qty).trimEnd('0').trimEnd('.')
        }
    }

    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun roundedDrawable(
        fillColor: Int,
        radiusDp: Int,
        context: Context,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 1
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (strokeColor != null) {
                setStroke(dp(context, strokeWidthDp), strokeColor)
            }
        }
    }

    fun card(
        context: Context,
        bgColor: Int = COLOR_SURFACE,
        strokeColor: Int? = COLOR_BORDER,
        radiusDp: Int = 12,
        paddingDp: Int = 14
    ): LinearLayout {
        val p = dp(context, paddingDp)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedDrawable(bgColor, radiusDp, context, strokeColor)
            setPadding(p, p, p, p)
        }
    }

    fun primaryButton(
        context: Context,
        label: String,
        bgColor: Int = COLOR_BRAND,
        textColor: Int = 0xFFFFFFFF.toInt(),
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textColor)
            background = roundedDrawable(bgColor, 10, context)
            setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
            minHeight = dp(context, 46)
            minimumHeight = dp(context, 46)
            setOnClickListener { onClick() }
        }
    }

    fun outlineButton(
        context: Context,
        label: String,
        strokeColor: Int = COLOR_BORDER,
        textColor: Int = COLOR_TEXT_DARK,
        bgColor: Int = COLOR_SURFACE,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textColor)
            background = roundedDrawable(bgColor, 10, context, strokeColor)
            setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8))
            minHeight = dp(context, 42)
            minimumHeight = dp(context, 42)
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { onClick() }
        }
    }

    fun pillButton(
        context: Context,
        label: String,
        selected: Boolean,
        selectedBg: Int = COLOR_BG_DARK,
        selectedText: Int = COLOR_GOLD_LIGHT,
        unselectedBg: Int = COLOR_SURFACE,
        unselectedText: Int = COLOR_TEXT_DARK,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (selected) selectedText else unselectedText)
            background = roundedDrawable(
                fillColor = if (selected) selectedBg else unselectedBg,
                radiusDp = 999,
                context = context,
                strokeColor = if (selected) selectedBg else COLOR_BORDER
            )
            setPadding(dp(context, 14), dp(context, 6), dp(context, 14), dp(context, 6))
            minHeight = dp(context, 38)
            minimumHeight = dp(context, 38)
            minWidth = 0
            minimumWidth = 0
            setOnClickListener { onClick() }
        }
    }

    fun badge(
        context: Context,
        label: String,
        bgColor: Int,
        textColor: Int
    ): TextView {
        return TextView(context).apply {
            text = label
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textColor)
            background = roundedDrawable(bgColor, 999, context)
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
        }
    }

    fun labeledInput(
        context: Context,
        label: String,
        hint: String = "",
        initialValue: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        darkMode: Boolean = false
    ): Pair<LinearLayout, EditText> {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val title = TextView(context).apply {
            text = label
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (darkMode) COLOR_GOLD_LIGHT else COLOR_TEXT_MUTED)
            setPadding(0, 0, 0, dp(context, 4))
        }
        val edit = EditText(context).apply {
            this.hint = hint
            setText(initialValue)
            this.inputType = inputType
            textSize = 14f
            setTextColor(if (darkMode) 0xFFFFFFFF.toInt() else COLOR_TEXT_DARK)
            setHintTextColor(if (darkMode) 0xFF9CA3AF.toInt() else 0xFF94A3B8.toInt())
            background = roundedDrawable(
                fillColor = if (darkMode) 0xFF2B1C14.toInt() else COLOR_BG_LIGHT,
                radiusDp = 10,
                context = context,
                strokeColor = if (darkMode) 0xFF4B3328.toInt() else COLOR_BORDER
            )
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
        }
        wrapper.addView(title)
        wrapper.addView(edit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return wrapper to edit
    }

    fun numericPinPad(
        context: Context,
        darkMode: Boolean = true,
        onDigit: (String) -> Unit,
        onClear: () -> Unit,
        onBackspace: () -> Unit
    ): LinearLayout {
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("Clear", "0", "\u232B")
        )
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        for (row in rows) {
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for ((idx, key) in row.withIndex()) {
                val isAction = key == "Clear" || key == "\u232B"
                val bg = when {
                    darkMode && isAction -> 0xFF2D1E17.toInt()
                    darkMode -> 0xFF3A271E.toInt()
                    isAction -> COLOR_BG_MUTED
                    else -> COLOR_SURFACE
                }
                val fg = when {
                    darkMode && isAction -> COLOR_GOLD
                    darkMode -> 0xFFFFFFFF.toInt()
                    isAction -> COLOR_PRIMARY_RED
                    else -> COLOR_TEXT_DARK
                }
                val btn = Button(context).apply {
                    text = key
                    isAllCaps = false
                    textSize = if (key == "Clear") 13f else 18f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(fg)
                    background = roundedDrawable(bg, 10, context, if (darkMode) 0xFF4E3629.toInt() else COLOR_BORDER)
                    minHeight = dp(context, 48)
                    minimumHeight = dp(context, 48)
                    setOnClickListener {
                        when (key) {
                            "Clear" -> onClear()
                            "\u232B" -> onBackspace()
                            else -> onDigit(key)
                        }
                    }
                }
                val lp = LinearLayout.LayoutParams(0, dp(context, 48), 1f).apply {
                    if (idx < 2) marginEnd = dp(context, 8)
                }
                rowLayout.addView(btn, lp)
            }
            container.addView(rowLayout, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 8)
            })
        }
        return container
    }
}
