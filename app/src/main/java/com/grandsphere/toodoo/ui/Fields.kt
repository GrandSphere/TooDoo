package com.grandsphere.toodoo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.DialogInterface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.Calendar

@Composable
fun toodooFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onBackground,
    unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
    focusedBorderColor = MaterialTheme.colorScheme.secondaryContainer,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    cursorColor = MaterialTheme.colorScheme.secondaryContainer,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
)

fun Context.pickDateTime(initial: Long, onResult: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = initial }
    DatePickerDialog(
        this,
        { _, year, month, day ->
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    val next = Calendar.getInstance()
                    next.set(year, month, day, hour, minute, 0)
                    next.set(Calendar.MILLISECOND, 0)
                    onResult(next.timeInMillis)
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true,
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
    ).show()
}

fun Context.pickDueDate(initial: Long?, onResult: (Long?) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = initial ?: System.currentTimeMillis() }
    val dialog = DatePickerDialog(
        this,
        { _, year, month, day ->
            val next = Calendar.getInstance()
            next.set(year, month, day, 12, 0, 0)
            next.set(Calendar.MILLISECOND, 0)
            onResult(next.timeInMillis)
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
    )
    if (initial != null) {
        dialog.setButton(DialogInterface.BUTTON_NEUTRAL, "Clear") { _, _ -> onResult(null) }
    }
    dialog.show()
}
