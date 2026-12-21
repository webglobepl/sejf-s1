package pl.webglobe.sejf

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

@Composable
fun AppIconSection(activity: Activity) {
    IosSection(header = stringResource(R.string.app_icon), footer = stringResource(R.string.app_icon_footer)) {
        val icon = remember { AppIcon.current(activity) }
        var pending by remember { mutableStateOf<AppIcon?>(null) }
        pending?.let { choice ->
            IosAlert(
                title = stringResource(R.string.icon_change_title, stringResource(choice.label)),
                message = stringResource(R.string.icon_change_message),
                buttons = listOf(
                    AlertButton(stringResource(R.string.icon_change_confirm)) {
                        pending = null
                        AppIcon.set(activity, choice)
                    },
                    AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { pending = null },
                ),
                onDismiss = { pending = null },
            )
        }
        AppIcon.entries.forEachIndexed { index, option ->
            if (index > 0) IosSeparator(inset = 62.dp)
            IosRow(onClick = { if (option != icon) pending = option }) {
                val bitmap = remember(option) {
                    ContextCompat.getDrawable(activity, option.icon)!!.toBitmap(96, 96).asImageBitmap()
                }
                Image(bitmap, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
                Text(stringResource(option.label), style = Ios.body, color = Ios.colors.label, modifier = Modifier.padding(start = 12.dp).weight(1f))
                if (icon == option) Icon(Icons.Filled.Check, contentDescription = null, tint = Ios.colors.tint, modifier = Modifier.size(20.dp))
            }
        }
    }
}
