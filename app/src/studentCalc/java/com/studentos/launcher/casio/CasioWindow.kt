package com.studentos.launcher.casio

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.min

private val LcdBg = Color(0xFFC8D2BC)
private val LcdInk = Color(0xFF111111)
private val Amber = Color(0xFFFFC233)
private val Pink = Color(0xFFFF8A9A)

/** Converts the 360x640 design grid into real dp / sp for the current window size. */
private class Scale(val u: Float, private val density: Density) {
    fun dp(v: Float): Dp = (v * u).dp
    fun sp(v: Float): TextUnit = with(density) { (v * u).dp.toSp() }
}

/** Native fx-991ES PLUS-style scientific calculator (no WebView, no assets). */
@Composable
fun CasioWindow() {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember { context.getSharedPreferences("casio_calc", 0) }
    val calc = remember { CalcState() }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound", false)) }
    val feedback: () -> Unit = {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (sound) view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
    }
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF1F2228))) {
        val sc = Scale(min(maxWidth.value / 360f, maxHeight.value / 640f).coerceAtLeast(0.3f), density)
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(sc.dp(22f)))
                .background(Brush.linearGradient(listOf(Color(0xFF3B3E44), Color(0xFF2A2C30), Color(0xFF222427))))
                .padding(start = sc.dp(14f), end = sc.dp(14f), top = sc.dp(10f), bottom = sc.dp(8f)),
            verticalArrangement = Arrangement.spacedBy(sc.dp(8f)),
        ) {
            Header(sc, sound) {
                sound = !sound
                prefs.edit().putBoolean("sound", sound).apply()
                feedback()
            }
            Box(Modifier.weight(150f).fillMaxWidth()) { Lcd(calc, sc) }
            Row(
                Modifier.weight(76f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(sc.dp(7f)),
                verticalAlignment = Alignment.Bottom,
            ) {
                KeyCell(SHIFT_KEY, sc, calc, feedback, Modifier.weight(1f).fillMaxHeight(), true)
                KeyCell(ALPHA_KEY, sc, calc, feedback, Modifier.weight(1f).fillMaxHeight(), true)
                Box(Modifier.weight(2f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    DPad(calc, sc, feedback)
                }
                KeyCell(DRG_KEY, sc, calc, feedback, Modifier.weight(1f).fillMaxHeight(), true)
                KeyCell(ON_KEY, sc, calc, feedback, Modifier.weight(1f).fillMaxHeight(), true)
            }
            Column(Modifier.weight(135f).fillMaxWidth()) {
                for (row in FN_ROWS) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sc.dp(7f))) {
                        for (k in row) KeyCell(k, sc, calc, feedback, Modifier.weight(1f).fillMaxHeight(), true)
                    }
                }
            }
            Column(Modifier.weight(203f).fillMaxWidth()) {
                for (row in NUM_ROWS) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(sc.dp(8f))) {
                        for (k in row) KeyCell(k, sc, calc, feedback, Modifier.weight(1f).fillMaxHeight(), false)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Header(sc: Scale, sound: Boolean, onToggleSound: () -> Unit) {
    Row(
        Modifier.weight(26f).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            androidx.compose.material3.Text("SCIENTIFIC CALCULATOR", color = Color(0xFFD7D9DD), fontSize = sc.sp(9f), maxLines = 1)
            androidx.compose.material3.Text(
                "fx-991ES PLUS style", color = Color(0xFFF1F2F4), fontSize = sc.sp(13f),
                fontWeight = FontWeight.Bold, maxLines = 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(sc.dp(8f))) {
            Box(
                Modifier
                    .size(sc.dp(26f), sc.dp(22f))
                    .clip(RoundedCornerShape(sc.dp(6f)))
                    .background(Brush.verticalGradient(listOf(Color(0xFF55595F), Color(0xFF3A3D42))))
                    .pointerInput(Unit) { detectTapGestures(onPress = { onToggleSound() }) },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    "♪", color = if (sound) Color(0xFFFFD166) else Color(0xFF8A9098), fontSize = sc.sp(13f),
                )
            }
            Box(
                Modifier
                    .size(sc.dp(92f), sc.dp(22f))
                    .clip(RoundedCornerShape(sc.dp(4f)))
                    .background(Brush.verticalGradient(listOf(Color(0xFF4A3A35), Color(0xFF2B1F1D)))),
            )
        }
    }
}

