package com.handshake.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Monochrome palette: only black, white and neutral greys.
val HsBg = Color(0xFF000000)
val HsCard = Color(0xFF0A0A0A)
val HsCard2 = Color(0xFF141414)
val HsViolet = Color(0xFFFFFFFF) // accent
val HsCyan = Color(0xFFCFCFCF)
val HsRose = Color(0xFF9E9E9E)
val HsGold = Color(0xFFFFFFFF)
val HsGreen = Color(0xFFFFFFFF)
val HsText = Color(0xFFFFFFFF)
val HsDim = Color(0xFF8C8C8C)
val HsStroke = Color(0x24FFFFFF)
val HsOnAccent = Color(0xFF000000)

private val scheme = darkColorScheme(
    primary = HsText,
    onPrimary = HsOnAccent,
    primaryContainer = HsCard2,
    onPrimaryContainer = HsText,
    secondary = HsCyan,
    tertiary = HsDim,
    background = HsBg,
    onBackground = HsText,
    surface = HsCard,
    onSurface = HsText,
    surfaceVariant = HsCard2,
    onSurfaceVariant = HsDim,
    outline = Color(0x40FFFFFF),
    error = HsText,
    onError = HsBg,
)

@Composable
fun HandshakeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
