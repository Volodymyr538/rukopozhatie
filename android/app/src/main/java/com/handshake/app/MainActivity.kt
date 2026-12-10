package com.handshake.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        CallManager.init(applicationContext)
        setContent {
            HandshakeTheme {
                AppRoot()
            }
        }
    }
}

sealed class Screen {
    data object Auth : Screen()
    data object Home : Screen()
    data class Friend(val friendshipId: String) : Screen()
    data class Handshake(val friendshipId: String) : Screen()
    data class Chat(val friendshipId: String) : Screen()
}

@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf<Screen>(if (Store.loggedIn) Screen.Home else Screen.Auth) }
    val context = LocalContext.current

    LaunchedEffect(Store.toast) {
        val message = Store.toast
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            Store.toast = null
        }
    }

    BackHandler(enabled = screen != Screen.Home) {
        screen = Screen.Home
    }

    HsBackground {
        when (val current = screen) {
            Screen.Auth -> AuthScreen(onLoggedIn = { screen = Screen.Home })

            Screen.Home -> HomeScreen(
                onOpenFriend = { screen = Screen.Friend(it) },
                onOpenChat = { screen = Screen.Chat(it) },
                onHandshake = { screen = Screen.Handshake(it) },
                onLogout = {
                    Store.clearAuth()
                    CallManager.disconnect()
                    screen = Screen.Auth
                },
            )

            is Screen.Friend -> FriendScreen(
                friendshipId = current.friendshipId,
                onBack = { screen = Screen.Home },
                onChat = { screen = Screen.Chat(current.friendshipId) },
                onHandshake = { screen = Screen.Handshake(current.friendshipId) },
            )

            is Screen.Handshake -> HandshakeScreen(
                friendshipId = current.friendshipId,
                onBack = { screen = Screen.Friend(current.friendshipId) },
                onOpenChat = { screen = Screen.Chat(current.friendshipId) },
            )

            is Screen.Chat -> ChatScreen(
                friendshipId = current.friendshipId,
                onBack = { screen = Screen.Friend(current.friendshipId) },
            )
        }

        CallOverlay()
    }
}

@Composable
fun CallOverlay() {
    val state = CallManager.state
    if (state is CallState.Idle) return

    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) {
        while (CallManager.state is CallState.Active) {
            clock = System.currentTimeMillis()
            delay(1000)
        }
    }

    val peer = when (state) {
        is CallState.Active -> state.peerName
        is CallState.Incoming -> state.peerName
        is CallState.Outgoing -> state.peerName
        else -> ""
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF5000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(108.dp)
                    .clip(RoundedCornerShape(54.dp))
                    .background(HsCard)
                    .border(1.dp, HsStroke, RoundedCornerShape(54.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Call, contentDescription = null, tint = HsText, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(peer, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = HsText)
            Spacer(Modifier.height(6.dp))
            Text(
                when (state) {
                    is CallState.Incoming -> "входящий звонок"
                    is CallState.Outgoing -> "звоним…"
                    is CallState.Active -> "на связи"
                    else -> ""
                },
                color = HsDim,
                fontSize = 14.sp,
            )
            if (state is CallState.Active) {
                Spacer(Modifier.height(10.dp))
                Text(
                    formatDuration(clock - state.startedAt),
                    color = HsText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text("голос идёт напрямую через сервер", color = HsDim, fontSize = 11.sp)
            }

            Spacer(Modifier.height(30.dp))

            when (state) {
                is CallState.Incoming -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) {
                            HsButton("Принять") { CallManager.accept(state.callId) }
                        }
                        Box(Modifier.weight(1f)) {
                            HsGhostButton("Отклонить", tint = HsRose) { CallManager.decline(state.callId) }
                        }
                    }
                }

                else -> {
                    Box(Modifier.fillMaxWidth()) {
                        HsButton("Завершить", enabled = true) { CallManager.hangup() }
                    }
                    Spacer(Modifier.height(10.dp))
                    HsGhostButton(if (CallManager.muted) "Включить микрофон" else "Выключить микрофон") {
                        CallManager.toggleMute()
                    }
                }
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000).toInt()
    val minutes = total / 60
    val seconds = total % 60
    return String.format("%02d:%02d", minutes, seconds)
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = HsText)
        if (subtitle != null) {
            Text(subtitle, color = HsDim, fontSize = 12.sp, textAlign = TextAlign.Start)
        }
    }
}
