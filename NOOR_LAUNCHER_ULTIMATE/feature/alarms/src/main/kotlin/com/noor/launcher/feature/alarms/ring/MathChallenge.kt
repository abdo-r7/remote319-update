package com.noor.launcher.feature.alarms.ring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.feature.alarms.R
import com.noor.launcher.feature.alarms.number
import kotlin.random.Random

/** One sum of the stop challenge, with the answer among [choices]. */
data class SumProblem(val a: Int, val b: Int, val choices: List<Int>) {
    val answer: Int get() = a + b
}

/**
 * The sums that stop an alarm set to [AlarmChallenge.MATH][com.noor.launcher.core.model.AlarmChallenge.MATH]:
 * two two-digit numbers, hard enough to wake the mind and easy enough at five in the morning.
 * The wrong choices are the slips a sleepy mind makes (a carry missed, a digit off by one), so
 * the right one cannot be guessed from the others. Seeded, so a test sees the same sums.
 */
object MathChallenge {
    const val COUNT = 3
    private const val CHOICES = 4
    private const val MIN = 12
    private const val MAX = 49

    fun problem(random: Random): SumProblem {
        val a = random.nextInt(MIN, MAX + 1)
        val b = random.nextInt(MIN, MAX + 1)
        val answer = a + b
        val slips = listOf(answer + 1, answer - 1, answer + 10, answer - 10, answer + 2, answer - 2, answer + 11, answer - 9)
            .filter { it > 0 }
            .distinct()
            .shuffled(random)
            .take(CHOICES - 1)
        return SumProblem(a, b, (slips + answer).shuffled(random))
    }

    fun random(seed: Long): Random = Random(seed)
}

/**
 * The sums, one at a time, each with four big answers. A wrong answer brings a new sum, not a
 * restart: the challenge is to wake up, not to be punished. [onSolved] runs after the last one.
 */
@Composable
internal fun MathChallengePanel(seed: Long, onSolved: () -> Unit, modifier: Modifier = Modifier) {
    var solved by rememberSaveable(seed) { mutableIntStateOf(0) }
    var attempt by rememberSaveable(seed) { mutableIntStateOf(0) }
    var wrong by rememberSaveable(seed) { mutableStateOf(false) }
    val problem = MathChallenge.problem(MathChallenge.random(seed * PRIME + attempt))
    val haptics = LocalHapticFeedback.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        Text(
            stringResource(R.string.ring_math_progress, number(solved + 1), number(MathChallenge.COUNT)),
            style = Noor.type.label,
            color = Noor.colors.textSecondary,
        )
        Text(
            stringResource(R.string.ring_math_question, number(problem.a), number(problem.b)),
            style = Noor.type.display,
            color = Noor.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (wrong) stringResource(R.string.ring_math_wrong) else " ",
            style = Noor.type.bodySmall,
            color = Noor.colors.accentGlow,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        problem.choices.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
                row.forEach { choice ->
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            .glass(Noor.colors, NoorShapes.large, strong = true)
                            .clickable(role = Role.Button) {
                                attempt++
                                if (choice == problem.answer) {
                                    wrong = false
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                    if (++solved >= MathChallenge.COUNT) onSolved()
                                } else {
                                    wrong = true
                                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                }
                            }
                            .padding(NoorSpacing.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(number(choice), style = Noor.type.title, color = Noor.colors.textPrimary)
                    }
                }
            }
        }
    }
}

private const val PRIME = 31L
