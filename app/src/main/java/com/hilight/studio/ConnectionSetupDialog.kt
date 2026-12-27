package com.hilight.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ConnectionSetupDialog(
    store: Store,
    onDismiss: () -> Unit,
) {
    val status by store.status.collectAsStateWithLifecycle()
    val active by store.activeTransport.collectAsStateWithLifecycle()
    val rendererConnected = store.isRendererConnectedForUi(status)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.setup_privileged_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                LivePill(
                    text = if (rendererConnected) {
                        stringResource(
                            R.string.main_connected_pill,
                            status.ledCount,
                            stringResource(active.labelRes),
                        )
                    } else {
                        stringResource(R.string.main_not_connected)
                    },
                    ok = rendererConnected,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (rendererConnected) {
                    PixelCard(tone = 0) {
                        SafetyDetails(store, status)
                    }
                }

                ConnectionCards(store, rendererConnected)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                ButtonLabel(stringResource(R.string.common_close))
            }
        },
    )
}
