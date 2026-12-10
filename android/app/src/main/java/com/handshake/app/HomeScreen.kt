package com.handshake.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    onOpenFriend: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onHandshake: (String) -> Unit,
    onLogout: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(reloadKey) {
        loading = true
        CallManager.connect()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
        try {
            withContext(Dispatchers.IO) { Repo.refreshAll() }
            error = null
        } catch (e: Exception) {
            if (e is ApiException && e.code == "AUTH") {
                Store.clearAuth()
                onLogout()
            } else {
                error = humanError(e)
            }
        }
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(Store.user?.emoji ?: "🫱", 42.dp, Store.user?.premium == true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "РУКОПОЖАТИЕ",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = HsText,
                )
                Text(
                    "привет, ${Store.user?.displayName ?: "друг"}",
                    fontSize = 11.sp,
                    color = HsDim,
                )
            }
            Pill("✦ ${Store.user?.points ?: 0}", HsGold)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(HsCard2)
                    .clickable {
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { Repo.refreshAll() }
                                Store.flash("Обновлено")
                            } catch (e: Exception) {
                                Store.flash(humanError(e))
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text("⟳", color = HsDim, fontSize = 14.sp)
            }
        }

        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = HsRose, fontSize = 11.sp)
        }

        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🤝", fontSize = 38.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("синхронизируем дружбу…", color = HsDim, fontSize = 12.sp)
                }
            }
        } else {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> FriendsTab(onOpenFriend, onHandshake)
                    1 -> SessionsTab(onOpenChat)
                    2 -> ShopTab()
                    else -> ProfileTab(onLogout = onLogout)
                }
            }
        }

        BottomBar(tab) { tab = it; if (it != 3) reloadKey++ }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "👥" to "Друзья",
        "✋" to "Сеансы",
        "🛍" to "Магазин",
        "🙂" to "Профиль",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { index, (emoji, label) ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(index) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(emoji, fontSize = 18.sp)
                Text(
                    label,
                    fontSize = 10.sp,
                    color = if (index == selected) HsViolet else HsDim,
                    fontWeight = if (index == selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}
