package pl.webglobe.sejf

import android.app.Activity
import androidx.compose.runtime.Composable

object HiddenApps {
    fun wipeProfile(activity: Activity) = Unit
}

class HideFlow

@Composable
fun HideFlowDialogs(flow: HideFlow) = Unit

@Composable
fun hideAppButton(flow: HideFlow, dismiss: () -> Unit): AlertButton? = null

@Composable
fun HiddenAppsSection(flow: HideFlow, enabled: Boolean) = Unit

@Composable
fun AppIconSection(activity: Activity) = Unit
