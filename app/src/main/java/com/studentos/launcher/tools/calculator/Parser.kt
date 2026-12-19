package com.studentos.launcher.tools.calculator

internal sealed interface Token {
    data class Num(val value: Double) : Token
    data class Name(val name: String) : Token
    data class Op(val ch: Char) : Token
}

internal val FUNCTIONS = setOf("sin", "cos", "tan", "asin", "acos", "atan", "ln", "log", "sqrt", "abs")
internal val CONSTANTS = setOf("pi", "e", "ans")

internal fun tokenize(src: String): List<Token> {
    val out = mutableListOf<Token>()
    var i = 0
    while (i < src.length) {
        val c = src[i]
        when {
            c.isWhitespace() -> i++
            c == 'π' -> { out += Token.Name("pi"); i++ }
            c == '√' -> { out += Token.Name("sqrt"); i++ }
            c.isDigit() || c == '.' -> {
                val start = i
                while (i < src.length && (src[i].isDigit() || src[i] == '.')) i++
                // Scientific notation as produced by the result formatter: 1.5E12, 2E-7
                if (i < src.length && src[i] == 'E') {
                    var j = i + 1
                    if (j < src.length && (src[j] == '+' || src[j] == '-')) j++
                    if (j < src.length && src[j].isDigit()) {
                        while (j < src.length && src[j].isDigit()) j++
                        i = j
                    }
                }
                val value = src.substring(start, i).toDoubleOrNull() ?: throw CalcException("Bad number")
                out += Token.Num(value)
            }
            c.isLetter() -> {
                val start = i
                while (i < src.length && src[i].isLetter() && src[i] != 'π' && src[i] != '√') i++
                out += Token.Name(src.substring(start, i).lowercase())
            }
            else -> {
                val op = when (c) { '×' -> '*'; '÷' -> '/'; '−', '–' -> '-'; else -> c }
                if (op !in "+-*/^()!%") throw CalcException("Unexpected '$c'")
                out += Token.Op(op); i++
            }
        }
    }
    return out
}

/**
 * Grammar (lowest to highest precedence):
 *   expr    := term (('+' | '-') term)*
 *   term    := unary (('*' | '/') unary | <implicit multiplication> unary)*
 *   unary   := ('-' | '+') unary | power
 *   power   := postfix ('^' unary)?            (right-associative; -2^2 = -4)
 *   postfix := primary ('!' | '%')*
 *   primary := number | constant | function '(' expr ')' | '(' expr ')'
 * Missing closing parentheses at the end of input are auto-closed (nice for live typing).
 */
internal class Parser(private val tokens: List<Token>) {
    private var pos = 0

    fun parse(): Expr {
        if (tokens.isEmpty()) throw CalcException("Empty")
        val e = expr()
        if (pos < tokens.size) throw CalcException("Unexpected token")
        return e
    }

    private fun peek(): Token? = tokens.getOrNull(pos)
    private fun isOp(c: Char) = (peek() as? Token.Op)?.ch == c

    private fun expr(): Expr {
        var left = term()
        while (true) {
            left = when {
                isOp('+') -> { pos++; Expr.Binary('+', left, term()) }
                isOp('-') -> { pos++; Expr.Binary('-', left, term()) }
                else -> return left
            }
        }
    }

    private fun startsOperand(): Boolean {
        val t = peek()
        return t is Token.Num || t is Token.Name || (t is Token.Op && t.ch == '(')
    }

    private fun term(): Expr {
        var left = unary()
        while (true) {
            left = when {
                isOp('*') -> { pos++; Expr.Binary('*', left, unary()) }
                isOp('/') -> { pos++; Expr.Binary('/', left, unary()) }
                startsOperand() -> Expr.Binary('*', left, unary()) // 2π, 3(4+1), 2sin(30)
                else -> return left
            }
        }
    }

    private fun unary(): Expr = when {
        isOp('-') -> { pos++; Expr.Neg(unary()) }
        isOp('+') -> { pos++; unary() }
        else -> power()
    }

    private fun power(): Expr {
        val base = postfix()
        if (isOp('^')) { pos++; return Expr.Binary('^', base, unary()) }
        return base
    }

    private fun postfix(): Expr {
        var e = primary()
        while (true) {
            e = when {
                isOp('!') -> { pos++; Expr.Factorial(e) }
                isOp('%') -> { pos++; Expr.Percent(e) }
                else -> return e
            }
        }
    }

    private fun primary(): Expr {
        val tok = peek() ?: throw CalcException("Unexpected end")
        pos++
        return when (tok) {
            is Token.Num -> Expr.Num(tok.value)
            is Token.Name -> when (tok.name) {
                in FUNCTIONS -> {
                    if (!isOp('(')) throw CalcException("${tok.name} needs ( )")
                    pos++
                    val arg = expr()
                    closeParen()
                    Expr.Call(tok.name, arg)
                }
                in CONSTANTS -> Expr.Const(tok.name)
                else -> throw CalcException("Unknown '${tok.name}'")
            }
            is Token.Op -> if (tok.ch == '(') {
                val inner = expr()
                closeParen()
                inner
            } else throw CalcException("Unexpected '${tok.ch}'")
        }
    }

    private fun closeParen() {
        when {
            isOp(')') -> pos++
            pos >= tokens.size -> Unit // auto-close
            else -> throw CalcException("Expected )")
        }
    }
}
