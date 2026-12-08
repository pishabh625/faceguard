package com.faceguard

import java.math.BigDecimal
import java.math.MathContext

/** What the calculator is showing. [fresh] means [expr] is a finished result: a digit starts over, an operator continues. */
data class CalcState(val expr: String = "", val fresh: Boolean = false, val error: Boolean = false)

/**
 * Expression calculator with real precedence (2 + 3 × 4 = 14), parentheses, percent and sign change.
 * Numbers are BigDecimal, so 0.1 + 0.2 is exactly 0.3. Pure Kotlin so it is unit-tested without a phone.
 */
object Calc {
    private const val OPS = "+−×÷"
    private const val MAX_DIGITS = 15
    private val MC = MathContext(20)
    private val HUNDRED = BigDecimal(100)
    private val LIMIT = BigDecimal("1E30")

    fun press(s: CalcState, k: String): CalcState {
        val startsNew = s.fresh && (k[0].isDigit() || k == "." || k == "()")
        val e = if (startsNew) "" else s.expr
        val out = when {
            k.length == 1 && k[0].isDigit() -> digit(e, k[0])
            k == "." -> dot(e)
            k == "()" -> paren(e)
            k == "%" -> if (e.isNotEmpty() && (e.last().isDigit() || e.last() == ')' || e.last() == '%')) e + "%" else e
            k == "±" -> sign(e)
            k.length == 1 && k[0] in OPS -> op(e, k[0])
            else -> e
        }
        return CalcState(out)
    }

    fun equals(s: CalcState): CalcState {
        if (s.expr.isEmpty()) return s
        val r = evaluate(s.expr) ?: return s.copy(error = true, fresh = false)
        return CalcState(r, fresh = true)
    }

    fun backspace(s: CalcState): CalcState = CalcState(s.expr.dropLast(1))

    /** The live result under the expression; null while the expression is just a number. */
    fun preview(expr: String): String? = if (isPlain(expr)) null else evaluate(expr)

    fun isPlain(expr: String): Boolean {
        val body = expr.removePrefix("−")
        return body.all { it.isDigit() || it == '.' }
    }

    /** Evaluates what has been typed; an unfinished tail ("5 +", "(2 + 3") is tolerated. Null if it cannot be computed. */
    fun evaluate(raw: String): String? {
        var e = raw.trimEnd { it in OPS || it == '(' }
        if (e.isEmpty()) return null
        e += ")".repeat(maxOf(0, e.count { it == '(' } - e.count { it == ')' }))
        return try { fmt(Parser(e).parse()) } catch (_: Exception) { null }
    }

    /** Thousands separators for display only: 1,234,567 (or 12,34,567 with [indian]). */
    fun pretty(expr: String, indian: Boolean): String =
        Regex("([0-9]+)(\\.[0-9]*)?").replace(expr) { m -> group(m.groupValues[1], indian) + m.groupValues[2] }

    internal fun group(digits: String, indian: Boolean): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3)
        val parts = head.reversed().chunked(if (indian) 2 else 3).map { it.reversed() }.reversed()
        return parts.joinToString(",") + "," + digits.takeLast(3)
    }

    private fun digit(e: String, d: Char): String {
        if (e.isNotEmpty() && (e.last() == ')' || e.last() == '%')) return "$e×$d"
        val n = e.takeLastWhile { it.isDigit() || it == '.' }
        if (n == "0") return if (d == '0') e else e.dropLast(1) + d
        if (n.count { it.isDigit() } >= MAX_DIGITS) return e
        return e + d
    }

    private fun dot(e: String): String {
        if (e.isNotEmpty() && (e.last() == ')' || e.last() == '%')) return "$e×0."
        val n = e.takeLastWhile { it.isDigit() || it == '.' }
        return when {
            n.isEmpty() -> "$e" + "0."
            '.' in n -> e
            else -> "$e."
        }
    }

    private fun paren(e: String): String {
        val last = e.lastOrNull()
        val open = e.count { it == '(' }
        val close = e.count { it == ')' }
        return when {
            last == null || last in OPS || last == '(' -> "$e("
            open > close && (last.isDigit() || last == ')' || last == '%' || last == '.') -> "$e)"
            else -> "$e×(" // "2" then "( )" means 2 × (
        }
    }

    /** Flips the sign of the number just typed: 5 → −5, 5+3 → 5−3, 5×3 → 5×−3. */
    private fun sign(e: String): String {
        val num = e.takeLastWhile { it.isDigit() || it == '.' }
        if (num.isEmpty()) return e
        val before = e.dropLast(num.length)
        return when {
            before.endsWith("+") -> before.dropLast(1) + "−" + num
            before.endsWith("−") -> {
                val pre = before.dropLast(1)
                if (pre.isEmpty() || pre.last() in OPS || pre.last() == '(') pre + num else "$pre+$num"
            }
            else -> "$before−$num"
        }
    }

    private fun op(e: String, o: Char): String {
        if (e.isEmpty() || e.last() == '(') return if (o == '−') e + o else e // only a minus can start a number
        if (e.last() in OPS) {
            if (o == '−' && e.last() in "×÷") return e + o // 5 × −3
            val t = e.trimEnd { it in OPS } // a second operator replaces the first
            return if (t.isEmpty() || t.last() == '(') (if (o == '−') t + o else t) else t + o
        }
        return e + o
    }

    private fun fmt(v: BigDecimal): String {
        val r = v.round(MathContext(12)).stripTrailingZeros()
        if (r.signum() == 0) return "0"
        if (r.abs() >= LIMIT) throw ArithmeticException("too large")
        val p = r.toPlainString()
        return if (p.startsWith("-")) "−" + p.drop(1) else p
    }

    private class Parser(val s: String) {
        var i = 0

        fun parse(): BigDecimal {
            val v = expr()
            if (i != s.length) throw IllegalArgumentException("trailing input")
            return v
        }

        private fun peek(): Char = if (i < s.length) s[i] else '\u0000'

        private fun expr(): BigDecimal {
            var (v, _) = term()
            while (peek() == '+' || peek() == '−') {
                val plus = peek() == '+'
                i++
                val (r, pct) = term()
                val rr = if (pct) v * r else r // 50 + 10% means 50 + 10% of 50
                v = if (plus) v + rr else v - rr
            }
            return v
        }

        private fun term(): Pair<BigDecimal, Boolean> {
            var (v, pct) = unary()
            while (true) {
                when (peek()) {
                    '×' -> { i++; v = v * unary().first; pct = false }
                    '÷' -> {
                        i++
                        val r = unary().first
                        if (r.signum() == 0) throw ArithmeticException("divide by zero")
                        v = v.divide(r, MC); pct = false
                    }
                    '(' -> { v = v * unary().first; pct = false }
                    else -> return v to pct
                }
            }
        }

        private fun unary(): Pair<BigDecimal, Boolean> {
            if (peek() == '−') { i++; val (v, p) = unary(); return -v to p }
            if (peek() == '+') { i++; return unary() }
            return factor()
        }

        private fun factor(): Pair<BigDecimal, Boolean> {
            var v = primary()
            var pct = false
            while (peek() == '%') { i++; v = v.divide(HUNDRED); pct = true }
            return v to pct
        }

        private fun primary(): BigDecimal {
            if (peek() == '(') {
                i++
                val v = expr()
                if (peek() != ')') throw IllegalArgumentException("missing )")
                i++
                return v
            }
            val start = i
            while (peek().isDigit() || peek() == '.') i++
            if (i == start) throw IllegalArgumentException("number expected")
            return BigDecimal(s.substring(start, i))
        }
    }
}
