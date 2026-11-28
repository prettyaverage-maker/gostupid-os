package com.gostupid.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.MathContext

private val keys = listOf(
    listOf("C", "±", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ".", "⌫", "="),
)
private val operators = setOf("÷", "×", "−", "+")
private const val ERROR = "Error"

@Composable
fun CalculatorScreen() {
    var display by rememberSaveable { mutableStateOf("0") }
    var stored by rememberSaveable { mutableStateOf<String?>(null) }
    var op by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by rememberSaveable { mutableStateOf(true) }

    fun press(key: String) {
        if (display == ERROR && key != "C") {
            display = "0"; stored = null; op = null; fresh = true
        }
        when {
            key.first().isDigit() -> {
                display = if (fresh || display == "0") key else if (display.length < 12) display + key else display
                fresh = false
            }
            key == "." -> {
                display = if (fresh) "0." else if ('.' in display) display else "$display."
                fresh = false
            }
            key == "C" -> { display = "0"; stored = null; op = null; fresh = true }
            key == "±" -> display = if (display.startsWith("-")) display.drop(1) else if (display == "0") display else "-$display"
            key == "%" -> { display = format(display.toDouble() / 100); fresh = true }
            key == "⌫" -> if (!fresh) display = display.dropLast(1).takeUnless { it.isEmpty() || it == "-" } ?: "0"
            key in operators -> {
                val pending = op
                if (stored != null && pending != null && !fresh) display = compute(stored!!, display, pending)
                stored = display; op = key; fresh = true
            }
            key == "=" -> {
                val pending = op
                if (stored != null && pending != null) display = compute(stored!!, display, pending)
                stored = null; op = null; fresh = true
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.weight(1f))
        Text(
            listOfNotNull(stored, op).joinToString(" "),
            style = Type.label,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().height(20.dp),
        )
        Text(
            display,
            style = Type.big.copy(fontSize = if (display.length > 8) 40.sp else 56.sp),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        )
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    val color = when {
                        key == op -> Colors.text
                        key in operators || key == "=" -> Colors.secondary
                        key.first().isDigit() || key == "." -> Colors.text
                        else -> Colors.muted
                    }
                    Text(
                        key,
                        style = Type.big.copy(fontSize = 26.sp, color = color),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { press(key) }
                            .padding(vertical = 18.dp)
                            .wrapContentHeight(),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun compute(a: String, b: String, op: String): String {
    val x = a.toDouble()
    val y = b.toDouble()
    return format(
        when (op) {
            "÷" -> x / y
            "×" -> x * y
            "−" -> x - y
            else -> x + y
        }
    )
}

private fun format(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return ERROR
    if (value == Math.rint(value) && kotlin.math.abs(value) < 1e12) return value.toLong().toString()
    return BigDecimal(value).round(MathContext(10)).stripTrailingZeros().toPlainString()
}
