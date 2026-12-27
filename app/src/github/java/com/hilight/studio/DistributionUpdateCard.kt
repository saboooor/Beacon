package com.hilight.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Only the direct edition offers a manual GitHub release check. */
@Composable
internal fun DistributionUpdateCard() {
    val ctx = LocalContext.current
    val updateScope = rememberCoroutineScope()
    var checkingForUpdates by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    val checkForUpdates: () -> Unit = {
        checkingForUpdates = true
        updateScope.launch {
            updateResult = withContext(Dispatchers.IO) {
                GitHubUpdateChecker.check(BuildConfig.VERSION_NAME)
            }
            checkingForUpdates = false
        }
    }

    PixelCard {
        SectionTitle(
            stringResource(R.string.setup_updates_title),
            trailing = {
                Caption(
                    stringResource(
                        R.string.setup_updates_installed,
                        BuildConfig.VERSION_NAME,
                    )
                )
            },
        )
        when {
            checkingForUpdates -> Caption(stringResource(R.string.setup_updates_checking))
            updateResult == null -> Unit
            updateResult is UpdateCheckResult.Available -> Caption(
                stringResource(
                    R.string.setup_updates_available,
                    (updateResult as UpdateCheckResult.Available).release.versionName,
                )
            )
            updateResult is UpdateCheckResult.Current ->
                Caption(stringResource(R.string.setup_updates_current))
            updateResult is UpdateCheckResult.NoPublishedRelease ->
                Caption(stringResource(R.string.setup_updates_none))
            else -> Caption(stringResource(R.string.setup_updates_failed))
        }

        val available = updateResult as? UpdateCheckResult.Available
        if (available != null && !checkingForUpdates) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { openExternalUrl(ctx, available.release.pageUrl) }) {
                    ButtonLabel(stringResource(R.string.setup_updates_view_release))
                }
                TextButton(onClick = checkForUpdates) {
                    ButtonLabel(stringResource(R.string.setup_updates_check_again))
                }
            }
        } else {
            FilledTonalButton(
                onClick = checkForUpdates,
                enabled = !checkingForUpdates,
            ) {
                ButtonLabel(
                    stringResource(
                        if (checkingForUpdates) R.string.setup_updates_checking
                        else R.string.setup_updates_check,
                    )
                )
            }
        }
    }
}
