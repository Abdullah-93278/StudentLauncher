package com.studentos.launcher.tools.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** UI state + key handling, separate from the math engine. */
class CalculatorState {
    var expression by mutableStateOf("")
        private set
    var angleMode by mutableStateOf(AngleMode.DEGREES)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var ans by mutableDoubleStateOf(0.0)
    private var fresh = false // the last key was "=", so typing a digit starts over

    /** Live preview of the result while typing. */
    val preview: String
        get() = if (expression.isBlank()) "" else
            (CalculatorEngine.evaluate(expression, angleMode, ans) as? CalcResult.Success)?.text.orEmpty()

    fun input(text: String, isOperator: Boolean = false) {
        if (fresh && !isOperator) expression = ""
        fresh = false
        error = null
        expression += text
    }

    fun backspace() {
        fresh = false
        error = null
        val funcTail = Regex("[a-z]+\\($").find(expression)
        expression = if (funcTail != null) expression.dropLast(funcTail.value.length) else expression.dropLast(1)
    }

    fun clear() {
        expression = ""
        error = null
        fresh = false
    }

    fun toggleAngle() {
        angleMode = if (angleMode == AngleMode.DEGREES) AngleMode.RADIANS else AngleMode.DEGREES
    }

    fun evaluate() {
        if (expression.isBlank()) return
        when (val r = CalculatorEngine.evaluate(expression, angleMode, ans)) {
            is CalcResult.Success -> {
                ans = r.value
                expression = r.text
                fresh = true
                error = null
            }
            is CalcResult.Failure -> error = r.message
        }
    }
}

private enum class Kind { DIGIT, OPERATOR, FUNCTION, ACTION, EQUALS }
private class Key(val label: String, val kind: Kind, val onClick: (CalculatorState) -> Unit)

private fun keyRows(calc: CalculatorState): List<List<Key>> {
    fun txt(label: String, insert: String = label, kind: Kind = Kind.DIGIT) = Key(label, kind) { it.input(insert) }
    fun op(label: String, insert: String = label) = Key(label, Kind.OPERATOR) { it.input(insert, isOperator = true) }
    fun fn(label: String, insert: String = label) = Key(label, Kind.FUNCTION) { it.input(insert) }
    return listOf(
        listOf(
            Key(if (calc.angleMode == AngleMode.DEGREES) "DEG" else "RAD", Kind.ACTION) { it.toggleAngle() },
            fn("(", "("), fn(")", ")"),
            Key("⌫", Kind.ACTION) { it.backspace() },
            Key("AC", Kind.ACTION) { it.clear() },
        ),
        listOf(fn("sin", "sin("), fn("cos", "cos("), fn("tan", "tan("), fn("ln", "ln("), fn("log", "log(")),
        listOf(fn("√", "√("), op("x²", "^2"), op("xʸ", "^"), fn("π"), fn("e")),
        listOf(txt("7"), txt("8"), txt("9"), op("÷"), op("n!", "!")),
        listOf(txt("4"), txt("5"), txt("6"), op("×"), op("%")),
        listOf(txt("1"), txt("2"), txt("3"), op("−"), fn("10ˣ", "10^")),
        listOf(txt("0"), txt("."), fn("Ans"), op("+"), Key("=", Kind.EQUALS) { it.evaluate() }),
    )
}

@Composable
fun CalculatorWindow() {
    val calc = remember { CalculatorState() }
    // Math is always written left-to-right, even in an RTL (Arabic) UI.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().background(Color(0xFF181A24)).padding(8.dp)) {
            Display(calc, Modifier.fillMaxWidth().height(104.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                keyRows(calc).forEach { row ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { key -> KeyButton(key, calc, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Display(calc: CalculatorState, modifier: Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Bottom) {
        Text(
            calc.expression.ifEmpty { "0" },
            color = Color(0xFFB0B4C8), fontSize = 22.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = calc.error ?: calc.preview,
            color = if (calc.error != null) Color(0xFFFF7B72) else Color.White,
            fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KeyButton(key: Key, calc: CalculatorState, modifier: Modifier) {
    val bg = when (key.kind) {
        Kind.DIGIT -> Color(0xFF2A2D42)
        Kind.OPERATOR -> Color(0xFF3B4268)
        Kind.FUNCTION -> Color(0xFF23263A)
        Kind.ACTION -> Color(0xFF4A2F3A)
        Kind.EQUALS -> Color(0xFF3B5BDB)
    }
    Box(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(bg).clickable { key.onClick(calc) },
        contentAlignment = Alignment.Center,
    ) {
        Text(key.label, color = Color.White, fontSize = if (key.kind == Kind.FUNCTION) 15.sp else 18.sp)
    }
}
