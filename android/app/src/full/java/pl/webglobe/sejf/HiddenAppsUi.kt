package pl.webglobe.sejf

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay

class HideFlow {
    var choosing by mutableStateOf(false)
    var explainProfile by mutableStateOf<HiddenApps.App?>(null)
    var toHide by mutableStateOf<HiddenApps.App?>(null)
    var justCreatedProfile = false
    var hidden by mutableStateOf<HiddenApps.App?>(null)
    var restoring by mutableStateOf<HiddenApps.App?>(null)
    var unsupported by mutableStateOf(false)
    var version by mutableStateOf(0)
}

@Composable
fun hideAppButton(flow: HideFlow, dismiss: () -> Unit): AlertButton? =
    AlertButton(stringResource(R.string.source_app)) {
        dismiss()
        flow.choosing = true
    }

@Composable
private fun AppIconImage(app: HiddenApps.App) {
    val bitmap = remember(app.pkg) { app.icon?.asImageBitmap() }
    if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)))
    else Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(Ios.colors.separator))
}

@Composable
fun HideFlowDialogs(flow: HideFlow) {
    val activity = LocalActivity.current!!
    val provision = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    LaunchedEffect(flow.toHide) {
        val app = flow.toHide ?: return@LaunchedEffect
        if (flow.justCreatedProfile) delay(1500)
        flow.justCreatedProfile = false
        flow.toHide = null
        if (HiddenApps.hide(activity, app)) flow.hidden = app else flow.unsupported = true
        flow.version++
    }

    if (flow.choosing) {
        val apps = remember { HiddenApps.candidates(activity) }
        Dialog(onDismissRequest = { flow.choosing = false }) {
            Column(Modifier.width(290.dp).clip(RoundedCornerShape(14.dp)).background(Ios.colors.alert)) {
                Text(
                    stringResource(R.string.hide_app_title),
                    style = Ios.headline,
                    color = Ios.colors.label,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
                HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    apps.forEachIndexed { index, app ->
                        if (index > 0) HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
                        IosRow(onClick = {
                            flow.choosing = false
                            when {
                                HiddenApps.hasProfile(activity) -> flow.toHide = app
                                HiddenApps.canCreateProfile(activity) -> flow.explainProfile = app
                                else -> flow.unsupported = true
                            }
                        }) {
                            AppIconImage(app)
                            Text(app.label, style = Ios.body, color = Ios.colors.label, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
                IosRow(onClick = { flow.choosing = false }) {
                    Text(stringResource(R.string.cancel), style = Ios.headline, color = Ios.colors.tint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    flow.explainProfile?.let { app ->
        IosAlert(
            title = stringResource(R.string.profile_title),
            message = stringResource(R.string.profile_message),
            buttons = listOf(
                AlertButton(stringResource(R.string.profile_confirm)) {
                    flow.explainProfile = null
                    HiddenApps.setPending(activity, app)
                    provision.launch(HiddenApps.provisioningIntent(activity))
                },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { flow.explainProfile = null },
            ),
            onDismiss = { flow.explainProfile = null },
        )
    }

    if (flow.unsupported) {
        IosAlert(
            title = stringResource(R.string.profile_unsupported_title),
            message = stringResource(R.string.profile_unsupported),
            buttons = listOf(AlertButton(stringResource(R.string.ok)) { flow.unsupported = false }),
            onDismiss = { flow.unsupported = false },
        )
    }

    flow.hidden?.let { app ->
        IosAlert(
            title = stringResource(R.string.hidden_title, app.label),
            message = stringResource(if (app.system) R.string.hidden_message_system else R.string.hidden_message),
            buttons = listOf(
                AlertButton(stringResource(if (app.system) R.string.hidden_disable else R.string.hidden_uninstall)) {
                    flow.hidden = null
                    HiddenApps.removeOriginal(activity, app)
                },
                AlertButton(stringResource(R.string.hidden_later), AlertRole.CANCEL) { flow.hidden = null },
            ),
            onDismiss = { flow.hidden = null },
        )
    }

    flow.restoring?.let { app ->
        IosAlert(
            title = stringResource(R.string.restore_title, app.label),
            message = stringResource(R.string.restore_message),
            buttons = listOf(
                AlertButton(stringResource(R.string.restore_confirm)) {
                    flow.restoring = null
                    HiddenApps.restore(activity, app)
                    flow.version++
                },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { flow.restoring = null },
            ),
            onDismiss = { flow.restoring = null },
        )
    }
}

@Composable
fun HiddenAppsSection(flow: HideFlow, enabled: Boolean) {
    val activity = LocalActivity.current!!
    val apps = remember(flow.version) { HiddenApps.list(activity) }
    LaunchedEffect(Unit) {
        HiddenApps.hideAll(activity)
        val pending = HiddenApps.pending(activity)
        if (pending != null && HiddenApps.hasProfile(activity)) {
            HiddenApps.setPending(activity, null)
            flow.justCreatedProfile = true
            flow.toHide = pending
        }
    }
    if (apps.isEmpty()) return
    IosSection(header = stringResource(R.string.hidden_header, apps.size), footer = stringResource(R.string.hidden_footer)) {
        apps.forEachIndexed { index, app ->
            if (index > 0) IosSeparator(inset = 58.dp)
            IosRow(onClick = { HiddenApps.open(activity, app) }, enabled = enabled) {
                AppIconImage(app)
                Text(app.label, style = Ios.body, color = Ios.colors.label, modifier = Modifier.padding(start = 12.dp))
                Spacer(Modifier.weight(1f))
                IosTextButton(stringResource(R.string.restore_short), enabled = enabled) { flow.restoring = app }
            }
        }
    }
}
