package com.ausha.receiver

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun ConnectScreen(
    state: AudioEngine.State,
    failure: String?,
    senders: List<Sender>,
    host: String,
    port: String,
    token: String,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onPickSender: (Sender) -> Unit,
    onConnect: () -> Unit,
    onScanQr: () -> Unit,
    showLastPairing: Boolean,
) {
    val scanDescription = stringResource(R.string.scan_qr_description)
    val canConnect = host.isNotBlank() && token.isNotBlank()

    ThumbScaffold(
        body = {
            if (state == AudioEngine.State.Failed) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        StatusHeadline(statusLabel(state, failure, callMode = false))
                    }
                }
            }

            if (showLastPairing && host.isNotBlank() && token.isNotBlank()) {
                Text(
                    stringResource(R.string.last_pairing),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (senders.isNotEmpty()) {
                Text(
                    stringResource(R.string.senders_on_network),
                    style = MaterialTheme.typography.titleSmall,
                )
                Column {
                    senders.forEach { sender ->
                        ListItem(
                            headlineContent = { Text(sender.name) },
                            supportingContent = {
                                Text(stringResource(R.string.sender_address_port, sender.host, sender.port))
                            },
                            modifier = Modifier.clickable { onPickSender(sender) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = host,
                onValueChange = onHostChange,
                label = { Text(stringResource(R.string.sender_address)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = port,
                    onValueChange = onPortChange,
                    label = { Text(stringResource(R.string.port)) },
                    singleLine = true,
                    modifier = Modifier.width(120.dp),
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = onTokenChange,
                    label = { Text(stringResource(R.string.pairing_token)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        actions = {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AushaRoundAction(
                    icon = R.drawable.ic_qr,
                    label = stringResource(R.string.scan_qr),
                    description = scanDescription,
                    onClick = onScanQr,
                    modifier = Modifier.align(Alignment.End),
                )
                AushaFilledButton(
                    label = stringResource(R.string.connect),
                    onClick = onConnect,
                    enabled = canConnect,
                )
            }
        },
    )
}
