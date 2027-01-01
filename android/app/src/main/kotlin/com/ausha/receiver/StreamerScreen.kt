package com.ausha.receiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamerScreen(
    state: AudioEngine.State,
    failure: String?,
    latency: AudioEngine.Latency,
    onLatencyChange: (AudioEngine.Latency) -> Unit,
    detailsOpen: Boolean,
    onDetailsOpenChange: (Boolean) -> Unit,
    onStop: () -> Unit,
) {
    var stats by remember { mutableStateOf(Stats()) }
    val playing = state == AudioEngine.State.Playing
    LaunchedEffect(detailsOpen, playing) {
        if (!detailsOpen) return@LaunchedEffect
        stats = Playback.engine.snapshotStats()
        if (!playing) return@LaunchedEffect
        while (true) {
            delay(500)
            stats = Playback.engine.snapshotStats()
        }
    }

    ThumbScaffold(
        body = {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusHeadline(statusLabel(state, failure, callMode = false))
                }
            }

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.latency), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AudioEngine.Latency.presets.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = latency == option,
                            onClick = { onLatencyChange(option) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index,
                                AudioEngine.Latency.presets.size,
                            ),
                        ) { Text(latencyName(option)) }
                    }
                }
                Text(latencyHint(latency), style = MaterialTheme.typography.bodySmall)
            }

            ExpandableSection(
                title = stringResource(R.string.details),
                showDescription = stringResource(R.string.details_show_description),
                hideDescription = stringResource(R.string.details_hide_description),
                open = detailsOpen,
                onOpenChange = onDetailsOpenChange,
            ) {
                StatsDetails(stats)
            }
        },
        actions = {
            AushaRoundAction(
                icon = R.drawable.ic_speaker_off,
                label = stringResource(R.string.stop),
                description = stringResource(R.string.stop_description),
                onClick = onStop,
            )
        },
    )
}
