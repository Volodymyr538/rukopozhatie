package com.handshake.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HsBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(HsBg)) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 32.dp.toPx()
            val line = Color(0x08FFFFFF)
            var x = 0f
            while (x <= size.width) {
                drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
        }
        content()
    }
}

@Composable
fun HsCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(HsCard)
            .border(1.dp, HsStroke, RoundedCornerShape(18.dp))
            .padding(padding),
        content = content,
    )
}

@Composable
fun HsButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val active = enabled && !loading
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) HsText else HsCard2)
            .border(
                1.dp,
                if (active) Color.Transparent else HsStroke,
                RoundedCornerShape(14.dp),
            )
            .clickable(enabled = active) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                Text("…", color = if (active) HsOnAccent else HsDim, fontSize = 16.sp)
            } else {
                if (icon != null) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (active) HsOnAccent else HsDim,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text,
                    color = if (active) HsOnAccent else HsDim,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    letterSpacing = 0.2.sp,
                )
            }
        }
    }
}

@Composable
fun HsGhostButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tint: Color = HsText,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, HsStroke, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) tint else HsDim,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text,
                color = if (enabled) tint else HsDim,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

@Composable
fun HsIconButton(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    filled: Boolean = false,
    tint: Color = HsText,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) HsText else Color.Transparent)
            .border(1.dp, if (filled) Color.Transparent else HsStroke, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (filled) HsOnAccent else tint,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

private fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return "—"
    return if (words.size == 1) {
        words[0].take(2).uppercase()
    } else {
        (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

@Composable
fun Avatar(name: String, size: Dp = 52.dp, premium: Boolean = false, online: Boolean = false) {
    val initials = initialsOf(name)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(HsCard2)
                .border(1.dp, if (premium) HsText else HsStroke, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initials,
                color = HsText,
                fontSize = (size.value * 0.29f).sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
            )
        }
        if (online) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.24f)
                    .clip(CircleShape)
                    .background(HsText)
                    .border(2.dp, HsBg, CircleShape),
            )
        }
    }
}

@Composable
fun FriendshipRing(
    percent: Float,
    size: Dp = 84.dp,
    stroke: Dp = 8.dp,
    color: Color = HsText,
    content: @Composable () -> Unit = {},
) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val inset = sw / 2f
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(
                color = Color(0x1FFFFFFF),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(sw, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * percent.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(sw, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

@Composable
fun Pill(text: String, color: Color = HsText, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.06f))
            .border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(text, color = HsText, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
    }
}

@Composable
fun PointsBadge(points: Int, modifier: Modifier = Modifier, strong: Boolean = false) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (strong) HsText else HsCard2)
            .border(1.dp, if (strong) Color.Transparent else HsStroke, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Star,
            contentDescription = null,
            tint = if (strong) HsOnAccent else HsText,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            "$points",
            color = if (strong) HsOnAccent else HsText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = HsDim,
            letterSpacing = 1.6.sp,
        )
        action?.invoke()
    }
}

@Composable
fun StatCell(value: String, label: String, color: Color = HsText, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(label, color = HsDim, fontSize = 10.sp, textAlign = TextAlign.Center, letterSpacing = 0.4.sp)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .border(1.dp, HsStroke, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = HsDim, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = HsText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, color = HsDim, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun HsField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = HsText,
        unfocusedTextColor = HsText,
        focusedBorderColor = HsText,
        unfocusedBorderColor = Color(0x2EFFFFFF),
        cursorColor = HsText,
        focusedContainerColor = HsCard2,
        unfocusedContainerColor = HsCard2,
        focusedPlaceholderColor = HsDim,
        unfocusedPlaceholderColor = HsDim,
    )
    if (singleLine) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth(),
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(13.dp),
            colors = colors,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth(),
            placeholder = { Text(placeholder, fontSize = 13.sp) },
            minLines = minLines,
            shape = RoundedCornerShape(13.dp),
            colors = colors,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        )
    }
}

@Composable
fun RadioDot(selected: Boolean) {
    Box(
        Modifier
            .size(16.dp)
            .clip(CircleShape)
            .border(1.dp, if (selected) HsText else HsDim, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(HsText))
        }
    }
}

@Composable
fun CheckBox(checked: Boolean) {
    Box(
        Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) HsText else Color.Transparent)
            .border(1.dp, if (checked) Color.Transparent else HsDim, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                tint = HsOnAccent,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

fun giftGlyph(id: String): ImageVector = when (id) {
    "rose" -> Icons.Outlined.LocalFlorist
    "heart" -> Icons.Outlined.FavoriteBorder
    "bear" -> Icons.Outlined.Pets
    "star" -> Icons.Outlined.Star
    "crown" -> Icons.Outlined.WorkspacePremium
    "crystal" -> Icons.Outlined.Diamond
    "comet" -> Icons.Outlined.RocketLaunch
    "phoenix" -> Icons.Outlined.LocalFireDepartment
    else -> Icons.Outlined.CardGiftcard
}

fun amuletGlyph(id: String): ImageVector = when (id) {
    "horseshoe" -> Icons.Outlined.AutoAwesome
    "dice" -> Icons.Outlined.Casino
    "owl" -> Icons.Outlined.Visibility
    "mask" -> Icons.Outlined.TheaterComedy
    else -> Icons.Outlined.Shield
}

fun vibeGlyph(key: String): ImageVector = when (key) {
    "tender" -> Icons.Outlined.FavoriteBorder
    "friendly" -> Icons.Outlined.AutoAwesome
    "calm" -> Icons.Outlined.Spa
    "tense" -> Icons.Outlined.Bolt
    "toxic" -> Icons.Outlined.Warning
    else -> Icons.Outlined.RemoveCircleOutline
}

@Composable
fun GiftGlyph(id: String, size: Dp = 26.dp, tint: Color = HsText) {
    Icon(giftGlyph(id), contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

@Composable
fun AmuletGlyph(id: String, size: Dp = 26.dp, tint: Color = HsText) {
    Icon(amuletGlyph(id), contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

@Composable
fun DividerLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0x1AFFFFFF)),
    )
}
