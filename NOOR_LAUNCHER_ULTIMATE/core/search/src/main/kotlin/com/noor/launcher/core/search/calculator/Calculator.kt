package com.noor.launcher.core.search.calculator

import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.model.NumeralStyle
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * The search field's calculator: + − × ÷ ^ % and brackets, typed with Western or Eastern Arabic
 * digits. The arithmetic is decimal, so 0.1 + 0.2 is 0.3. Anything that is not a complete
 * calculation — a word, a lone number, a phone number, a date — gives `null`, so ordinary
 * searches never show a calculator row.
 */
object Calculator {

    fun evaluate(text: String): BigDecimal? {
        val chars = text.trim().map(::normalize)
        val tokens = tokenize(chars) ?: return null
        if (looksLikeNumberNotSum(chars, tokens)) return null
        val parser = Parser(tokens)
        val value = parser.parse() ?: return null
        return value.takeIf { parser.binaryOperators > 0 }
    }

    /** The value for the clipboard: Western digits, no grouping, an exponent only for extremes. */
    fun plain(value: BigDecimal): String {
        val rounded = value.round(DISPLAY).stripTrailingZeros()
        if (rounded.signum() == 0) return "0"
        val integerDigits = rounded.precision() - rounded.scale()
        return if (integerDigits > MAX_PLAIN_DIGITS || integerDigits < MIN_PLAIN_EXPONENT) rounded.toString() else rounded.toPlainString()
    }

    /** The value for display: grouped thousands, in the user's digits. */
    fun display(value: BigDecimal, style: NumeralStyle): String {
        val plain = plain(value)
        if ('E' in plain) return Numerals.format(plain, style)
        val negative = plain.startsWith('-')
        val unsigned = plain.removePrefix("-")
        val integer = unsigned.substringBefore('.')
        val fraction = unsigned.substringAfter('.', missingDelimiterValue = "")
        val grouped = integer.reversed().chunked(3).joinToString(",").reversed()
        val western = buildString {
            if (negative) append('-')
            append(grouped)
            if (fraction.isNotEmpty()) append('.').append(fraction)
        }
        return when (style) {
            NumeralStyle.WESTERN -> western
            // Arabic separators go with Arabic digits: ٫ for the decimal point, ٬ for thousands.
            NumeralStyle.EASTERN_ARABIC -> Numerals.format(western, style).replace(',', '٬').replace('.', '٫')
        }
    }

    private sealed interface Token {
        data class Number(val value: BigDecimal, val digits: Int, val leadingZero: Boolean) : Token
        data class Operator(val symbol: Char) : Token
    }

    private fun normalize(c: Char): Char = when (c) {
        in '٠'..'٩' -> '0' + (c - '٠')
        in '۰'..'۹' -> '0' + (c - '۰')
        '٫' -> '.'
        '٬' -> ','
        '×', 'x', 'X', '✕' -> '*'
        '÷' -> '/'
        '−', '–' -> '-'
        '٪' -> '%'
        else -> c
    }