@Composable
private fun Lcd(calc: CalcState, sc: Scale) {
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(sc.dp(12f)))
            .background(Brush.linearGradient(listOf(Color(0xFFF2F3F5), Color(0xFF9EA2A9), Color(0xFFE4E6EA), Color(0xFF8D9198))))
            .padding(sc.dp(7f)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(sc.dp(6f)))
                .background(LcdBg)
                .padding(horizontal = sc.dp(8f), vertical = sc.dp(4f)),
        ) {
            // status line
            Row(Modifier.fillMaxWidth().height(sc.dp(14f)), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(sc.dp(5f))) {
                    Indicator("S", calc.shift, sc)
                    Indicator("A", calc.alpha, sc)
                    Indicator("M", (calc.vars["M"] ?: 0.0) != 0.0, sc)
                    Indicator("STO", calc.pending == "STO", sc)
                    Indicator("RCL", calc.pending == "RCL", sc)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(sc.dp(5f))) {
                    for (a in Angle.entries) Indicator(a.tag, calc.angle == a, sc)
                }
            }
            // expression line (scrolls horizontally)
            val scroll = rememberScrollState()
            val text = buildAnnotatedString {
                for ((idx, t) in calc.tokens.withIndex()) {
                    if (idx == calc.cursor && !calc.fresh && calc.error == null) caret()
                    append(t)
                }
                if (calc.cursor >= calc.tokens.size && !calc.fresh && calc.error == null) caret()
            }
            LaunchedEffect(calc.tokens.size, calc.cursor) {
                if (calc.cursor >= calc.tokens.size) scroll.scrollTo(scroll.maxValue)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                androidx.compose.material3.Text(
                    text, color = LcdInk, fontSize = sc.sp(20f), fontFamily = FontFamily.Monospace,
                    maxLines = 1, softWrap = false, modifier = Modifier.horizontalScroll(scroll),
                )
            }
            // result line
            val shown = calc.error ?: if (calc.showExact) calc.resExact else calc.resDec
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                androidx.compose.material3.Text(
                    shown ?: "", color = LcdInk, fontSize = sc.sp(if (calc.error != null) 20f else 27f),
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, textAlign = TextAlign.End,
                )
            }
        }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.caret() {
    withStyle(SpanStyle(color = LcdInk, fontWeight = FontWeight.Light)) { append("│") }
}

@Composable
private fun Indicator(label: String, on: Boolean, sc: Scale) {
    androidx.compose.material3.Text(
        label, color = LcdInk.copy(alpha = if (on) 0.95f else 0.14f), fontSize = sc.sp(9f),
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}

@Composable
private fun DPad(calc: CalcState, sc: Scale, feedback: () -> Unit) {
    Box(
        Modifier
            .size(sc.dp(78f), sc.dp(70f))
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFF4F5F7), Color(0xFF8A8E95), Color(0xFFD8DADF)))),
    ) {
        Box(Modifier.align(Alignment.Center).size(sc.dp(30f)).clip(CircleShape).background(Color(0xFF2C2E32)))
        @Composable
        fun arrow(glyph: String, align: Alignment, action: () -> Unit) {
            var pressed by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .align(align)
                    .size(sc.dp(30f), sc.dp(24f))
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            pressed = true; feedback(); action(); tryAwaitRelease(); pressed = false
                        })
                    },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    glyph, color = if (pressed) Color(0xFFC1272D) else Color(0xFF2B2D31), fontSize = sc.sp(12f),
                )
            }
        }
        arrow("▲", Alignment.TopCenter) { calc.histUp() }
        arrow("▼", Alignment.BottomCenter) { calc.histDown() }
        arrow("◀", Alignment.CenterStart) { calc.moveCursor(-1) }
        arrow("▶", Alignment.CenterEnd) { calc.moveCursor(1) }
    }
}

@Composable
private fun KeyCell(key: Key, sc: Scale, calc: CalcState, feedback: () -> Unit, modifier: Modifier, labels: Boolean) {
    Column(modifier) {
        if (labels) {
            Row(
                Modifier.fillMaxWidth().height(sc.dp(12f)).padding(horizontal = sc.dp(2f)),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Text(key.shiftLabel ?: "", color = Amber, fontSize = sc.sp(9.5f), fontWeight = FontWeight.Bold, maxLines = 1)
                androidx.compose.material3.Text(key.letter ?: "", color = Pink, fontSize = sc.sp(9.5f), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        KeyButton(key, sc, calc, feedback)
    }
}

@Composable
private fun ColumnScope.KeyButton(key: Key, sc: Scale, calc: CalcState, feedback: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(sc.dp(8f))
    val glow = (key.id == "shift" && calc.shift) || (key.id == "alpha" && calc.alpha)
    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(bottom = sc.dp(5f))
            .clip(shape)
            .background(Brush.verticalGradient(key.style.colors))
            .then(
                if (glow) Modifier.border(BorderStroke(sc.dp(2f), Color.White), shape)
                else if (key.style.outline != null) Modifier.border(BorderStroke(sc.dp(1f), key.style.outline), shape)
                else Modifier,
            )
            .pointerInput(key) {
                detectTapGestures(onPress = {
                    pressed = true
                    feedback()
                    calc.press(key)
                    tryAwaitRelease()
                    pressed = false
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(
            key.label, color = key.style.text, fontSize = sc.sp(key.style.size), fontWeight = FontWeight.Bold,
            maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        )
        if (pressed) Box(Modifier.fillMaxSize().background(Color(0x33000000)))
    }
}
