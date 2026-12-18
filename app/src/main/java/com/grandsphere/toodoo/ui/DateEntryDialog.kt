package com.grandsphere.toodoo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DateEntryDialog(
    initial: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val start = remember(initial) {
        Calendar.getInstance().apply { timeInMillis = initial }
    }
    var day by remember {
        mutableStateOf(TextFieldValue(displayDayMonth(start.get(Calendar.DAY_OF_MONTH), start.get(Calendar.MONTH) + 1)))
    }
    var year by remember {
        mutableStateOf(TextFieldValue(start.get(Calendar.YEAR).toString()))
    }
    val dayFocus = remember { FocusRequester() }
    val parsed = remember(day.text, year.text, initial) {
        resolveDate(day.text, year.text, initial)
    }
    LaunchedEffect(Unit) {
        dayFocus.requestFocus()
        day = day.copy(selection = TextRange(0, day.text.length))
    }

    ToodooAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Date") },
        text = {
            Column {
                DateBox(
                    value = day,
                    onValue = { day = TextFieldValue(formatDayMonthInput(it.text), TextRange(formatDayMonthInput(it.text).length)) },
                    modifier = Modifier
                        .focusRequester(dayFocus)
                        .onFocusChanged { state ->
                            if (state.isFocused) day = day.copy(selection = TextRange(0, day.text.length))
                        },
                )
                DateBox(
                    value = year,
                    onValue = { raw ->
                        val digits = raw.text.filter { it.isDigit() }.take(4)
                        year = TextFieldValue(digits, TextRange(digits.length))
                    },
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .onFocusChanged { state ->
                            if (state.isFocused) year = year.copy(selection = TextRange(0, year.text.length))
                        },
                )
                Text(
                    parsed?.label ?: " ",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (parsed == null) 0f else 0.7f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null,
                onClick = { parsed?.let { onConfirm(it.millis) } },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DateBox(
    value: TextFieldValue,
    onValue: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val on = MaterialTheme.colorScheme.onBackground
    val action = MaterialTheme.colorScheme.secondaryContainer
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = on, fontSize = 18.sp),
        cursorBrush = SolidColor(action),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

private data class ResolvedDate(val millis: Long, val label: String)

private fun resolveDate(dayText: String, yearText: String, initial: Long): ResolvedDate? {
    val digits = dayText.filter { it.isDigit() }
    val dayMonth = parseDayMonth(digits) ?: return null
    val year = parseYear(yearText.filter { it.isDigit() }) ?: return null
    val (day, month) = dayMonth
    val cal = Calendar.getInstance().apply { timeInMillis = initial }
    cal.set(Calendar.YEAR, year)
    cal.set(Calendar.MONTH, month - 1)
    cal.set(Calendar.DAY_OF_MONTH, 1)
    val max = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    if (day !in 1..max) return null
    cal.set(Calendar.DAY_OF_MONTH, day)
    val label = SimpleDateFormat("d MMM, HH:mm (EEEE)", Locale.getDefault()).format(Date(cal.timeInMillis))
    return ResolvedDate(cal.timeInMillis, label)
}

private fun parseDayMonth(digits: String): Pair<Int, Int>? {
    val body = digits.take(4)
    val (day, month) = when (body.length) {
        3 -> body.substring(0, 1).toInt() to body.substring(1).toInt()
        4 -> body.substring(0, 2).toInt() to body.substring(2).toInt()
        else -> return null
    }
    if (month !in 1..12 || day !in 1..31) return null
    return day to month
}

private fun parseYear(digits: String): Int? {
    return when (digits.length) {
        2 -> 2000 + digits.toInt()
        4 -> digits.toInt().takeIf { it in 1970..2100 }
        else -> null
    }
}

private fun formatDayMonthInput(raw: String): String {
    val digits = raw.filter { it.isDigit() }.take(4)
    return when (digits.length) {
        0, 1, 2 -> digits
        3 -> {
            val day = digits.substring(0, 1).toInt()
            val month = digits.substring(1).toInt()
            if (month in 1..12 && day in 1..31) "${digits[0]}/${digits.substring(1)}"
            else "${digits.take(2)}/${digits[2]}"
        }
        else -> "${digits.take(2)}/${digits.drop(2)}"
    }
}

private fun displayDayMonth(day: Int, month: Int): String = "%02d/%02d".format(day, month)
