package com.mctech.screentime.ui.challenge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mctech.screentime.R
import com.mctech.screentime.data.Difficulty
import kotlin.random.Random

data class MathProblem(val text: String, val answer: Long)

object MathGen {
    private fun r(a: Int, b: Int) = Random.nextInt(a, b + 1)

    fun next(d: Difficulty): MathProblem = when (d) {
        Difficulty.EASY -> when (r(0, 2)) {
            0 -> { val a = r(5, 49); val b = r(5, 49); MathProblem("$a + $b", (a + b).toLong()) }
            1 -> { val a = r(20, 99); val b = r(2, a - 1); MathProblem("$a − $b", (a - b).toLong()) }
            else -> { val a = r(2, 9); val b = r(2, 9); MathProblem("$a × $b", (a * b).toLong()) }
        }
        Difficulty.MEDIUM -> when (r(0, 3)) {
            0 -> { val a = r(100, 499); val b = r(100, 499); MathProblem("$a + $b", (a + b).toLong()) }
            1 -> { val a = r(200, 999); val b = r(50, a - 1); MathProblem("$a − $b", (a - b).toLong()) }
            2 -> { val a = r(12, 49); val b = r(3, 9); MathProblem("$a × $b", (a * b).toLong()) }
            else -> { val b = r(3, 12); val q = r(6, 25); MathProblem("${b * q} ÷ $b", q.toLong()) }
        }
        Difficulty.HARD -> when (r(0, 3)) {
            0 -> { val a = r(13, 79); val b = r(12, 39); MathProblem("$a × $b", (a * b).toLong()) }
            1 -> { val a = r(11, 29); val b = r(6, 19); val c = r(100, 499); MathProblem("$a × $b + $c", (a * b + c).toLong()) }
            2 -> { val a = r(15, 60); val b = r(15, 60); val c = r(3, 12); MathProblem("($a + $b) × $c", ((a + b) * c).toLong()) }
            else -> {
                // Keep answers non-negative
                val a = r(12, 30); val b = r(12, 30); val c = r(5, 15); val d = r(5, 15)
                if (a * b >= c * d) MathProblem("$a × $b − $c × $d", (a * b - c * d).toLong())
                else MathProblem("$c × $d − $a × $b", (c * d - a * b).toLong())
            }
        }
    }
}

@Composable
fun MathChallenge(difficulty: Difficulty, count: Int, onDone: () -> Unit) {
    var solved by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(MathGen.next(difficulty)) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var switched by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // Focus lost: hide and replace question
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (!windowFocused) {
            switched = true
        } else if (switched) {
            problem = MathGen.next(difficulty)
            input = ""
            wrong = false
        }
    }

    fun check() {
        if (input.trim().toLongOrNull() == problem.answer) {
            wrong = false
            solved++
            if (solved >= count) onDone() else problem = MathGen.next(difficulty)
        } else {
            wrong = true
            problem = MathGen.next(difficulty)
        }
        input = ""
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.math_title, solved + 1, count), style = MaterialTheme.typography.titleMedium)
        if (windowFocused) {
            Text(problem.text + " = ?", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        } else {
            Text("? = ?", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline)
        }
        if (switched) {
            Text(stringResource(R.string.math_switched), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        OutlinedTextField(
            value = input,
            onValueChange = { v -> input = v.filter { it.isDigit() }.take(9) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true,
            label = { Text(stringResource(R.string.math_answer)) },
            isError = wrong,
            supportingText = { if (wrong) Text(stringResource(R.string.math_wrong)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (input.isNotBlank()) check() }),
        )
        Button(onClick = { check() }, enabled = input.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.check))
        }
    }
}
