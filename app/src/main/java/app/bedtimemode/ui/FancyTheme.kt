package app.bedtimemode.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fancy look colours: graphite background plus one accent colour the user picks. */
internal object F {
    val bg = Color(0xFF101112)
    val surface = Color(0xFF1B1C1E)
    val raised = Color(0xFF26282B)
    val track = Color(0xFF2C2E31)
    val text = Color(0xFFEDEDED)
    val muted = Color(0xFFA8A8A8)
    val accent: Color @Composable get() = LocalAccent.current.color
    val onAccent: Color @Composable get() = LocalAccent.current.on
    val accentDim: Color @Composable get() = LocalAccent.current.dim
    val error = Color(0xFFFF8A80)
}

/** Accent colours the user can pick for the Fancy look. First one is the default. */
data class Accent(val id: String, val name: String, val color: Color, val on: Color, val dim: Color, val onDim: Color)

val Accents = listOf(
    Accent("blue", "Blue", Color(0xFFAAC7FF), Color(0xFF0A305F), Color(0xFF1F3557), Color(0xFFD6E3FF)),
    Accent("amber", "Amber", Color(0xFFF5B94A), Color(0xFF1A1300), Color(0xFF3A2E12), Color(0xFFFFE2A8)),
    Accent("coral", "Coral", Color(0xFFFF8A5B), Color(0xFF2A0E00), Color(0xFF4A2414), Color(0xFFFFDBCC)),
    Accent("rose", "Rose", Color(0xFFF4A7C8), Color(0xFF3A0A22), Color(0xFF4A2235), Color(0xFFFFD9E6)),
    Accent("green", "Green", Color(0xFF8BD88E), Color(0xFF00390F), Color(0xFF1E3A22), Color(0xFFC8F5C9)),
    Accent("teal", "Teal", Color(0xFF5ED6C8), Color(0xFF00332E), Color(0xFF173A36), Color(0xFFB9F3EB)),
    Accent("lime", "Lime", Color(0xFFC9E07A), Color(0xFF2A3300), Color(0xFF343D14), Color(0xFFE6F5B8)),
    Accent("silver", "Silver", Color(0xFFD4D4D4), Color(0xFF1E1E1E), Color(0xFF333436), Color(0xFFF0F0F0)),
)

fun accentById(id: String?): Accent = Accents.firstOrNull { it.id == id } ?: Accents.first()

internal val LocalAccent = staticCompositionLocalOf { Accents.first() }

@Composable
fun FancyTheme(accentId: String?, content: @Composable () -> Unit) {
    val a = accentById(accentId)
    val scheme = darkColorScheme(
        primary = a.color, onPrimary = a.on,
        primaryContainer = a.dim, onPrimaryContainer = a.onDim,
        secondary = a.color, onSecondary = a.on,
        secondaryContainer = a.dim, onSecondaryContainer = a.onDim,
        tertiary = a.color, onTertiary = a.on,
        tertiaryContainer = a.dim, onTertiaryContainer = a.onDim,
        background = F.bg, onBackground = F.text,
        surface = F.bg, onSurface = F.text,
        surfaceVariant = F.raised, onSurfaceVariant = F.muted,
        surfaceContainerLowest = F.bg, surfaceContainerLow = F.surface, surfaceContainer = F.surface,
        surfaceContainerHigh = F.surface, surfaceContainerHighest = F.surface,
        outline = Color(0xFF55575B), outlineVariant = F.track,
        error = F.error,
    )
    CompositionLocalProvider(LocalAccent provides a) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}


/** Round colour swatches for Settings → Look. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccentPicker(selected: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (a in Accents) {
            val on = a.id == selected
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (on) F.text else Color.Transparent)
                        .padding(if (on) 3.dp else 0.dp)
                        .clip(CircleShape).background(F.bg).padding(if (on) 3.dp else 0.dp)
                        .clip(CircleShape).background(a.color)
                        .clickable(onClickLabel = a.name) { onPick(a.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = a.on, modifier = Modifier.size(22.dp))
                }
                Text(a.name, fontSize = 12.sp, color = if (on) F.text else F.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
