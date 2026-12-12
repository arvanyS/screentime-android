package com.mctech.screentime.ui.challenge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import com.mctech.screentime.core.norm
import androidx.compose.ui.unit.dp
import com.mctech.screentime.R
import com.mctech.screentime.data.TextLength
import java.util.Locale

/** No copy / paste menu */
private object NoTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() {}
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {}
}

private fun wordsFor(length: TextLength) = when (length) {
    TextLength.SHORT -> 5
    TextLength.MEDIUM -> 10
    TextLength.LONG -> 18
}

/** Folds Turkish letters too */
private fun String.clean(locale: Locale) = trim().replace(Regex("\\s+"), " ").lowercase(locale).norm()

@Composable
fun TextChallenge(length: TextLength, count: Int, onDone: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val words = if (locale.language == "tr") WordLists.tr else WordLists.en
    fun newText() = List(wordsFor(length)) { words.random() }.joinToString(" ")

    var done by remember { mutableIntStateOf(0) }
    var target by remember { mutableStateOf(newText()) }
    var input by remember { mutableStateOf("") }
    var pasteBlocked by remember { mutableStateOf(false) }
    val matches = input.clean(locale) == target.clean(locale)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.text_title, done + 1, count), style = MaterialTheme.typography.titleMedium)
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(target, Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        }
        CompositionLocalProvider(LocalTextToolbar provides NoTextToolbar) {
            OutlinedTextField(
                value = input,
                onValueChange = { v ->
                    // Big jump = paste
                    if (v.length - input.length > 2) pasteBlocked = true
                    else { input = v; pasteBlocked = false }
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                label = { Text(stringResource(R.string.text_type_here)) },
                isError = pasteBlocked,
                supportingText = { if (pasteBlocked) Text(stringResource(R.string.text_no_paste)) },
                // Password type hides suggestions
                visualTransformation = VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                ),
            )
        }
        Button(
            onClick = {
                done++
                input = ""
                if (done >= count) onDone() else target = newText()
            },
            enabled = matches,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.check)) }
    }
}
