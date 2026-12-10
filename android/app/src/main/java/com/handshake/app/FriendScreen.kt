package com.handshake.app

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FriendScreen(
    friendshipId: String,
    onBack: () -> Unit,
    onChat: () -> Unit,
    onHandshake: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<FriendDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showGiftPicker by remember { mutableStateOf(false) }
    var selectedGift by remember { mutableStateOf<ShopGift?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            try {
                detail = Repo.friendDetail(friendshipId)
                withContext(Dispatchers.IO) { Repo.refreshFriends() }
            } catch (e: Exception) {
                error = humanError(e)
            }
        }
    }

    LaunchedEffect(friendshipId) { reload() }

    val friend = detail?.friend

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackRow("Друг", onBack)

        if (friend == null) {
            Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                Text(error ?: "загружаем…", color = HsDim, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        } else {
            HsCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(friend.user.emoji, 92.dp, friend.user.premium, friend.online)
                    Spacer(Modifier.height(10.dp))
                    Text(friend.user.displayName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = HsText)
                    Text(
                        "@${friend.user.username}" + if (friend.online) " · онлайн" else "",
                        color = if (friend.online) HsGreen else HsDim,
                        fontSize = 11.sp,
                    )
                    if (friend.user.premium) {
                        Spacer(Modifier.height(6.dp))
                        Pill(if (friend.user.premiumTier == "pro") "PRO" else "СТАНДАРТ", HsGold)
                    }
                    Spacer(Modifier.height(14.dp))
                    FriendshipRing(friend.score.toFloat() / 100f, 116.dp, 10.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${friend.score.toInt()}%",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = HsText,
                            )
                            Text("дружба", color = HsDim, fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        StatCell("${friend.days}", "дней")
                        StatCell("${friend.msgs}", "сообщений", HsCyan)
                        StatCell("${friend.streak}", "серия", HsRose)
                    }
                }
            }

            HsCard {
                SectionTitle("Характер общения")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VibeBox("твой", friend.vibeMe, Modifier.weight(1f))
                    VibeBox("друга", friend.vibeFriend, Modifier.weight(1f))
                }
            }

            HsCard {
                HsButton("🤝 Рукопожатие") { onHandshake() }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        HsGhostButton("💬 Чат") { onChat() }
                    }
                    Box(Modifier.weight(1f)) {
                        HsGhostButton("📞 Позвонить") {
                            CallManager.startCall(friendshipId, friend.user.displayName)
                            Store.flash("Звоним ${friend.user.displayName}…")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                HsGhostButton("🎁 Подарить") { showGiftPicker = true }
            }

            HsCard {
                SectionTitle("Подарки между вами")
                Spacer(Modifier.height(8.dp))
                val gifts = detail?.gifts ?: emptyList()
                if (gifts.isEmpty()) {
                    EmptyState("🎁", "Пока ничего", "Подарки делают дружбу теплее и поднимают процент")
                } else {
                    gifts.take(8).forEach { gift ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(gift.emoji, fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${gift.name} · ур. ${gift.level}", color = HsText, fontSize = 12.sp)
                                Text(
                                    (if (gift.anonymous) "аноним" else gift.fromName ?: "друг") +
                                        " · " + SimpleDateFormat("d MMM, HH:mm", Locale("ru")).format(Date(gift.createdAt)),
                                    color = HsDim,
                                    fontSize = 10.sp,
                                )
                            }
                            Pill(gift.status, if (gift.status == "active") HsGreen else HsDim)
                        }
                    }
                }
            }

            HsCard {
                HsGhostButton("Удалить друга", tint = HsRose) { confirmDelete = true }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showGiftPicker) {
        GiftPickerDialog(
            onPick = { showGiftPicker = false; selectedGift = it },
            onDismiss = { showGiftPicker = false },
        )
    }

    selectedGift?.let { gift ->
        GiftDialog(
            gift = gift,
            fixedFriend = friend,
            onDismiss = { selectedGift = null },
            onSent = {
                selectedGift = null
                reload()
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = HsCard,
            title = { Text("Удалить друга?", color = HsText) },
            text = { Text("История и процент дружбы сохранятся, но сеансы будут недоступны.", color = HsDim) },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { Api.deleteFriend(friendshipId) }
                            withContext(Dispatchers.IO) { Repo.refreshFriends() }
                            onBack()
                        } catch (e: Exception) {
                            Store.flash(humanError(e))
                        }
                    }
                }) { Text("Удалить", color = HsRose) }
            },
            dismissButton = {
                TextButton({ confirmDelete = false }) { Text("Отмена", color = HsDim) }
            },
        )
    }
}

@Composable
private fun VibeBox(title: String, vibe: Vibe, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clickable { }
            .padding(0.dp),
    ) {
        HsCard(padding = 12.dp) {
            Text(title, color = HsDim, fontSize = 10.sp)
            Spacer(Modifier.height(4.dp))
            Text("${vibe.emoji} ${vibe.label}", color = HsText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
