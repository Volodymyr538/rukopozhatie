package com.handshake.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val HsBg = Color(0xFF0B0B12)
val HsCard = Color(0xFF15151F)
val HsCard2 = Color(0xFF1D1D2B)
val HsViolet = Color(0xFF7C5CFF)
val HsCyan = Color(0xFF22D3EE)
val HsRose = Color(0xFFFF5C8A)
val HsGold = Color(0xFFFFC857)
val HsGreen = Color(0xFF4ADE80)
val HsText = Color(0xFFF3F2FA)
val HsDim = Color(0xFF9A9AB0)
val HsStroke = Color(0x14FFFFFF)

private val scheme = darkColorScheme(
    primary = HsViolet,
    onPrimary = Color.White,
    primaryContainer = HsViolet,
    secondary = HsCyan,
    tertiary = HsRose,
    background = HsBg,
    onBackground = HsText,
    surface = HsCard,
    onSurface = HsText,
    surfaceVariant = HsCard2,
    onSurfaceVariant = HsDim,
    outline = Color(0x33FFFFFF),
    error = HsRose,
)

@Composable
fun HandshakeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
