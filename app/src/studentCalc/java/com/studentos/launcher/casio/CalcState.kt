package com.studentos.launcher.casio

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

class KeyStyle(val colors: List<Color>, val text: Color, val size: Float, val outline: Color? = null)

class Key(
    val label: String,
    val style: KeyStyle,
    val shiftLabel: String? = null,
    /** Variable letter this key selects after ALPHA / STO / RCL. */
    val letter: String? = null,
    val id: String = "",
    val isClear: Boolean = false,
    val onShift: ((CalcState) -> Unit)? = null,
    val onPress: (CalcState) -> Unit,
)

private class HistEntry(val tokens: List<String>, val value: Double, val hadDecimal: Boolean)

@Stable
class CalcState {
    val tokens = mutableStateListOf<String>()
    var cursor by mutableStateOf(0)
    var shift by mutableStateOf(false)
    var alpha by mutableStateOf(false)
    var pending by mutableStateOf<String?>(null)
    var angle by mutableStateOf(Angle.DEG)
    var resDec by mutableStateOf<String?>(null)
    var resExact by mutableStateOf<String?>(null)
    var showExact by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var fresh by mutableStateOf(false)

    /** `Ans` and the memory letters (A-F, M, X, Y). */
    val vars = mutableStateMapOf<String, Double>()

    private val hist = ArrayList<HistEntry>()
    private var hi = -1
    private var draft: List<String>? = null

    // ---- editing ----
    private fun clearResult() {
        resDec = null; resExact = null; error = null; showExact = false
    }

    private fun prep(op: Boolean) {
        if (fresh) {
            tokens.clear()
            if (op) tokens.add("Ans")
            cursor = tokens.size
            fresh = false
        }
        clearResult()
        hi = -1; draft = null
    }

    fun insert(t: String, op: Boolean = false) {
        prep(op)
        tokens.add(cursor, t)
        cursor++
    }

    fun del() {
        if (fresh) { fresh = false; cursor = tokens.size }
        clearResult(); hi = -1; draft = null
        if (cursor > 0) { tokens.removeAt(cursor - 1); cursor-- }
    }

    fun ac() {
        tokens.clear(); cursor = 0; clearResult()
        fresh = false; hi = -1; draft = null; pending = null
    }

    fun moveCursor(d: Int) {
        if (fresh || error != null) {
            val wasFresh = fresh
            fresh = false; clearResult()
            if (wasFresh) { cursor = if (d < 0) tokens.size else 0; return }
        }
        cursor = (cursor + d).coerceIn(0, tokens.size)
    }

    // ---- evaluation ----
    private fun show(v: Double, hadDecimal: Boolean) {
        resDec = CalcMath.format(v)
        resExact = CalcMath.exact(v)
        showExact = resExact != null && !hadDecimal
        error = null
    }

    fun equals(): Double? {
        if (tokens.isEmpty()) return null
        val expr = tokens.joinToString("")
        return try {
            val v = ExprParser(expr, angle, vars).parse()
            vars["Ans"] = v
            show(v, expr.contains('.'))
            fresh = true
            hist.add(HistEntry(tokens.toList(), v, expr.contains('.')))
            if (hist.size > 40) hist.removeAt(0)
            hi = 0; draft = null
            v
        } catch (e: CalcError) {
            error = e.message; resDec = null; resExact = null; fresh = false
            null
        }
    }

    fun toggleExact() {
        if (resExact != null) showExact = !showExact
    }

    private fun memAdd(sign: Double) {
        val v = if (fresh) vars["Ans"] else equals()
        if (v != null) vars["M"] = (vars["M"] ?: 0.0) + sign * v
    }

    fun mPlus() = memAdd(1.0)
    fun mMinus() = memAdd(-1.0)

    // ---- history ----
    private fun loadHist() {
        val h = hist[hist.size - 1 - hi]
        tokens.clear(); tokens.addAll(h.tokens); cursor = tokens.size
        show(h.value, h.hadDecimal)
        fresh = false
    }

    fun histUp() {
        if (hist.isEmpty()) return
        if (hi == -1) { draft = tokens.toList(); hi = 0 } else if (hi < hist.size - 1) hi++ else return
        loadHist()
    }

    fun histDown() {
        val d = draft
        if (hi > 0) hi--
        else if (hi == 0 && d != null) {
            tokens.clear(); tokens.addAll(d); cursor = tokens.size
            hi = -1; draft = null; clearResult(); fresh = false
            return
        } else return
        loadHist()
    }

    fun cycleAngle() {
        angle = when (angle) { Angle.DEG -> Angle.RAD; Angle.RAD -> Angle.GRAD; Angle.GRAD -> Angle.DEG }
    }

