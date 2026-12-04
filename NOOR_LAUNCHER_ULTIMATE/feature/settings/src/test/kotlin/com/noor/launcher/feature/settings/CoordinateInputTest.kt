package com.noor.launcher.feature.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CoordinateInputTest {
    @Test
    fun `Latin and Arabic keyboards are both understood`() {
        assertThat(CoordinateInput.parse("30.0444")).isWithin(1e-9).of(30.0444)
        assertThat(CoordinateInput.parse("٣٠٫٠٤٤٤")).isWithin(1e-9).of(30.0444)
        assertThat(CoordinateInput.parse("۳۰.۵")).isWithin(1e-9).of(30.5)
        assertThat(CoordinateInput.parse(" -33,86 ")).isWithin(1e-9).of(-33.86)
        assertThat(CoordinateInput.parse("−33.86")).isWithin(1e-9).of(-33.86)
        assertThat(CoordinateInput.parse("21.4225°")).isWithin(1e-9).of(21.4225)
    }

    @Test
    fun `malformed values are rejected`() {
        assertThat(CoordinateInput.parse("")).isNull()
        assertThat(CoordinateInput.parse("abc")).isNull()
        assertThat(CoordinateInput.parse("1.2.3")).isNull()
        assertThat(CoordinateInput.parse("NaN")).isNull()
        assertThat(CoordinateInput.parse("Infinity")).isNull()
    }
}
