package com.noor.launcher.core.ui

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TextEchoesTest {
    private val echoes = TextEchoes()

    @Test
    fun `what the field sent comes back as an echo`() {
        echoes.sent("ن")
        assertThat(echoes.isEcho("ن")).isTrue()
    }

    @Test
    fun `an echo that arrives after newer typing is still an echo`() {
        echoes.sent("ن")
        echoes.sent("نو")
        echoes.sent("نور")
        assertThat(echoes.isEcho("نو")).isTrue()
        assertThat(echoes.isEcho("نور")).isTrue()
    }

    @Test
    fun `a value the field never sent was set outside it`() {
        echoes.sent("سؤال")
        assertThat(echoes.isEcho("")).isFalse()
    }

    @Test
    fun `once a value is set outside the field, older echoes no longer count`() {
        echoes.sent("أ")
        echoes.sent("أب")
        assertThat(echoes.isEcho("")).isFalse()
        assertThat(echoes.isEcho("أ")).isFalse()
    }

    @Test
    fun `an echo is used up once it has come back`() {
        echoes.sent("ذكر")
        assertThat(echoes.isEcho("ذكر")).isTrue()
        assertThat(echoes.isEcho("ذكر")).isFalse()
    }

    @Test
    fun `only the newest texts are kept while none come back`() {
        repeat(200) { echoes.sent("t$it") }
        assertThat(echoes.isEcho("t0")).isFalse()
        repeat(200) { echoes.sent("t$it") }
        assertThat(echoes.isEcho("t199")).isTrue()
    }
}
