package com.hilight.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
fun MediaCard(store: Store) {
    val currentMedia = store.mediaTracker.currentMedia.collectAsStateWithLifecycle().value
    val mediaSyncEnabled by store.mediaSyncEnabled.collectAsStateWithLifecycle()
    val mediaTrackProgressEnabled by store.mediaTrackProgressEnabled.collectAsStateWithLifecycle()
    val music by store.musicLook.collectAsStateWithLifecycle()
    val visualizing = music.style != MusicStyle.OFF
    val isSample = store.mediaTracker.isSampleMode()
    val demo = isSample && !mediaSyncEnabled
    val levels = if (visualizing && currentMedia != null) {
        store.musicVisualizer.levels.collectAsStateWithLifecycle()
    } else null
    var showRawColors by remember(currentMedia != null) { mutableStateOf(false) }
    val displayColors = if (showRawColors) currentMedia?.rawColors else currentMedia?.colors

    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(currentMedia?.isPlaying) {
        if (currentMedia?.isPlaying == true) {
            while (true) {
                delay(500L)
                tick++
            }
        }
    }

    PixelCard {
        SectionTitle(
            stringResource(R.string.media_card_title),
            trailing = {
                when {
                    isSample -> LivePill(stringResource(R.string.media_sample_badge), ok = true)
                    currentMedia?.isPlaying == true -> LivePill(stringResource(R.string.media_playing), ok = true)
                    currentMedia != null -> LivePill(stringResource(R.string.media_paused), ok = false)
                }
            },
        )
        Caption(stringResource(R.string.media_card_caption))

        if (currentMedia != null && displayColors != null) {
            val media = currentMedia
            val isProgressMode = !visualizing && mediaTrackProgressEnabled && media.durationMs > 0L
            val currentProgress = if (tick >= 0) media.progress else 0f
            val previewColors = if (isProgressMode) {
                Store.computeMediaProgressPerLed(currentProgress, displayColors)
            } else {
                displayColors
            }

            val previewAmbient = remember(previewColors, isProgressMode) {
                Ambient(
                    pattern = Pattern.CUSTOM,
                    perLed = previewColors,
                    rotateMs = if (isProgressMode) 0 else 1500,
                    rotateFade = !isProgressMode,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Artwork thumbnail or music icon
                if (media.artwork != null && !media.artwork.isRecycled) {
                    Image(
                        bitmap = media.artwork.asImageBitmap(),
                        contentDescription = media.title,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(media.primaryColor).copy(alpha = 0.25f))
                            .border(1.dp, Color(media.primaryColor).copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color(media.primaryColor),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                // Title & Artist
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        media.title ?: stringResource(R.string.media_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!media.artist.isNullOrBlank()) {
                        Text(
                            media.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (media.durationMs > 0L) {
                        val currentPos = if (tick >= 0) media.currentPositionMs() else 0L
                        Text(
                            text = "${formatPlaybackTime(currentPos)} / ${formatPlaybackTime(media.durationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }

                // Bands has a full-size interactive preview next to its frequency picker.
                if (music.style != MusicStyle.BANDS) {
                    val status by store.musicVisualizer.status.collectAsStateWithLifecycle()
                    if (levels != null && (isSample || status != MusicStatus.IDLE)) {
                        MusicDiscPreview(
                            palette = music.ledColors(displayColors),
                            levels = levels,
                            demo = music.takeIf { demo },
                            modifier = Modifier.size(64.dp),
                        )
                    } else {
                        HiLightDiscPreview(
                            pattern = Pattern.CUSTOM,
                            cfg = previewAmbient,
                            active = true,
                            modifier = Modifier.size(50.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 8 Color Swatches (click to toggle between optimized and raw artwork colors)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showRawColors = !showRawColors }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    displayColors.forEachIndexed { _, c ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .background(Color(c), CircleShape)
                                .border(
                                    1.5.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    CircleShape,
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (showRawColors) R.string.media_colors_original
                            else R.string.media_colors_optimized
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            if (showRawColors) R.string.media_tap_for_optimized
                            else R.string.media_tap_for_original
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        } else {
            Caption(stringResource(R.string.media_no_playback))
        }

        // Live Media Sync Toggle
        ToggleRow(
            stringResource(R.string.media_sync_toggle),
            mediaSyncEnabled,
        ) {
            store.setMediaSyncEnabled(it)
        }
        Caption(stringResource(R.string.media_sync_hint))

        MusicLookControls(music, displayColors, levels, demo, store::setMusicLook)
        if (visualizing) {
            MusicAccessControls(store, isSample, mediaSyncEnabled)
        } else {
            // Keep the saved track-progress preference while a visualizer owns the ring.
            ToggleRow(
                stringResource(R.string.media_track_progress_toggle),
                mediaTrackProgressEnabled,
            ) {
                store.setMediaTrackProgressEnabled(it)
            }
            Caption(stringResource(R.string.media_track_progress_hint))
        }

        // Sample music button for easy testing & demo
        OutlinedButton(
            onClick = { store.mediaTracker.toggleSampleMedia() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            ButtonLabel(
                stringResource(
                    if (isSample) R.string.media_exit_sample
                    else R.string.media_test_sample
                )
            )
        }
    }
}

