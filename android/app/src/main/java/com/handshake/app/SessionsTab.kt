package com.handshake.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val sessionDateFormat = SimpleDateFormat("d MMMM, HH:mm", Locale("ru"))

@Composable
fun SessionsTab(onOpenChat: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HsCard(padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .border(1.dp, HsStroke, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = HsText, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Сеансы", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = HsText)
                    Text(
                        "каждое рукопожатие сохраняется как встреча",
                        color = HsDim,
                        fontSize = 10.sp,
                    )
                }
            }
        }

        if (Store.sessions.isEmpty()) {
            HsCard {
                EmptyState(
                    Icons.Outlined.History,
                    "Сеансов пока нет",
                    "Тряхните телефонами с другом — появится первый общий сеанс",
                )
            }
        } else {
            Store.sessions.forEach { session ->
                HsCard(padding = 15.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(session.friend?.displayName ?: "Друг", 46.dp, session.friend?.premium == true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                session.friend?.displayName ?: "Друг",
                                color = HsText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            )
                            Text(
                                sessionDateFormat.format(Date(session.createdAt)),
                                color = HsDim,
                                fontSize = 10.sp,
                            )
                            Spacer(Modifier.height(7.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Pill("${session.matchPercent}%", HsDim)
                                Pill("+${session.points}", HsDim)
                                Pill("серия ${session.streak}", HsDim)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            HsGhostButton("Чат", icon = Icons.Outlined.ChatBubbleOutline) { onOpenChat(session.friendshipId) }
                        }
                        Box(Modifier.weight(1f)) {
                            HsGhostButton("Позвонить", icon = Icons.Outlined.Phone) {
                                CallManager.startCall(
                                    session.friendshipId,
                                    session.friend?.displayName ?: "Друг",
                                )
                                Store.flash("Звоним…")
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun BackRow(title: String, onBack: () -> Unit, right: (@Composable () -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(44.dp)
                .height(48.dp)
                .clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Назад",
                tint = HsText,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = HsText,
            letterSpacing = 0.6.sp,
            modifier = Modifier.weight(1f),
        )
        right?.invoke()
    }
}
