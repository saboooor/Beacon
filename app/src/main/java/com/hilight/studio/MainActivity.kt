package com.hilight.studio

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    /** Counts the "open Setup" intents this instance received, so each one switches the tab. */
    private var setupRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A recreated activity still holds the intent it was started with, but the user may have left
        // Setup since; its saved tab wins.
        if (savedInstanceState == null) noteSetupRequest(intent)
        val store = Store.get(this)
        setContent {
            val dynamic by store.dynamicColor.collectAsStateWithLifecycle()
            HiLightTheme(dynamicColor = dynamic) {
                App(store, setupRequests)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        noteSetupRequest(intent)
    }

    private fun noteSetupRequest(intent: Intent?) {
        if (opensSetup(intent?.action)) setupRequests++
    }

    override fun onResume() {
        super.onResume()
        val store = Store.get(this)
        store.syncForegroundWatcher()
        store.mediaTracker.startListening()
        store.refreshMusicPermission()
        // The renderer and status file are read on IO first, so resuming never waits on them on
        // the main thread (review 2 #9).
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { store.prefetchStatus() }
            store.refreshStatus()
        }
    }

    /** A test the user started by hand must not outlive the screen they started it from. */
    override fun onStop() {
        super.onStop()
        Store.get(this).stopPreview()
    }
}

private enum class Tab(@StringRes val labelRes: Int, val icon: ImageVector) {
    AMBIENT(R.string.tab_style, Icons.Rounded.Tune),
    APPS(R.string.tab_apps, Icons.Rounded.Apps),
    SETUP(R.string.tab_setup, Icons.Rounded.Settings),
}

/**
 * Explains what the safety limits are doing, so dark lights never look like a fault.
 *
 * The countdown ticks locally between status polls, which arrive about every 1.5 s.
 */
@Composable
internal fun SafetyState(light: MainLight, current: Boolean, litUntil: Long, onLightAgain: () -> Unit) {
    when (light) {
        MainLight.RESTING -> Caption(stringResource(R.string.live_safety_resting))
        MainLight.AUTO_OFF -> CaptionAction(
            text = stringResource(R.string.live_safety_timed_out),
            button = stringResource(R.string.live_light_again),
            onClick = onLightAgain,
        )
        MainLight.LIT -> {
            // Rounded up, so the last second reads 1 and not 0.
            val secondsLeft = { (litUntil - SystemClock.elapsedRealtime() + 999) / 1000 }
            var seconds by remember { mutableLongStateOf(secondsLeft().coerceAtLeast(1)) }
            // Ticks only while the screen is started, and stops at zero (N-17). A line on its way out
            // keeps the time it had: switching off ends the light time at once.
            val lifecycleOwner = LocalLifecycleOwner.current
            LaunchedEffect(litUntil, current, lifecycleOwner) {
                if (current) lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    var left = secondsLeft()
                    while (left > 0) {
                        seconds = left
                        delay(500)
                        left = secondsLeft()
                    }
                }
            }
            Caption(stringResource(R.string.live_safety_countdown, seconds))
        }
        else -> Unit
    }
}

@Composable
private fun rememberMainStyle(store: Store, status: HelperStatus): Pair<MainLight, Long> {
    val window by store.ambientWindowUntil.collectAsStateWithLifecycle()
    val readAt = remember(status) { SystemClock.elapsedRealtime() }
    val litUntil = mainStyleLitUntil(status, window, readAt)
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val ambient by store.ambient.collectAsStateWithLifecycle()
    val suppression by store.suppression.collectAsStateWithLifecycle()
    val light = mainLight(
        store.isRendererConnectedForUi(status), enabled, suppression != null,
        status.resting, ambient.pattern, timedOut = !rememberBeforeElapsed(litUntil),
    )
    return light to litUntil
}

