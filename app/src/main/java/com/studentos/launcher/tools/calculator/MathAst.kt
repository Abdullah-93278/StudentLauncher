package com.studentos.launcher.tools.calculator

/**
 * Parsed form of an expression. The engine is split into
 *   text --Lexer/Parser--> [Expr] --Evaluator--> Double --ResultFormatter--> text
 * so natural fraction display (a new ResultFormatter / exact-rational evaluator) and
 * equation solving (walk the same [Expr] tree) can be added without touching the UI.
 */
sealed interface Expr {
    data class Num(val value: Double) : Expr
    data class Const(val name: String) : Expr          // pi, e, ans
    data class Neg(val operand: Expr) : Expr
    data class Binary(val op: Char, val left: Expr, val right: Expr) : Expr  // + - * / ^
    data class Call(val function: String, val argument: Expr) : Expr
    data class Factorial(val operand: Expr) : Expr
    data class Percent(val operand: Expr) : Expr
}

class CalcException(message: String) : Exception(message)

enum class AngleMode { DEGREES, RADIANS }
