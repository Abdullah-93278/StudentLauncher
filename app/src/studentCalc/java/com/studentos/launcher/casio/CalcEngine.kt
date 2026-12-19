package com.studentos.launcher.casio

import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class Angle(val tag: String) { DEG("D"), RAD("R"), GRAD("G") }

class CalcError(message: String) : Exception(message)

const val MATH_ERROR = "Math ERROR"
const val SYNTAX_ERROR = "Syntax ERROR"

private val FUNCTIONS = listOf("sin⁻¹(", "cos⁻¹(", "tan⁻¹(", "sin(", "cos(", "tan(", "log(", "ln(")
private val VARIABLES = "ABCDEFMXY"

/** Recursive-descent evaluator over the typed expression text (e.g. `2×sin(30)+√(9)`). */
class ExprParser(
    private val s: String,
    private val angle: Angle,
    private val vars: Map<String, Double>,
) {
    private var i = 0

    fun parse(): Double {
        val v = expr()
        if (i < s.length) throw CalcError(SYNTAX_ERROR)
        return check(v)
    }

    private fun check(v: Double): Double {
        if (v.isNaN() || v.isInfinite()) throw CalcError(MATH_ERROR)
        return v
    }

    private fun peek(): Char? = s.getOrNull(i)

    private fun expr(): Double {
        var v = term()
        while (true) {
            when (peek()) {
                '+' -> { i++; v += term() }
                '−', '-' -> { i++; v -= term() }
                else -> return check(v)
            }
        }
    }

    private fun term(): Double {
        var v = unary()
        while (true) {
            val c = peek()
            when {
                c == '×' || c == '*' -> { i++; v *= unary() }
                c == '÷' || c == '/' -> {
                    i++
                    val d = unary()
                    if (d == 0.0) throw CalcError(MATH_ERROR)
                    v /= d
                }
                startsAtom() -> v *= power() // implicit multiplication: 2π, 3sin(30), 2(3+4)
                else -> return check(v)
            }
        }
    }

    private fun startsAtom(): Boolean {
        val c = peek() ?: return false
        if (c.isDigit() || c == '.' || c == 'π' || c == 'e' || c == '(' || c == '√') return true
        if (s.startsWith("Ans", i)) return true
        if (c in VARIABLES) return true
        return FUNCTIONS.any { s.startsWith(it, i) }
    }

    private fun unary(): Double = when (peek()) {
        '−', '-' -> { i++; -unary() }
        '+' -> { i++; unary() }
        else -> power()
    }

    private fun power(): Double {
        val base = postfix()
        if (peek() == '^') {
            i++
            return pow(base, exponent())
        }
        return base
    }

    private fun exponent(): Double = when (peek()) {
        '−', '-' -> { i++; -exponent() }
        '+' -> { i++; exponent() }
        else -> power()
    }

    private fun pow(b: Double, e: Double): Double {
        if (b == 0.0 && e <= 0.0) throw CalcError(MATH_ERROR)
        if (b < 0.0 && e != floor(e)) throw CalcError(MATH_ERROR)
        return check(snap(b.pow(e)))
    }

    private fun postfix(): Double {
        var v = atom()
        while (true) {
            when (peek()) {
                '!' -> { i++; v = factorial(v) }
                '²' -> { i++; v = check(v * v) }
                '³' -> { i++; v = check(v * v * v) }
                '⁻' -> {
                    if (s.startsWith("⁻¹", i)) {
                        i += 2
                        if (v == 0.0) throw CalcError(MATH_ERROR)
                        v = 1.0 / v
                    } else throw CalcError(SYNTAX_ERROR)
                }
                '%' -> { i++; v /= 100.0 }
                else -> return v
            }
        }
    }

    private fun factorial(v: Double): Double {
        if (v < 0.0 || v != floor(v) || v > 69.0) throw CalcError(MATH_ERROR)
        var r = 1.0
        for (k in 2..v.toInt()) r *= k
        return r
    }

    private fun closeParen() {
        if (peek() == ')') i++
    }

    private fun atom(): Double {
        val c = peek() ?: throw CalcError(SYNTAX_ERROR)
        if (c.isDigit() || c == '.') return number()
        if (c == 'π') { i++; return PI }
        if (c == 'e') { i++; return Math.E }
        if (s.startsWith("Ans", i)) { i += 3; return vars["Ans"] ?: 0.0 }
        if (c == '(') {
            i++
            val v = expr()
            closeParen()
            return v
        }
        if (c == '√') {
            i++
            val v = if (peek() == '(') { i++; expr().also { closeParen() } } else postfix()
            if (v < 0.0) throw CalcError(MATH_ERROR)
            return sqrt(v)
        }
        for (name in FUNCTIONS) {
            if (s.startsWith(name, i)) {
                i += name.length
                val v = expr()
                closeParen()
                return function(name, v)
            }
        }
        if (c in VARIABLES) { i++; return vars[c.toString()] ?: 0.0 }
        throw CalcError(SYNTAX_ERROR)
    }

    private fun number(): Double {
        val start = i
        var dots = 0
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
            if (s[i] == '.') dots++
            i++
        }
        if (dots > 1) throw CalcError(SYNTAX_ERROR)
        return s.substring(start, i).toDoubleOrNull() ?: throw CalcError(SYNTAX_ERROR)
    }

    private fun toRad(x: Double) = when (angle) {
        Angle.DEG -> x * PI / 180.0
        Angle.RAD -> x
        Angle.GRAD -> x * PI / 200.0
    }

    private fun fromRad(r: Double) = when (angle) {
        Angle.DEG -> r * 180.0 / PI
        Angle.RAD -> r
        Angle.GRAD -> r * 200.0 / PI
    }

    private fun function(name: String, x: Double): Double = check(
        when (name) {
            "sin(" -> snap(sin(toRad(x)))
            "cos(" -> snap(cos(toRad(x)))
            "tan(" -> {
                val c = snap(cos(toRad(x)))
                if (c == 0.0) throw CalcError(MATH_ERROR)
                snap(tan(toRad(x)))
            }
            "sin⁻¹(" -> { if (abs(x) > 1.0) throw CalcError(MATH_ERROR); snap(fromRad(asin(x))) }
            "cos⁻¹(" -> { if (abs(x) > 1.0) throw CalcError(MATH_ERROR); snap(fromRad(acos(x))) }
            "tan⁻¹(" -> snap(fromRad(atan(x)))
            "log(" -> { if (x <= 0.0) throw CalcError(MATH_ERROR); snap(log10(x)) }
            "ln(" -> { if (x <= 0.0) throw CalcError(MATH_ERROR); snap(ln(x)) }
            else -> throw CalcError(SYNTAX_ERROR)
        },
    )

    private fun snap(r: Double): Double {
        if (abs(r) < 1e-15) return 0.0
        if (r.isNaN() || r.isInfinite()) return r
        return BigDecimal(r).round(MathContext(13)).toDouble()
    }
}

