package com.studentos.launcher.tools.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

sealed interface CalcResult {
    data class Success(val value: Double, val text: String) : CalcResult
    data class Failure(val message: String) : CalcResult
}

/** Turns a number into display text. Add a FractionResultFormatter here later (e.g. 0.75 -> 3/4). */
fun interface ResultFormatter {
    fun format(value: Double): String
}

object DecimalResultFormatter : ResultFormatter {
    override fun format(value: Double): String {
        if (value == 0.0) return "0"
        val rounded = BigDecimal(value).round(MathContext(12, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val a = abs(value)
        return if (a >= 1e12 || a < 1e-6) rounded.toString().replace("E+", "E") else rounded.toPlainString()
    }
}

object CalculatorEngine {

    /** Parse only; future features (equations, symbolic work) can reuse the tree. */
    fun parse(input: String): Expr = Parser(tokenize(input)).parse()

    fun evaluate(
        input: String,
        angleMode: AngleMode = AngleMode.DEGREES,
        ans: Double = 0.0,
        formatter: ResultFormatter = DecimalResultFormatter,
    ): CalcResult = try {
        val value = eval(parse(input), angleMode, ans)
        if (value.isNaN() || value.isInfinite()) CalcResult.Failure("Math error")
        else CalcResult.Success(value, formatter.format(value))
    } catch (e: CalcException) {
        CalcResult.Failure(e.message ?: "Error")
    }

    private fun eval(e: Expr, mode: AngleMode, ans: Double): Double = when (e) {
        is Expr.Num -> e.value
        is Expr.Const -> when (e.name) { "pi" -> Math.PI; "e" -> Math.E; else -> ans }
        is Expr.Neg -> -eval(e.operand, mode, ans)
        is Expr.Percent -> eval(e.operand, mode, ans) / 100.0
        is Expr.Factorial -> factorial(eval(e.operand, mode, ans))
        is Expr.Binary -> {
            val l = eval(e.left, mode, ans)
            val r = eval(e.right, mode, ans)
            when (e.op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> l / r
                else -> l.pow(r)
            }
        }
        is Expr.Call -> call(e.function, eval(e.argument, mode, ans), mode)
    }

    private fun call(fn: String, x: Double, mode: AngleMode): Double {
        val deg = mode == AngleMode.DEGREES
        fun toRad(v: Double) = if (deg) Math.toRadians(v) else v
        fun fromRad(v: Double) = if (deg) Math.toDegrees(v) else v
        return when (fn) {
            "sin" -> clean(sin(toRad(x)))
            "cos" -> clean(cos(toRad(x)))
            "tan" -> if (deg && (x % 180.0 + 180.0) % 180.0 == 90.0) Double.NaN else clean(tan(toRad(x)))
            "asin" -> fromRad(asin(x))
            "acos" -> fromRad(acos(x))
            "atan" -> fromRad(atan(x))
            "ln" -> ln(x)
            "log" -> log10(x)
            "sqrt" -> sqrt(x)
            "abs" -> abs(x)
            else -> throw CalcException("Unknown function")
        }
    }

    /** sin(180°) must be 0, not 1.2e-16. */
    private fun clean(v: Double) = if (abs(v) < 1e-12) 0.0 else v

    private fun factorial(x: Double): Double {
        if (x < 0 || x != Math.floor(x) || x > 170) return Double.NaN
        var r = 1.0
        for (i in 2..x.toInt()) r *= i
        return r
    }
}
