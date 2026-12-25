package app.moebelapp

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Nacht = Color(0xFF17202B)
val Zollstock = Color(0xFFF5C518)
private val Papier = Color(0xFFF4F6F8)

private val Hell = lightColorScheme(
    primary = Nacht, onPrimary = Papier, primaryContainer = Zollstock, onPrimaryContainer = Nacht,
    secondary = Color(0xFF46566A), onSecondary = Color.White, secondaryContainer = Color(0xFFFBE9A6), onSecondaryContainer = Nacht,
    background = Papier, onBackground = Nacht, surface = Papier, onSurface = Nacht,
    surfaceVariant = Color(0xFFE3E8ED), onSurfaceVariant = Color(0xFF4A5767),
    surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFEAEEF2), surfaceContainerHigh = Color(0xFFE5EAEF), surfaceContainerHighest = Color(0xFFDFE5EB),
    outline = Color(0xFF768394), outlineVariant = Color(0xFFCBD3DB),
)
private val Dunkel = darkColorScheme(
    primary = Zollstock, onPrimary = Nacht, primaryContainer = Zollstock, onPrimaryContainer = Nacht,
    secondary = Color(0xFFB9C5D2), onSecondary = Nacht, secondaryContainer = Color(0xFF4D4520), onSecondaryContainer = Color(0xFFFBE9A6),
    background = Color(0xFF10161E), onBackground = Papier, surface = Color(0xFF10161E), onSurface = Papier,
    surfaceVariant = Color(0xFF2A3645), onSurfaceVariant = Color(0xFFBCC7D3),
    surfaceContainerLow = Nacht, surfaceContainer = Color(0xFF1C2633), surfaceContainerHigh = Color(0xFF233040), surfaceContainerHighest = Color(0xFF2A3849),
    outline = Color(0xFF8896A6), outlineVariant = Color(0xFF36444F),
)

@Composable
fun Gestaltung(inhalt: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dunkel else Hell, content = inhalt)
