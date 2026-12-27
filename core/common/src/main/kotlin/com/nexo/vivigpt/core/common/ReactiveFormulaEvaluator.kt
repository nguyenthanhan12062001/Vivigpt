package com.nexo.vivigpt.core.common

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/**
 * Pure-Kotlin sandboxed arithmetic & math expression evaluator for GenUI `reactive_calc` widgets.
 * Supports:
 * - Numeric literals (e.g. 12, 3.14, 1e-3)
 * - Named variables (e.g. loan, rate_pct, months)
 * - Operators: +, -, *, /, %, ^ (right-associative power), unary +/-, parentheses
 * - Whitelisted functions: min(a,b,...), max(a,b,...), clamp(x,lo,hi), round(x[,digits]),
 *   floor(x), ceil(x), abs(x), pow(a,b), sqrt(x), ifgt(a,b,t,f), ifeq(a,b,t,f)
 * Zero reflection, zero JS/ScriptEngine, zero Android dependencies.
 */
object ReactiveFormulaEvaluator {

    private const val MAX_EXPR_LENGTH = 512

    fun evaluate(expression: String, variables: Map<String, Double>): Double {
        val clean = expression.trim()
        if (clean.isEmpty() || clean.length > MAX_EXPR_LENGTH) return 0.0
        return runCatching {
            val parser = Parser(clean, variables)
            val result = parser.parseExpression()
            parser.skipWs()
            if (!parser.isAtEnd()) 0.0 else if (result.isFinite()) result else 0.0
        }.getOrDefault(0.0)
    }

    private class Parser(
        private val input: String,
        private val vars: Map<String, Double>,
    ) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        fun parseExpression(): Double = parseAddSub()

        private fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (true) {
                skipWs()
                if (pos >= input.length) break
                left = when (input[pos]) {
                    '+' -> { pos++; left + parseMulDiv() }
                    '-' -> { pos++; left - parseMulDiv() }
                    else -> return left
                }
            }
            return left
        }

        private fun parseMulDiv(): Double {
            var left = parseUnary()
            while (true) {
                skipWs()
                if (pos >= input.length) break
                left = when (input[pos]) {
                    '*' -> { pos++; left * parseUnary() }
                    '/' -> {
                        pos++
                        val right = parseUnary()
                        if (abs(right) < 1e-12) 0.0 else left / right
                    }
                    '%' -> {
                        pos++
                        val right = parseUnary()
                        if (abs(right) < 1e-12) 0.0 else left % right
                    }
                    else -> return left
                }
            }
            return left
        }

        private fun parseUnary(): Double {
            skipWs()
            if (pos < input.length) {
                if (input[pos] == '+') {
                    pos++
                    return parseUnary()
                }
                if (input[pos] == '-') {
                    pos++
                    return -parseUnary()
                }
            }
            return parsePower()
        }

        private fun parsePower(): Double {
            val base = parsePrimary()
            skipWs()
            if (pos < input.length && input[pos] == '^') {
                pos++
                val exp = parseUnary()
                return base.pow(exp)
            }
            return base
        }

        private fun parsePrimary(): Double {
            skipWs()
            if (pos >= input.length) error("Unexpected EOF")
            val ch = input[pos]
            if (ch == '(') {
                pos++
                val inside = parseExpression()
                skipWs()
                if (pos < input.length && input[pos] == ')') pos++
                else error("Missing ')'")
                return inside
            }
            if (ch.isDigit() || ch == '.') {
                return parseNumber()
            }
            if (ch.isLetter() || ch == '_') {
                val ident = parseIdentifier()
                skipWs()
                if (pos < input.length && input[pos] == '(') {
                    return parseFunctionCall(ident)
                }
                return vars[ident]
                    ?: vars[ident.lowercase()]
                    ?: 0.0
            }
            error("Unexpected char '$ch' at $pos")
        }

        private fun parseNumber(): Double {
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            return input.substring(start, pos).toDoubleOrNull() ?: 0.0
        }

        private fun parseIdentifier(): String {
            val start = pos
            while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '_')) pos++
            return input.substring(start, pos)
        }

        private fun parseFunctionCall(name: String): Double {
            pos++ // consume '('
            val args = mutableListOf<Double>()
            skipWs()
            if (pos < input.length && input[pos] == ')') {
                pos++
            } else {
                while (true) {
                    args += parseExpression()
                    skipWs()
                    if (pos < input.length && input[pos] == ',') {
                        pos++
                    } else if (pos < input.length && input[pos] == ')') {
                        pos++
                        break
                    } else {
                        error("Malformed function args for $name")
                    }
                }
            }
            return when (name.lowercase()) {
                "min" -> args.minOrNull() ?: 0.0
                "max" -> args.maxOrNull() ?: 0.0
                "clamp" -> {
                    val x = args.getOrElse(0) { 0.0 }
                    val lo = args.getOrElse(1) { 0.0 }
                    val hi = args.getOrElse(2) { lo }
                    x.coerceIn(minOf(lo, hi), maxOf(lo, hi))
                }
                "round" -> {
                    val x = args.getOrElse(0) { 0.0 }
                    val digits = args.getOrNull(1)?.toInt()?.coerceIn(0, 6) ?: 0
                    if (digits == 0) round(x)
                    else {
                        val factor = 10.0.pow(digits)
                        round(x * factor) / factor
                    }
                }
                "floor" -> floor(args.getOrElse(0) { 0.0 })
                "ceil" -> ceil(args.getOrElse(0) { 0.0 })
                "abs" -> abs(args.getOrElse(0) { 0.0 })
                "pow" -> args.getOrElse(0) { 0.0 }.pow(args.getOrElse(1) { 1.0 })
                "sqrt" -> {
                    val x = args.getOrElse(0) { 0.0 }
                    if (x < 0.0) 0.0 else sqrt(x)
                }
                "ifgt" -> {
                    val a = args.getOrElse(0) { 0.0 }
                    val b = args.getOrElse(1) { 0.0 }
                    if (a > b) args.getOrElse(2) { 0.0 } else args.getOrElse(3) { 0.0 }
                }
                "ifeq" -> {
                    val a = args.getOrElse(0) { 0.0 }
                    val b = args.getOrElse(1) { 0.0 }
                    if (abs(a - b) < 1e-9) args.getOrElse(2) { 0.0 } else args.getOrElse(3) { 0.0 }
                }
                else -> 0.0
            }
        }
    }
}