@Composable
internal fun SafetyDetails(store: Store, status: HelperStatus) {
    val (light, litUntil) = rememberMainStyle(store, status)
    if (!status.safetyGuards || litUntil == Long.MAX_VALUE) {
        Caption(stringResource(R.string.live_safety_disabled))
    } else {
        SafetyState(light, current = true, litUntil, onLightAgain = { store.pushCurrent() })
        Caption(stringResource(R.string.live_duty_used, status.dutyPct))
    }
    Caption(
        stringResource(
            R.string.live_renderer_pid, status.pid,
            stringResource(if (status.sessionOpen) R.string.live_session_open else R.string.live_session_closed),
        )
    )
}

/** True until the elapsed-realtime moment [untilElapsed], then false; recomposes only at the edge. */
@Composable
private fun rememberBeforeElapsed(untilElapsed: Long): Boolean {
    var before by remember(untilElapsed) {
        mutableStateOf(SystemClock.elapsedRealtime() < untilElapsed)
    }
    LaunchedEffect(untilElapsed) {
        val left = untilElapsed - SystemClock.elapsedRealtime()
        if (left > 0) delay(left)
        before = false
    }
    return before
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(store: Store, setupRequests: Int) {
    // saved, so a rotation or a recreated activity does not drop the user back on Style
    var tabIndex by rememberSaveable { mutableIntStateOf(if (setupRequests > 0) Tab.SETUP.ordinal else 0) }
    // An intent that reaches an existing or restored activity overrides the saved tab.
    LaunchedEffect(setupRequests) { if (setupRequests > 0) tabIndex = Tab.SETUP.ordinal }
    // The inspector's "Add app rule" names an app; the Apps tab opens its editor.
    val ruleRequest by store.ruleRequest.collectAsStateWithLifecycle()
    LaunchedEffect(ruleRequest) { if (ruleRequest != null) tabIndex = Tab.APPS.ordinal }
    val tab = Tab.entries[tabIndex.coerceIn(0, Tab.entries.lastIndex)]
    val status by store.status.collectAsStateWithLifecycle()
    val active by store.activeTransport.collectAsStateWithLifecycle()
    val previewRun by store.previewRun.collectAsStateWithLifecycle()
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val ambient by store.ambient.collectAsStateWithLifecycle()
    val previewLook by store.previewLook.collectAsStateWithLifecycle()
    val suppression by store.suppression.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    AskWhenNotificationsAreNeeded(store)
    SupportPromptOnUpdate()
    var showStatusDialog by remember { mutableStateOf(false) }
    var showConnectionDialog by remember { mutableStateOf(false) }

    // Tied to the lifecycle, not just the composition: a plain LaunchedEffect keeps its coroutine
    // running once the activity stops, so this polled the helper over binder and file I/O every 1.5s
    // in the background, for a screen nobody was looking at.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withContext(Dispatchers.IO) { store.prefetchStatus() }
                store.refreshStatus()
                delay(1500)
            }
        }
    }

    val profile = rememberDeviceProfile()
    val modelName = profile.labelRes?.let { stringResource(it) } ?: profile.label

    val shown = previewLook ?: ambient
    val connected = store.isRendererConnectedForUi(status)
    val (light, _) = rememberMainStyle(store, status)
    val activeLight = connected && (previewLook != null || light == MainLight.LIT)
    val statusText = when {
        !profile.hasHiLight -> stringResource(R.string.live_status_unavailable)
        previewLook != null -> stringResource(
            R.string.live_status_testing,
            stringResource(shown.pattern.labelRes),
        )
        !connected -> stringResource(R.string.tile_no_renderer)
        !enabled -> stringResource(R.string.live_status_system)
        status.resting -> stringResource(R.string.tile_resting)
        suppression != null -> stringResource(suppression!!.shortRes)
        light == MainLight.RULES_ONLY -> stringResource(R.string.live_rules_only)
        light == MainLight.AUTO_OFF -> stringResource(R.string.tile_timed_out)
        else -> stringResource(
            R.string.live_status_on,
            stringResource(ambient.pattern.labelRes),
        )
    }

    if (showConnectionDialog) {
        ConnectionSetupDialog(
            store = store,
            onDismiss = { showConnectionDialog = false },
        )
    }

    if (showStatusDialog) {
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HiLightDiscPreview(
                        pattern = if (activeLight) shown.pattern else Pattern.OFF,
                        cfg = shown,
                        active = activeLight,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.app_name))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        modelName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (enabled || previewLook != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    suppression?.let {
                        Text(
                            stringResource(
                                when (it) {
                                    Suppression.QUIET_HOURS -> R.string.live_suppressed_quiet_hours
                                    Suppression.LOW_BATTERY -> R.string.live_suppressed_low_battery
                                    Suppression.POWER_SAVER -> R.string.live_suppressed_power_saver
                                    Suppression.SCREEN_ON -> R.string.live_suppressed_screen_on
                                    Suppression.NOT_FACE_DOWN -> R.string.live_suppressed_not_face_down
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (!profile.hasHiLight) {
                        Text(
                            stringResource(R.string.live_hint_no_array, modelName),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (!connected) {
                        Text(
                            stringResource(R.string.live_hint_no_renderer),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (enabled) {
                        SafetyDetails(store, status)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStatusDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }

    Scaffold(
        snackbarHost = { SwipeableSnackbarHost(snackbar) },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.padding(vertical = 4.dp),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showStatusDialog = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        HiLightDiscPreview(
                            pattern = if (activeLight) shown.pattern else Pattern.OFF,
                            cfg = shown,
                            active = activeLight,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    modelName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (enabled || previewLook != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    val rendererConnected = connected
                    if (rendererConnected) {
                        LivePill(
                            text = stringResource(
                                R.string.main_connected_pill,
                                status.ledCount,
                                stringResource(active.labelRes),
                            ),
                            ok = true,
                            modifier = Modifier.clickable { showConnectionDialog = true },
                        )
                    } else {
                        FilledTonalButton(
                            onClick = { showConnectionDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            ButtonLabel(stringResource(R.string.common_setup))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    val switchLabel = stringResource(R.string.main_switch)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { store.setEnabled(it) },
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .semantics { contentDescription = switchLabel },
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            FloatingBottomNavigation(tab.ordinal, Tab.entries.size) {
                Tab.entries.forEach { item ->
                    FloatingNavigationTab(
                        selected = tab == item,
                        label = stringResource(item.labelRes),
                        icon = item.icon,
                        onClick = {
                            if (tab != item) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            tabIndex = item.ordinal
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    ) { pad ->
        val direction = LocalLayoutDirection.current
        val contentInsets = PaddingValues(
            start = pad.calculateStartPadding(direction),
            top = pad.calculateTopPadding(),
            end = pad.calculateEndPadding(direction),
        )
        val navigationPadding = pad.calculateBottomPadding()
        CompositionLocalProvider(LocalSnackbar provides snackbar, LocalPreviewRun provides previewRun) {
            // AnimatedContent disposes the tab it leaves. Keep each tab's saved UI state (Setup's
            // open sections, scroll position) so coming back finds it as it was (#73).
            val tabStates = rememberSaveableStateHolder()
            // tabs slide in the direction of travel, like the system's pagers
            PredictiveContent(
                page = tab,
                backPage = Tab.AMBIENT,
                onBack = { tabIndex = Tab.AMBIENT.ordinal },
                enabled = !showStatusDialog && !showConnectionDialog,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(320)) { w -> dir * w / 8 } + fadeIn(tween(220)))
                        .togetherWith(
                            slideOutHorizontally(tween(320)) { w -> -dir * w / 8 } + fadeOut(tween(160))
                        )
                },
                modifier = Modifier.padding(contentInsets).consumeWindowInsets(contentInsets).fillMaxSize(),
            ) { current ->
                tabStates.SaveableStateProvider(current.name) {
                    if (current == Tab.APPS) {
                        // Apps scrolls its own keyed lazy list, so long rule sets compose only
                        // what is on screen (finding 10).
                        AppRulesScreen(store, navigationPadding)
                    } else Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        when (current) {
                            Tab.AMBIENT -> AmbientScreen(store)
                            Tab.APPS -> Unit
                            Tab.SETUP -> SetupScreen(store)
                        }
                        Spacer(Modifier.height(navigationPadding + 28.dp))
                    }
                }
            }
        }
    }
}
