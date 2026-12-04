package com.noor.launcher.core.search

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.search.calculator.Calculator
import org.junit.Test

class CalculatorTest {
    private fun calc(text: String) = Calculator.evaluate(text)?.let(Calculator::plain)

    @Test
    fun `operators follow the usual precedence`() {
        assertThat(calc("12+3×4")).isEqualTo("24")
        assertThat(calc("(12+3)×4")).isEqualTo("60")
        assertThat(calc("10 - 2 - 3")).isEqualTo("5")
        assertThat(calc("2^3^2")).isEqualTo("512")
        assertThat(calc("-2^2")).isEqualTo("-4")
        assertThat(calc("2^-1")).isEqualTo("0.5")
        assertThat(calc("200*15%")).isEqualTo("30")
        assertThat(calc("3x4")).isEqualTo("12")
    }

    @Test
    fun `decimal arithmetic is exact`() {
        assertThat(calc("0.1+0.2")).isEqualTo("0.3")
        assertThat(calc("10/4")).isEqualTo("2.5")
        assertThat(calc("1/3")).isEqualTo("0.333333333333")
        assertThat(calc("1,000+1")).isEqualTo("1001")
    }

    @Test
    fun `Arabic digits, separators and signs work`() {
        assertThat(calc("٢٠٠÷٤")).isEqualTo("50")
        assertThat(calc("٣٫٥×٢")).isEqualTo("7")
        assertThat(calc("١٬٠٠٠−١")).isEqualTo("999")
        assertThat(calc("٥٠٪×٤")).isEqualTo("2")
    }

    @Test
    fun `anything that is not a whole calculation gives nothing`() {
        listOf("12", "-5", "50%", "abc", "12+", "(1+2", "1+2)", "7÷0", "1,00+1", "2(3)", "", "0^-1").forEach {
            assertWithMessage(it).that(calc(it)).isNull()
        }
    }

    @Test
    fun `phone numbers and dates are searched for, not subtracted`() {
        listOf("010-1234-5678", "2026-12-04", "+20 100", "0100+5").forEach {
            assertWithMessage(it).that(calc(it)).isNull()
        }
        assertThat(calc("1000000-1")).isEqualTo("999999")
    }

    @Test
    fun `extreme results use an exponent, huge powers are refused`() {
        assertThat(calc("10^20*3")).isEqualTo("3E+20")
        assertThat(calc("1/10^9")).isEqualTo("1E-9")
        assertThat(calc("9^9999")).isNull()
    }

    @Test
    fun `display groups thousands in the user's digits`() {
        val value = Calculator.evaluate("1234567.5*1")!!
        assertThat(Calculator.display(value, NumeralStyle.WESTERN)).isEqualTo("1,234,567.5")
        assertThat(Calculator.display(value, NumeralStyle.EASTERN_ARABIC)).isEqualTo("١٬٢٣٤٬٥٦٧٫٥")
        assertThat(Calculator.display(Calculator.evaluate("0-1500")!!, NumeralStyle.WESTERN)).isEqualTo("-1,500")
    }
}
