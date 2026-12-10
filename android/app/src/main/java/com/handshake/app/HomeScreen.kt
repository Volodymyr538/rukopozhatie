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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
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
            Avatar(Store.user?.displayName ?: "?", 42.dp, Store.user?.premium == true)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "РУКОПОЖАТИЕ",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = HsText,
                    letterSpacing = 2.4.sp,
                )
                Text(
                    "привет, ${Store.user?.displayName ?: "друг"}",
                    fontSize = 10.sp,
                    color = HsDim,
                )
            }
            PointsBadge(Store.user?.points ?: 0)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(HsCard)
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
                    .padding(9.dp),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Обновить", tint = HsDim, modifier = Modifier.size(17.dp))
            }
        }

        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = HsText, fontSize = 11.sp)
        }

        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, tint = HsDim, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("синхронизируем дружбу…", color = HsDim, fontSize = 11.sp, letterSpacing = 0.4.sp)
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

private data class TabItem(val icon: ImageVector, val label: String)

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        TabItem(Icons.Outlined.People, "Друзья"),
        TabItem(Icons.Outlined.History, "Сеансы"),
        TabItem(Icons.Outlined.Storefront, "Магазин"),
        TabItem(Icons.Outlined.Person, "Профиль"),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { index, item ->
            val active = index == selected
            Column(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .width(18.dp)
                        .height(2.dp)
                        .background(if (active) HsText else androidx.compose.ui.graphics.Color.Transparent),
                )
                Spacer(Modifier.height(7.dp))
                Icon(
                    item.icon,
                    contentDescription = item.label,
                    tint = if (active) HsText else HsDim,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    item.label,
                    fontSize = 9.sp,
                    color = if (active) HsText else HsDim,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    letterSpacing = 0.3.sp,
                )
            }
        }
    }
}