    private fun tokenize(s: List<Char>): List<Token>? {
        if (s.isEmpty()) return null
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < s.size) {
            val c = s[i]
            when {
                c == ' ' -> i++
                c in "+-*/^%()" -> {
                    tokens += Token.Operator(c)
                    i++
                }
                c in '0'..'9' || c == '.' -> {
                    val number = StringBuilder()
                    var digits = 0
                    var point = false
                    while (i < s.size) {
                        val d = s[i]
                        when {
                            d in '0'..'9' -> { number.append(d); digits++; i++ }
                            d == '.' && !point -> { number.append(d); point = true; i++ }
                            // A thousands separator: only before exactly three digits, before the point.
                            d == ',' && !point && digits > 0 -> {
                                val group = s.subList(i + 1, minOf(i + 4, s.size))
                                val after = s.getOrNull(i + 4)
                                if (group.size != 3 || group.any { it !in '0'..'9' } || (after != null && after in '0'..'9')) return null
                                i++
                            }
                            else -> break
                        }
                    }
                    if (digits == 0) return null
                    val raw = number.toString()
                    tokens += Token.Number(BigDecimal(raw), digits, leadingZero = raw.length > 1 && raw[0] == '0' && raw[1] != '.')
                }
                else -> return null
            }
        }
        return tokens
    }

    /**
     * Phone numbers (+20 10…, 010-1234-5678) and dates (2026-12-04) are digits with dashes: they
     * are searched for, not subtracted. "10 - 2 - 3", with spaces, is still a calculation.
     */
    private fun looksLikeNumberNotSum(s: List<Char>, tokens: List<Token>): Boolean {
        if (tokens.any { it is Token.Operator && it.symbol != '-' && it.symbol != '+' }) return false
        val startsWithPlus = s.first() == '+'
        val leadingZero = tokens.any { it is Token.Number && it.leadingZero }
        val tightDashes = (1 until s.size - 1).count { i -> s[i] == '-' && s[i - 1] in '0'..'9' && s[i + 1] in '0'..'9' }
        return startsWithPlus || leadingZero || tightDashes >= 2
    }

    /**
     * expression := term (('+' | '-') term)*
     * term       := unary (('*' | '/') unary)*
     * unary      := ('-' | '+') unary | power      so −2^2 is −4
     * power      := postfix ('^' unary)?           right-associative: 2^3^2 is 2^9
     * postfix    := primary '%'*
     * primary    := number | '(' expression ')'
     */
    private class Parser(private val tokens: List<Token>) {
        private var pos = 0
        var binaryOperators = 0
            private set

        fun parse(): BigDecimal? {
            val value = expression() ?: return null
            return value.takeIf { pos == tokens.size }
        }

        private fun peek(): Char? = (tokens.getOrNull(pos) as? Token.Operator)?.symbol

        private fun expression(): BigDecimal? {
            var left = term() ?: return null
            while (true) {
                val op = peek()
                if (op != '+' && op != '-') return left
                pos++
                binaryOperators++
                val right = term() ?: return null
                left = if (op == '+') left.add(right, WORK) else left.subtract(right, WORK)
            }
        }

        private fun term(): BigDecimal? {
            var left = unary() ?: return null
            while (true) {
                val op = peek()
                if (op != '*' && op != '/') return left
                pos++
                binaryOperators++
                val right = unary() ?: return null
                left = when {
                    op == '*' -> left.multiply(right, WORK)
                    right.signum() == 0 -> return null
                    else -> left.divide(right, WORK)
                }
            }
        }

        private fun unary(): BigDecimal? = when (peek()) {
            '-' -> { pos++; unary()?.negate() }
            '+' -> { pos++; unary() }
            else -> power()
        }

        private fun power(): BigDecimal? {
            val base = postfix() ?: return null
            if (peek() != '^') return base
            pos++
            binaryOperators++
            val exponent = unary() ?: return null
            return pow(base, exponent)
        }

        private fun postfix(): BigDecimal? {
            var value = primary() ?: return null
            while (peek() == '%') {
                pos++
                value = value.divide(HUNDRED, WORK)
            }
            return value
        }

        private fun primary(): BigDecimal? {
            val token = tokens.getOrNull(pos) ?: return null
            if (token is Token.Number) {
                pos++
                return token.value
            }
            if (peek() != '(') return null
            pos++
            val value = expression() ?: return null
            if (peek() != ')') return null
            pos++
            return value
        }

        private fun pow(base: BigDecimal, exponent: BigDecimal): BigDecimal? {
            val whole = exponent.stripTrailingZeros()
            if (whole.scale() <= 0) {
                val n = whole.toBigInteger()
                if (n.abs() > MAX_EXPONENT) return null
                if (base.signum() == 0 && n.signum() < 0) return null
                return base.pow(n.toInt(), WORK)
            }
            val result = Math.pow(base.toDouble(), exponent.toDouble())
            return if (result.isNaN() || result.isInfinite()) null else BigDecimal(result, WORK)
        }
    }

    private val WORK = MathContext.DECIMAL128
    private val DISPLAY = MathContext(12, RoundingMode.HALF_EVEN)
    private val HUNDRED = BigDecimal(100)
    private val MAX_EXPONENT = java.math.BigInteger.valueOf(999)
    private const val MAX_PLAIN_DIGITS = 15
    private const val MIN_PLAIN_EXPONENT = -5
}
