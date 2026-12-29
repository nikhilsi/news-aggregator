package com.omspark.clearnews.ui.alerts

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omspark.clearnews.alerts.AlertKind
import com.omspark.clearnews.alerts.Alerts
import com.omspark.clearnews.alerts.PhoneSettings
import java.util.Calendar

/** The switches in Settings. The words are the iPhone app's. */
@Composable
fun AlertSettings(alerts: Alerts) {
    val state by alerts.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val turnOn = rememberTurnOn(alerts)

    Column {
        SwitchRow(AlertKind.MORNING.title, state.morning) { on ->
            if (on) turnOn(AlertKind.MORNING) else alerts.set(AlertKind.MORNING, false)
        }
        if (state.morning) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { pickTime(context, state.minutes, alerts::setTime) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Text("Time", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    timeLabel(context, state.minutes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        SwitchRow(AlertKind.BREAKING.title, state.breaking) { on ->
            if (on) turnOn(AlertKind.BREAKING) else alerts.set(AlertKind.BREAKING, false)
        }
        if (state.blocked) {
            Blocked("Notifications are off for ClearNews in Android Settings.") { PhoneSettings.open(context) }
        }
        for (kind in state.blockedKinds) {
            Blocked("${kind.title} is off in Android Settings.") { PhoneSettings.open(context, kind) }
        }
        Text(
            "Morning edition: Today's top story, once a day at the time you pick. Breaking news: when many outlets " +
                "cover a big story at once; at most one a day, never between 10 PM and 7 AM.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Shown once under Today's finish line. */
@Composable
fun MorningOffer(alerts: Alerts, modifier: Modifier = Modifier) {
    val state by alerts.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val turnOn = rememberTurnOn(alerts)
    if (!state.offer) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(bottom = 16.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Get this every morning at ${timeLabel(context, state.minutes)}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { turnOn(AlertKind.MORNING) }) { Text("Turn on") }
        }
        IconButton(onClick = alerts::dismissOffer) {
            Icon(Icons.Default.Close, contentDescription = "Not now", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Turns a kind on. Android 13 and newer ask the reader first, the first time. */
@Composable
private fun rememberTurnOn(alerts: Alerts): (AlertKind) -> Unit {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf<AlertKind?>(null) }
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asking?.let { if (granted) alerts.set(it, true) else alerts.refused(it) }
        asking = null
    }
    return { kind ->
        if (mustAsk(context)) {
            asking = kind
            question.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            alerts.set(kind, true)
        }
    }
}

private fun mustAsk(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

private fun pickTime(context: Context, minutes: Int, onPick: (Int) -> Unit) =
    TimePickerDialog(context, { _, hour, minute -> onPick(hour * 60 + minute) }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(context)).show()

/** "7:00 AM", or "07:00" on a phone set to 24 hours. */
private fun timeLabel(context: Context, minutes: Int): String {
    val day = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60)
        set(Calendar.MINUTE, minutes % 60)
    }
    return DateFormat.getTimeFormat(context).format(day.time)
}

@Composable
private fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
        .fillMaxWidth()
        .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 56.dp)
        .padding(horizontal = 16.dp),
) {
    Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    // The whole row is the switch.
    Switch(checked = on, onCheckedChange = null)
}

@Composable
private fun Blocked(text: String, onOpen: () -> Unit) = Column(Modifier.padding(horizontal = 16.dp)) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    TextButton(onClick = onOpen, contentPadding = PaddingValues(vertical = 8.dp)) { Text("Open Android Settings") }
}
