package pl.webglobe.sejf

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Immutable
data class IosColors(
    val grouped: Color,
    val cell: Color,
    val background: Color,
    val label: Color,
    val secondary: Color,
    val separator: Color,
    val tint: Color,
    val red: Color,
    val alert: Color,
)

private val LightIos = IosColors(
    grouped = Color(0xFFF2F2F7),
    cell = Color.White,
    background = Color.White,
    label = Color.Black,
    secondary = Color(0x993C3C43),
    separator = Color(0x4A3C3C43),
    tint = Color(0xFF30B0C7),
    red = Color(0xFFFF3B30),
    alert = Color(0xFFF2F2F2),
)

private val DarkIos = IosColors(
    grouped = Color.Black,
    cell = Color(0xFF1C1C1E),
    background = Color.Black,
    label = Color.White,
    secondary = Color(0x99EBEBF5),
    separator = Color(0xA6545458),
    tint = Color(0xFF40C8E0),
    red = Color(0xFFFF453A),
    alert = Color(0xFF2C2C2E),
)

val LocalIos = staticCompositionLocalOf { LightIos }

object Ios {
    val colors: IosColors @Composable get() = LocalIos.current
    val body = TextStyle(fontSize = 17.sp, lineHeight = 22.sp)
    val headline = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val footnote = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val callout = TextStyle(fontSize = 16.sp, lineHeight = 21.sp)
    val largeTitle = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold)
    val title2 = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun IosTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkIos else LightIos
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.tint,
            onPrimary = Color.Black,
            background = colors.background,
            surface = colors.background,
            onSurface = colors.label,
            onSurfaceVariant = colors.secondary,
            surfaceContainer = colors.cell,
            error = colors.red,
        )
    } else {
        lightColorScheme(
            primary = colors.tint,
            onPrimary = Color.White,
            background = colors.background,
            surface = colors.background,
            onSurface = colors.label,
            onSurfaceVariant = colors.secondary,
            surfaceContainer = colors.cell,
            error = colors.red,
        )
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalIos provides colors, LocalContentColor provides colors.label, content = content)
    }
}

@Composable
fun IosSection(
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (header != null) {
            Text(
                header.uppercase(),
                style = Ios.footnote,
                color = Ios.colors.secondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 7.dp),
            )
        } else {
            Spacer(Modifier.height(22.dp))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Ios.colors.cell),
            content = content,
        )
        if (footer != null) {
            Text(
                footer,
                style = Ios.footnote,
                color = Ios.colors.secondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
            )
        }
    }
}

@Composable
fun IosSeparator(inset: Dp = 16.dp) {
    HorizontalDivider(Modifier.padding(start = inset), thickness = 0.5.dp, color = Ios.colors.separator)
}

@Composable
fun IosRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun IosLabel(text: String, icon: ImageVector, color: Color, iconColor: Color = color, enabled: Boolean = true) {
    val alpha = if (enabled) 1f else 0.35f
    Icon(icon, contentDescription = null, tint = iconColor.copy(alpha = iconColor.alpha * alpha), modifier = Modifier.size(22.dp))
    Text(text, style = Ios.body, color = color.copy(alpha = color.alpha * alpha))
}

enum class AlertRole { DEFAULT, CANCEL, DESTRUCTIVE }

class AlertButton(val label: String, val role: AlertRole = AlertRole.DEFAULT, val action: () -> Unit)

@Composable
fun IosAlert(title: String, message: String?, buttons: List<AlertButton>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.filterTouchesWhenObscured = true
            onDispose {}
        }
        Column(
            Modifier
                .width(270.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Ios.colors.alert),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 19.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, style = Ios.headline, color = Ios.colors.label, textAlign = TextAlign.Center)
                if (message != null) {
                    Text(message, style = Ios.footnote, color = Ios.colors.label, textAlign = TextAlign.Center)
                }
            }
            val ordered = if (buttons.size == 2) buttons.sortedBy { it.role != AlertRole.CANCEL } else {
                buttons.sortedBy { it.role == AlertRole.CANCEL }
            }
            HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
            if (ordered.size == 2) {
                Row(Modifier.fillMaxWidth().height(44.dp)) {
                    AlertAction(ordered[0], Modifier.weight(1f))
                    Box(Modifier.width(0.5.dp).height(44.dp).background(Ios.colors.separator))
                    AlertAction(ordered[1], Modifier.weight(1f))
                }
            } else {
                ordered.forEachIndexed { index, button ->
                    if (index > 0) HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
                    AlertAction(button, Modifier.fillMaxWidth().height(44.dp))
                }
            }
        }
    }
}

@Composable
private fun AlertAction(button: AlertButton, modifier: Modifier) {
    Box(modifier.clickable(onClick = button.action), contentAlignment = Alignment.Center) {
        Text(
            button.label,
            style = if (button.role == AlertRole.CANCEL) Ios.headline else Ios.body,
            color = if (button.role == AlertRole.DESTRUCTIVE) Ios.colors.red else Ios.colors.tint,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
