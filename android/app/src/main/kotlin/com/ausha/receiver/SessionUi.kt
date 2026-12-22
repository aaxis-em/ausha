package com.ausha.receiver

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun statusLabel(
    state: AudioEngine.State,
    failure: String?,
    callMode: Boolean,
    muted: Boolean = false,
): String =
    when (state) {
        AudioEngine.State.Idle -> stringResource(R.string.status_not_connected)
        AudioEngine.State.Connecting -> stringResource(
            if (callMode) R.string.status_connecting_call else R.string.status_connecting,
        )
        AudioEngine.State.Playing -> stringResource(
            when {
                callMode && muted -> R.string.status_on_call_muted
                callMode -> R.string.status_on_call
                else -> R.string.status_playing
            },
        )
        AudioEngine.State.Stopped -> stringResource(R.string.status_stopped)
        AudioEngine.State.Failed -> stringResource(
            R.string.status_failed,
            failure ?: stringResource(R.string.status_failed_unknown),
        )
    }

@Composable
fun StatusHeadline(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun ThumbScaffold(
    body: @Composable ColumnScope.() -> Unit,
    actions: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = body,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            actions()
        }
    }
}

@Composable
fun ExpandableSection(
    title: String,
    showDescription: String,
    hideDescription: String,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = { onOpenChange(!open) })
            .semantics {
                contentDescription = if (open) hideDescription else showDescription
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(if (open) R.string.section_hide else R.string.section_show),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) {
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
fun StatsDetails(stats: Stats) {
    Metric(stringResource(R.string.stat_latency), stringResource(R.string.stat_ms, stats.latencyMs))
    Metric(
        stringResource(R.string.stat_buffer),
        stringResource(R.string.stat_buffer_value, stats.depthMs, stats.targetMs),
    )
    Metric(
        stringResource(R.string.stat_jitter),
        stringResource(R.string.stat_ms_one_decimal, stats.jitterMs),
    )
    Metric(stringResource(R.string.stat_loss), stringResource(R.string.stat_loss_value, stats.lossPercent))
    Metric(stringResource(R.string.stat_fec), stats.recovered.toString())
    Metric(stringResource(R.string.stat_concealed), stats.concealed.toString())
    Metric(stringResource(R.string.stat_underruns), stats.underruns.toString())
    Metric(stringResource(R.string.stat_clock), stringResource(R.string.stat_clock_value, stats.ratio))
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
    }
}

@Composable
fun latencyName(latency: AudioEngine.Latency): String = stringResource(
    when (latency) {
        AudioEngine.Latency.Low -> R.string.latency_low
        AudioEngine.Latency.Stable -> R.string.latency_stable
        else -> R.string.latency_balanced
    },
)

@Composable
fun latencyHint(latency: AudioEngine.Latency): String = stringResource(
    when (latency) {
        AudioEngine.Latency.Low -> R.string.latency_low_hint
        AudioEngine.Latency.Stable -> R.string.latency_stable_hint
        else -> R.string.latency_balanced_hint
    },
)
