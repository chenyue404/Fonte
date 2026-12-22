package app.fonte.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fonte.BuildConfig
import app.fonte.Library
import app.fonte.R
import app.fonte.Text
import app.fonte.UserError
import app.fonte.app
import app.fonte.data.Settings
import app.fonte.ui.Bar
import app.fonte.ui.DONATE_URL
import app.fonte.ui.GroupItem
import app.fonte.ui.IMPORT_TYPES
import app.fonte.ui.ItemRow
import app.fonte.ui.SectionTitle
import app.fonte.ui.SwitchItem
import app.fonte.ui.importFile
import app.fonte.ui.nav.Navigator
import app.fonte.ui.openLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(nav: Navigator) {
    val context = LocalContext.current
    val app = context.app
    val data by app.store.state.collectAsStateWithLifecycle()
    val tokenSet by app.token.isSet.collectAsStateWithLifecycle()
    val tokenRefused by app.token.refused.collectAsStateWithLifecycle()
    val s = data.settings
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var editingToken by rememberSaveable { mutableStateOf(false) }
    fun set(change: (Settings) -> Settings) = app.store.updateSettings(change)

    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = try {
                withContext(Dispatchers.IO) {
                    // A provider can return no stream; that is a failure, not an empty success.
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw UserError(R.string.err_export_open)
                    out.use { it.write(app.library.export().toByteArray()) }
                }
                Text.plural(R.plurals.settings_exported, app.store.apps.size)
            } catch (e: Exception) {
                Library.userText(e, R.string.err_export_failed)
            }
            snackbar.showSnackbar(text)
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { snackbar.showSnackbar(importFile(context, uri, app)) }
    }

    Scaffold(topBar = { Bar(stringResource(R.string.settings_title), onBack = nav::back) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        // The bottom inset goes inside the scroll, so that the last item scrolls clear of the navigation bar.
        val dir = LocalLayoutDirection.current
        Column(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), start = padding.calculateStartPadding(dir), end = padding.calculateEndPadding(dir))
                .verticalScroll(rememberScrollState()).padding(bottom = 32.dp + padding.calculateBottomPadding()),
        ) {
            SectionTitle(stringResource(R.string.home_section_updates))
            val count = if (s.background) 3 else 1
            SwitchItem(0, count, stringResource(R.string.settings_check_background), s.background, { v ->
                set { it.copy(background = v) }
                if (v && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            })
            if (s.background) {
                GroupItem(1, count) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
                        Text(stringResource(R.string.settings_check_every), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        val options = listOf(3, 6, 12, 24)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            options.forEachIndexed { i, hours ->
                                SegmentedButton(
                                    selected = s.intervalHours == hours,
                                    onClick = { set { it.copy(intervalHours = hours) } },
                                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                ) { Text(stringResource(R.string.settings_hours, hours)) }
                            }
                        }
                    }
                }
                GroupItem(2, count) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
                        Text(stringResource(R.string.settings_auto_install), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.settings_auto_install_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        // The two stored flags give the three choices. With Never, the network choice stays for later.
                        val choice = when {
                            !s.autoInstall -> 0
                            s.unmeteredOnly -> 1
                            else -> 2
                        }
                        val labels = listOf(R.string.settings_never, R.string.settings_unmetered, R.string.settings_always)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            labels.forEachIndexed { i, label ->
                                SegmentedButton(
                                    selected = choice == i,
                                    onClick = {
                                        set {
                                            when (i) {
                                                0 -> it.copy(autoInstall = false)
                                                1 -> it.copy(autoInstall = true, unmeteredOnly = true)
                                                else -> it.copy(autoInstall = true, unmeteredOnly = false)
                                            }
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                                    // No check mark: with it, "Unmetered" does not fit in a third of a narrow phone.
                                    icon = {},
                                ) { Text(stringResource(label)) }
                            }
                        }
                    }
                }
            }

            SectionTitle("Security")
            SwitchItem(
                0, 1, "Allow floating windows from other apps", s.allowOverlays,
                { v -> set { it.copy(allowOverlays = v) } },
                subtitle = "Stay visible while Fonte is open. Turn off to hide them, so that they cannot cover the Install and Remove buttons.",
                // The full text: a narrow phone needs three or four lines.
                subtitleLines = 4,
            )

            SectionTitle("GitHub")
            GroupItem(0, 1, onClick = { editingToken = true }) {
                ItemRow(
                    stringResource(R.string.settings_token),
                    when {
                        tokenRefused -> stringResource(R.string.settings_token_refused)
                        tokenSet -> stringResource(R.string.settings_token_set)
                        else -> stringResource(R.string.settings_token_unset)
                    },
                    subtitleColor = if (tokenRefused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionTitle(stringResource(R.string.settings_section_apps))
            GroupItem(0, 2, onClick = { importer.launch(IMPORT_TYPES) }) {
                ItemRow(stringResource(R.string.settings_import), stringResource(R.string.settings_import_sub))
            }
            GroupItem(1, 2, onClick = { exporter.launch("fonte-apps.json") }) {
                ItemRow(stringResource(R.string.settings_export), stringResource(R.string.settings_export_sub))
            }

            SectionTitle(stringResource(R.string.settings_section_about))
            GroupItem(0, 1) {
                ItemRow(stringResource(R.string.settings_about_title, BuildConfig.VERSION_NAME), stringResource(R.string.settings_about_sub))
            }

            SectionTitle(stringResource(R.string.settings_section_support))
            GroupItem(0, 3, onClick = { openLink(context, DONATE_URL) }) {
                ItemRow(stringResource(R.string.settings_donate), "btcpay.priorato.org")
            }
            GroupItem(1, 3, onClick = { openLink(context, "https://x.com/turtlecute33") }) {
                ItemRow("X", "@turtlecute33")
            }
            GroupItem(2, 3, onClick = { openLink(context, "https://primal.net/turtlecute") }) {
                ItemRow("Nostr", "turtlecute@primal.net")
            }
        }
    }

    if (editingToken) TokenSheet(
        isSet = tokenSet,
        onDismiss = { editingToken = false },
        onSave = { value ->
            editingToken = false
            scope.launch {
                val text = try {
                    withContext(Dispatchers.IO) {
                        app.token.set(value)
                        app.notifier.tokenRefused(false)
                    }
                    if (value.isNullOrBlank()) Text.get(R.string.settings_token_removed) else Text.get(R.string.settings_token_saved)
                } catch (e: Exception) {
                    e.message ?: Text.get(R.string.settings_token_save_failed)
                }
                snackbar.showSnackbar(text)
            }
        },
    )
}
