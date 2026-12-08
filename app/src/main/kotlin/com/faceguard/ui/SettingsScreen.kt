package com.faceguard.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.faceguard.Check
import com.faceguard.FaceEngine
import com.faceguard.Faces
import com.faceguard.Prefs
import com.faceguard.R
import com.faceguard.Targets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

private enum class Dlg { Code, Apps, Pick, Interval, Sensitivity, Clear }

private fun hasCamera(c: Context) = c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun guardOn(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    ?.contains("${c.packageName}/") == true

private fun unrestricted(c: Context) = (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

private fun loadBitmap(c: Context, u: Uri): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, info, _ ->
    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // ML Kit needs a CPU-readable ARGB_8888 bitmap
    d.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 1600))
}

/** Phone makers hide the auto-start switch in their own app; try the known pages, else open the app's info page. */
private fun openAutostart(c: Context) {
    val pages = listOf(
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.battery" to "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity",
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
    )
    for ((pkg, cls) in pages) {
        try {
            c.startActivity(Intent().setComponent(ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
            // not this phone maker, or the page is not open to us: try the next
        }
    }
    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var faces by remember { mutableIntStateOf(0) }
    var cam by remember { mutableStateOf(false) }
    var guard by remember { mutableStateOf(false) }
    var noLimits by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf(Prefs.code(ctx)) }
    var interval by remember { mutableLongStateOf(Prefs.intervalMs(ctx)) }
    var threshold by remember { mutableStateOf(Prefs.threshold(ctx)) }
    var cover by remember { mutableStateOf(Prefs.cover(ctx)) }
    var hideCalc by remember { mutableStateOf(Prefs.hideCalculator(ctx)) }
    var pausedUntil by remember { mutableLongStateOf(Prefs.pausedUntil(ctx)) }
    var disabled by remember { mutableStateOf(Prefs.disabled(ctx)) }
    var custom by remember { mutableStateOf(Prefs.custom(ctx)) }
    var dialog by remember { mutableStateOf<Dlg?>(null) }

    // Coming back from the system's Accessibility, battery or camera pages: re-read what they may have changed.
    LifecycleResumeEffect(Unit) {
        faces = Faces.all(ctx).size
        cam = hasCamera(ctx)
        guard = guardOn(ctx)
        noLimits = unrestricted(ctx)
        pausedUntil = Prefs.pausedUntil(ctx)
        onPauseOrDispose {}
    }

    fun say(text: String) { scope.launch { snack.showSnackbar(text) } }

    /** Each photo must show exactly one face, so an adult can never be registered by accident. */
    fun enroll(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val added = withContext(Dispatchers.Default) {
                var n = 0
                for (u in uris) {
                    val found = try { FaceEngine.embedAll(ctx, loadBitmap(ctx, u)) } catch (e: Exception) { emptyList() }
                    if (found.size == 1) { Faces.add(ctx, found[0]); n++ }
                }
                n
            }
            faces = Faces.all(ctx).size
            snack.showSnackbar(ctx.getString(R.string.added, added, uris.size))
        }
    }

    val camUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(ctx.cacheDir, "enroll.jpg")) }
    // The system camera app takes the photo; our CAMERA permission is only for the guard itself.
    val takePic = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) enroll(listOf(camUri)) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { enroll(it) }
    val askCam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { cam = it }
    // The permission dialog is not routed through startActivityForResult, so tell MainActivity it is not a Home press.
    fun askCamera() { (ctx as? com.faceguard.MainActivity)?.opening = true; askCam.launch(Manifest.permission.CAMERA) }
    fun withCamera(action: () -> Unit) = if (cam) action() else askCamera()

    val paused = pausedUntil > System.currentTimeMillis()
    val untilText = DateFormat.getTimeFormat(ctx).format(Date(pausedUntil))
    val intervalLabel = when (interval) {
        30_000L -> stringResource(R.string.interval_30)
        60_000L -> stringResource(R.string.interval_60)
        120_000L -> stringResource(R.string.interval_120)
        else -> stringResource(R.string.interval_15)
    }
    val sensLabel = when {
        threshold < 0.55f -> stringResource(R.string.sens_more)
        threshold > 0.65f -> stringResource(R.string.sens_less)
        else -> stringResource(R.string.sens_balanced)
    }
    val onApps = Targets.GROUPS.count { it.id !in disabled } + custom.size

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_name), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                scrollBehavior = scroll,
            )
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            StatusCard(guard, paused, untilText) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

            Section(stringResource(R.string.sec_face)) {
                Item(Icons.Default.Face, stringResource(R.string.photos_title), stringResource(R.string.photos_desc, faces))
                Item(Icons.Default.Add, stringResource(R.string.take_title), stringResource(R.string.take_desc)) { withCamera { takePic.launch(camUri) } }
                Item(Icons.AutoMirrored.Filled.List, stringResource(R.string.gallery_title), stringResource(R.string.gallery_desc)) {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Item(Icons.Default.PlayArrow, stringResource(R.string.test_title), stringResource(R.string.test_desc)) {
                    withCamera {
                        Check.start(ctx, true) { score, match ->
                            val verdict = ctx.getString(if (match) R.string.test_match else R.string.test_none)
                            say(ctx.getString(R.string.test_result, score, verdict))
                        }
                    }
                }
                if (faces > 0) {
                    Item(
                        Icons.Default.Delete, stringResource(R.string.remove_title), stringResource(R.string.remove_desc),
                        iconBg = MaterialTheme.colorScheme.errorContainer, iconTint = MaterialTheme.colorScheme.onErrorContainer,
                    ) { dialog = Dlg.Clear }
                }
            }

            Section(stringResource(R.string.sec_protect)) {
                Item(Icons.Default.CheckCircle, stringResource(R.string.apps_title), stringResource(R.string.apps_desc, onApps, Targets.GROUPS.size + custom.size)) { dialog = Dlg.Apps }
                Item(Icons.Default.Refresh, stringResource(R.string.interval_title), stringResource(R.string.interval_desc, intervalLabel)) { dialog = Dlg.Interval }
                Item(Icons.Default.Settings, stringResource(R.string.sens_title), sensLabel) { dialog = Dlg.Sensitivity }
                Item(
                    Icons.Default.Check, stringResource(R.string.cover_title), stringResource(R.string.cover_desc),
                    trailing = { Switch(checked = cover, onCheckedChange = { cover = it; Prefs.setCover(ctx, it) }) },
                    onClick = { cover = !cover; Prefs.setCover(ctx, cover) },
                )
                Item(
                    Icons.Default.Warning,
                    stringResource(R.string.pause_title),
                    if (paused) stringResource(R.string.pause_on_desc, untilText) else stringResource(R.string.pause_off_desc),
                    trailing = {
                        Switch(checked = paused, onCheckedChange = {
                            pausedUntil = if (it) System.currentTimeMillis() + 3_600_000L else 0L
                            Prefs.setPausedUntil(ctx, pausedUntil)
                        })
                    },
                    onClick = {
                        pausedUntil = if (paused) 0L else System.currentTimeMillis() + 3_600_000L
                        Prefs.setPausedUntil(ctx, pausedUntil)
                    },
                )
            }

            Section(stringResource(R.string.sec_run)) {
                val askBattery = {
                    if (!noLimits) ctx.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
                    )
                }
                Item(
                    Icons.Default.CheckCircle, stringResource(R.string.battery_title),
                    stringResource(if (noLimits) R.string.battery_on_desc else R.string.battery_off_desc),
                    trailing = { Switch(checked = noLimits, onCheckedChange = { askBattery() }) },
                    onClick = askBattery,
                )
                Item(Icons.Default.Settings, stringResource(R.string.autostart_title), stringResource(R.string.autostart_desc)) { openAutostart(ctx) }
                Item(Icons.Default.Refresh, stringResource(R.string.reboot_title), stringResource(R.string.reboot_desc))
            }

            Section(stringResource(R.string.sec_access)) {
                Item(Icons.Default.Lock, stringResource(R.string.code_title), stringResource(R.string.code_desc, code)) { dialog = Dlg.Code }
                Item(
                    Icons.Default.Lock, stringResource(R.string.recents_title), stringResource(R.string.recents_desc),
                    trailing = { Switch(checked = hideCalc, onCheckedChange = { hideCalc = it; Prefs.setHideCalculator(ctx, it) }) },
                    onClick = { hideCalc = !hideCalc; Prefs.setHideCalculator(ctx, hideCalc) },
                )
                Item(
                    Icons.Default.Face, stringResource(R.string.camera_title), null,
                    trailing = {
                        if (cam) Text(stringResource(R.string.camera_allowed), color = MaterialTheme.colorScheme.primary)
                        else TextButton(onClick = { askCamera() }) { Text(stringResource(R.string.camera_allow)) }
                    },
                )
            }

            Section(stringResource(R.string.sec_about)) {
                Item(Icons.Default.Info, stringResource(R.string.about_title), stringResource(R.string.disclosure))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    when (dialog) {
        Dlg.Code -> CodeDialog(code, onDismiss = { dialog = null }) {
            Prefs.setCode(ctx, it); code = it; dialog = null
            say(ctx.getString(R.string.code_saved))
        }
        Dlg.Apps -> AppsDialog(disabled, custom.size, onToggle = { id, on ->
            Prefs.setGuarded(ctx, id, on)
            disabled = Prefs.disabled(ctx)
        }, onMore = { dialog = Dlg.Pick }, onDismiss = { dialog = null })
        Dlg.Pick -> PickAppsDialog(custom, onToggle = { pkg, on ->
            Prefs.setCustom(ctx, pkg, on)
            custom = Prefs.custom(ctx)
        }, onDismiss = { dialog = Dlg.Apps })
        Dlg.Interval -> ChoiceDialog(
            stringResource(R.string.interval_dlg_title),
            listOf(
                stringResource(R.string.interval_15) to 15_000L,
                stringResource(R.string.interval_30) to 30_000L,
                stringResource(R.string.interval_60) to 60_000L,
                stringResource(R.string.interval_120) to 120_000L,
            ),
            interval, { interval = it; Prefs.setIntervalMs(ctx, it); dialog = null }, { dialog = null },
        )
        Dlg.Sensitivity -> ChoiceDialog(
            stringResource(R.string.sens_dlg_title),
            listOf(
                stringResource(R.string.sens_more) to 0.5f,
                stringResource(R.string.sens_balanced) to 0.6f,
                stringResource(R.string.sens_less) to 0.7f,
            ),
            threshold, { threshold = it; Prefs.setThreshold(ctx, it); dialog = null }, { dialog = null },
        )
        Dlg.Clear -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.remove_dlg_title)) },
            text = { Text(stringResource(R.string.remove_dlg_body)) },
            confirmButton = {
                TextButton(onClick = {
                    Faces.clear(ctx); faces = 0; dialog = null
                    say(ctx.getString(R.string.faces_removed))
                }) { Text(stringResource(R.string.remove_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
        )
        null -> Unit
    }
}

@Composable
private fun StatusCard(guard: Boolean, paused: Boolean, until: String, onTurnOn: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg, accent) = when {
        !guard -> Triple(cs.errorContainer, cs.onErrorContainer, cs.error)
        paused -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, cs.secondary)
        else -> Triple(cs.primaryContainer, cs.onPrimaryContainer, cs.primary)
    }
    val title = stringResource(if (!guard) R.string.hero_off_title else if (paused) R.string.hero_paused_title else R.string.hero_on_title)
    val body = when {
        !guard -> stringResource(R.string.hero_off_desc)
        paused -> stringResource(R.string.hero_paused_desc, until)
        else -> stringResource(R.string.hero_on_desc)
    }
    Surface(shape = RoundedCornerShape(32.dp), color = bg, contentColor = fg) {
        Column(Modifier.fillMaxWidth().padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                    Icon(if (guard && !paused) Icons.Default.Check else Icons.Default.Warning, null, tint = Color.White)
                }
                Spacer(Modifier.width(16.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge)
            if (!guard) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onTurnOn) { Text(stringResource(R.string.turn_on)) }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

/** One list row in a section card: a round tinted icon, a title, optional detail, and an optional trailing control. */
@Composable
private fun Item(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconBg: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null, // last, so a trailing lambda at a call site is the click action
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (subtitle != null) { { Text(subtitle) } } else null,
        leadingContent = {
            Box(Modifier.size(40.dp).clip(CircleShape).background(iconBg), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

@Composable
private fun CodeDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val ok = Prefs.validCode(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.code_dlg_title)) },
        text = {
            Column {
                Text(stringResource(R.string.code_dlg_help), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> if (v.length <= 8 && v.all { it in '0'..'9' }) text = v },
                    label = { Text(stringResource(R.string.code_dlg_field)) },
                    singleLine = true,
                    isError = !ok,
                    supportingText = if (!ok) { { Text(stringResource(R.string.code_dlg_error)) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = ok) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AppsDialog(disabled: Set<String>, customCount: Int, onToggle: (String, Boolean) -> Unit, onMore: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.apps_dlg_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Targets.GROUPS.forEach { g ->
                    val on = g.id !in disabled
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(g.id, !on) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Text(g.name)
                    }
                }
                Row(Modifier.fillMaxWidth().clickable(onClick = onMore).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.apps_more))
                        Text(stringResource(R.string.apps_more_desc, customCount), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Any installed app with a launcher icon, so the parent can guard apps the predefined list misses. */
@Composable
private fun PickAppsDialog(custom: Set<String>, onToggle: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        val known = Targets.GROUPS.flatMap { it.packages }.toSet() + ctx.packageName
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first !in known }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.apps_pick_title)) },
        text = {
            LazyColumn {
                items(apps, key = { it.first }) { (pkg, label) ->
                    val on = pkg in custom
                    Row(Modifier.fillMaxWidth().clickable { onToggle(pkg, !on) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<Pair<String, T>>, selected: T, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(value) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