    // ---- key dispatch ----
    fun press(k: Key) {
        when (k.id) {
            "shift" -> { shift = !shift; alpha = false; return }
            "alpha" -> { alpha = !alpha; shift = false; return }
        }
        val s = shift
        val a = alpha
        shift = false; alpha = false
        val pend = pending
        if (pend != null) {
            pending = null
            val letter = k.letter
            if (letter != null) {
                if (pend == "STO") {
                    val v = if (fresh) vars["Ans"] else equals()
                    if (v != null) vars[letter] = v
                } else insert(letter)
                return
            }
            if (k.isClear) return
        }
        val sh = k.onShift
        when {
            s && sh != null -> sh(this)
            a && k.letter != null -> insert(k.letter)
            else -> k.onPress(this)
        }
    }
}

private val NUM = KeyStyle(listOf(Color(0xFFF0F0F2), Color(0xFFC3C5CA)), Color(0xFF111111), 20f)
private val FUNC = KeyStyle(listOf(Color(0xFF565A61), Color(0xFF383B40)), Color.White, 12.5f)
private val OPER = KeyStyle(listOf(Color(0xFF6D7178), Color(0xFF4A4D53)), Color.White, 20f)
private val EDIT = KeyStyle(listOf(Color(0xFF4C79B3), Color(0xFF2F5688)), Color.White, 14f)
private val EQUAL = KeyStyle(listOf(Color(0xFF2D3036), Color(0xFF16171A)), Color.White, 22f, outline = Color(0xFF8C9097))
private val SHIFT_STYLE = KeyStyle(listOf(Color(0xFFF3C24B), Color(0xFFCF9A14)), Color(0xFF352300), 12.5f)
private val ALPHA_STYLE = KeyStyle(listOf(Color(0xFFE7647A), Color(0xFFB8304A)), Color.White, 12.5f)

private fun digit(d: String) = Key(d, NUM) { it.insert(d) }
private fun op(sym: String) = Key(sym, OPER) { it.insert(sym, op = true) }

val SHIFT_KEY = Key("SHIFT", SHIFT_STYLE, id = "shift") {}
val ALPHA_KEY = Key("ALPHA", ALPHA_STYLE, id = "alpha") {}
val DRG_KEY = Key("DRG", FUNC, shiftLabel = null) { it.cycleAngle() }
val ON_KEY = Key("ON", FUNC, isClear = true) { it.ac() }

val FN_ROWS: List<List<Key>> = listOf(
    listOf(
        Key("√", FUNC) { it.insert("√(") },
        Key("x²", FUNC, shiftLabel = "x³", onShift = { it.insert("³", op = true) }) { it.insert("²", op = true) },
        Key("xʸ", FUNC, letter = "C") { it.insert("^", op = true) },
        Key("log", FUNC, shiftLabel = "10ˣ", onShift = { it.insert("10^(") }) { it.insert("log(") },
        Key("ln", FUNC, shiftLabel = "eˣ", onShift = { it.insert("e^(") }) { it.insert("ln(") },
        Key("(−)", FUNC, letter = "A") { it.insert("−") },
    ),
    listOf(
        Key("x⁻¹", FUNC, shiftLabel = "x!", letter = "B", onShift = { it.insert("!", op = true) }) { it.insert("⁻¹", op = true) },
        Key("(", FUNC, letter = "X") { it.insert("(") },
        Key(")", FUNC, letter = "Y") { it.insert(")") },
        Key("sin", FUNC, shiftLabel = "sin⁻¹", letter = "D", onShift = { it.insert("sin⁻¹(") }) { it.insert("sin(") },
        Key("cos", FUNC, shiftLabel = "cos⁻¹", letter = "E", onShift = { it.insert("cos⁻¹(") }) { it.insert("cos(") },
        Key("tan", FUNC, shiftLabel = "tan⁻¹", letter = "F", onShift = { it.insert("tan⁻¹(") }) { it.insert("tan(") },
    ),
    listOf(
        Key("STO", FUNC, isClear = false) { it.pending = "STO" },
        Key("RCL", FUNC) { it.pending = "RCL" },
        Key("S⇔D", FUNC) { it.toggleExact() },
        Key("π", FUNC) { it.insert("π") },
        Key("e", FUNC) { it.insert("e") },
        Key("M+", FUNC, shiftLabel = "M−", letter = "M", onShift = { it.mMinus() }) { it.mPlus() },
    ),
)

val NUM_ROWS: List<List<Key>> = listOf(
    listOf(digit("7"), digit("8"), digit("9"), Key("DEL", EDIT) { it.del() }, Key("AC", EDIT, isClear = true) { it.ac() }),
    listOf(digit("4"), digit("5"), digit("6"), op("×"), op("÷")),
    listOf(digit("1"), digit("2"), digit("3"), op("+"), op("−")),
    listOf(
        digit("0"), digit("."),
        Key("×10ˣ", FUNC.let { KeyStyle(it.colors, it.text, 15f) }) { it.insert("×10^(", op = true) },
        Key("Ans", FUNC.let { KeyStyle(it.colors, it.text, 15f) }) { it.insert("Ans") },
        Key("=", EQUAL) { it.equals() },
    ),
)
