package com.noor.launcher.feature.alarms.ring

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.abs

class MathChallengeTest {
    private val problems = (0L until 500L).map { MathChallenge.problem(MathChallenge.random(it)) }

    @Test
    fun `every sum offers its answer among four different choices`() {
        problems.forEach { p ->
            assertThat(p.choices).hasSize(4)
            assertThat(p.choices.toSet()).hasSize(4)
            assertThat(p.choices).contains(p.answer)
            assertThat(p.a).isIn(12..49)
            assertThat(p.b).isIn(12..49)
        }
    }

    @Test
    fun `the wrong choices are the slips of a sleepy mind, close to the answer`() {
        problems.forEach { p -> p.choices.forEach { assertThat(abs(it - p.answer)).isAtMost(11) } }
    }

    @Test
    fun `the answer is not always in the same place`() {
        assertThat(problems.map { it.choices.indexOf(it.answer) }.toSet()).containsExactly(0, 1, 2, 3)
    }

    @Test
    fun `the same seed gives the same sums`() {
        assertThat(MathChallenge.problem(MathChallenge.random(7))).isEqualTo(MathChallenge.problem(MathChallenge.random(7)))
    }
}
