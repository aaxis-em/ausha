package com.ausha.receiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun PhoneScreen(
    state: AudioEngine.State,
    failure: String?,
    microphoneGranted: Boolean,
    muted: Boolean,
    onMuteChange: (Boolean) -> Unit,
    onEnd: () -> Unit,
    onRequestMicrophone: () -> Unit,
) {
    var helpOpen by rememberSaveable { mutableStateOf(false) }
    ThumbScaffold(
        body = {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusHeadline(statusLabel(state, failure, callMode = true, muted = muted))
                }
            }

            if (!microphoneGranted) {
                Text(
                    stringResource(R.string.phone_needs_microphone),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = onRequestMicrophone, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.phone_grant_microphone))
                }
            }

            ExpandableSection(
                title = stringResource(R.string.help),
                showDescription = stringResource(R.string.help_show_description),
                hideDescription = stringResource(R.string.help_hide_description),
                open = helpOpen,
                onOpenChange = { helpOpen = it },
            ) {
                Text(
                    stringResource(R.string.phone_headphones_warning),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.phone_pick_input),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.phone_quality_note),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        actions = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (microphoneGranted && state == AudioEngine.State.Playing) {
                    AushaRoundAction(
                        icon = if (muted) R.drawable.ic_mic_off else R.drawable.ic_mic,
                        label = stringResource(if (muted) R.string.unmute else R.string.mute),
                        description = stringResource(
                            if (muted) R.string.unmute_description else R.string.mute_description,
                        ),
                        onClick = { onMuteChange(!muted) },
                        engaged = muted,
                    )
                }
                AushaRoundAction(
                    icon = R.drawable.ic_call_end,
                    label = stringResource(R.string.end_call),
                    description = stringResource(R.string.end_call_description),
                    onClick = onEnd,
                )
            }
        },
    )
}