object CalcMath {
    /** Decimal text with up to 10 significant digits (scientific for very large / small values). */
    fun format(x: Double): String {
        if (x == 0.0) return "0"
        val a = abs(x)
        val text = if (a >= 1e10 || a < 1e-2) {
            val parts = String.format(Locale.US, "%.9e", x).split('e')
            val mant = parts[0].let { if (it.contains('.')) it.trimEnd('0').trimEnd('.') else it }
            "$mant×10^${parts[1].toInt()}"
        } else {
            BigDecimal(x).round(MathContext(10)).stripTrailingZeros().toPlainString()
        }
        return text.replace('-', '−')
    }

    private fun gcd(a: Long, b: Long): Long {
        var x = abs(a)
        var y = abs(b)
        while (y != 0L) { val t = x % y; x = y; y = t }
        return x
    }

    private fun fraction(v: Double, maxDen: Long): Pair<Long, Long>? {
        var rem = v
        var n0 = 0L; var d0 = 1L; var n1 = 1L; var d1 = 0L
        for (step in 0 until 30) {
            val a = floor(rem).toLong()
            val n2 = a * n1 + n0
            val d2 = a * d1 + d0
            if (d2 > maxDen || n2 > 1_000_000_000_000L) return null
            n0 = n1; d0 = d1; n1 = n2; d1 = d2
            if (abs(v - n1.toDouble() / d1) <= 1e-12 * max(v, 1.0)) return n1 to d1
            val f = rem - a
            if (f < 1e-13) return null
            rem = 1.0 / f
        }
        return null
    }

    /** Exact form (fraction, multiple of π, or radical) when one exists and differs from an integer. */
    fun exact(x: Double): String? {
        if (x == 0.0 || x.isNaN() || x.isInfinite()) return null
        val sign = if (x < 0) "−" else ""
        val a = abs(x)
        fraction(a, 10_000)?.let { (p, q) -> return if (q == 1L) null else "$sign$p/$q" }
        fraction(a / PI, 1_000)?.let { (p, q) ->
            val top = if (p == 1L) "π" else "${p}π"
            return if (q == 1L) "$sign$top" else "$sign$top/$q"
        }
        fraction(a * a, 1_000)?.let { (p, q) ->
            // a = sqrt(p/q) = sqrt(p*q)/q
            val n = p * q
            if (n > 1_000_000L) return null
            var k = 1L
            var m = n
            var f = 2L
            while (f * f <= m) {
                while (m % (f * f) == 0L) { m /= f * f; k *= f }
                f++
            }
            if (m == 1L) return null
            val g = gcd(k, q)
            val kk = k / g
            val dd = q / g
            return sign + (if (kk > 1) "$kk" else "") + "√$m" + (if (dd > 1) "/$dd" else "")
        }
        return null
    }
}
