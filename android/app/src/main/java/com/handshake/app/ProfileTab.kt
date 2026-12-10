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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileTab(onLogout: () -> Unit) {
    val user = Store.user
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var name by remember(user?.id) { mutableStateOf(user?.displayName ?: "") }
    var bio by remember(user?.id) { mutableStateOf(user?.bio ?: "") }
    var emoji by remember(user?.id) { mutableStateOf(user?.emoji ?: "🫱") }
    var busy by remember { mutableStateOf(false) }

    val palette = listOf("🫱", "🦊", "🐺", "🌙", "🔥", "🌊", "🍀", "⚡", "🎧", "🪐", "🧿", "🦋", "🐉", "🌵", "🕯", "🪄")

    fun save() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    Api.updateMe(name.trim().takeIf { it.isNotBlank() }, emoji, bio.trim())
                }
                Store.user = updated
                editing = false
                Store.flash("Профиль обновлён")
            } catch (e: Exception) {
                Store.flash(humanError(e))
            } finally {
                busy = false
            }
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                withContext(Dispatchers.IO) {
                    Repo.refreshMe()
                    Repo.refreshShop()
                    Repo.refreshFriends()
                }
            } catch (e: Exception) {
                Store.flash(humanError(e))
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(emoji, 72.dp, user?.premium == true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name.ifBlank { "Без имени" }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = HsText)
                    Text("@${user?.username ?: "—"}", color = HsDim, fontSize = 12.sp)
                    if (bio.isNotBlank()) {
                        Text(bio, color = HsDim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill("✦ ${user?.points ?: 0}", HsGold)
                        if (user?.premium == true) {
                            Pill(
                                if (user.premiumTier == "pro") "PRO" else "СТАНДАРТ",
                                HsViolet,
                            )
                        }
                    }
                }
            }
        }

        HsCard {
            SectionTitle("Профиль")
            Spacer(Modifier.height(10.dp))
            if (!editing) {
                Text(
                    if (user?.bio.isNullOrBlank()) "Добавь пару слов о себе" else user?.bio ?: "",
                    color = HsDim,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                HsGhostButton("Редактировать") { editing = true }
            } else {
                HsField(name, { name = it }, "Имя")
                Spacer(Modifier.height(8.dp))
                HsField(bio, { bio = it }, "О себе", singleLine = false, minLines = 2)
                Spacer(Modifier.height(10.dp))
                Text("Аватар", color = HsDim, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                palette.chunked(8).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { candidate ->
                            Box(
                                Modifier
                                    .clickable { emoji = candidate }
                                    .padding(4.dp),
                            ) {
                                Text(
                                    candidate,
                                    fontSize = 22.sp,
                                    color = if (candidate == emoji) HsViolet else HsText,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        HsButton("Сохранить", loading = busy) { save() }
                    }
                    Box(Modifier.weight(1f)) {
                        HsGhostButton("Отмена") { editing = false }
                    }
                }
            }
        }

        HsCard {
            SectionTitle("Мои подарки")
            Spacer(Modifier.height(8.dp))
            if (Store.gifts.isEmpty()) {
                EmptyState("🎁", "Подарков нет", "Друзья могут прислать тебе подарок из магазина")
            } else {
                Store.gifts.forEach { gift ->
                    ProfileGiftRow(
                        gift = gift,
                        onSell = {
                            act { withContext(Dispatchers.IO) { Repo.sellGift(gift.id) } }
                            Store.flash("Подарок продан")
                        },
                        onUpgrade = {
                            act { withContext(Dispatchers.IO) { Repo.upgradeGift(gift.id) } }
                            Store.flash("Подарок улучшен")
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        HsCard {
            HsGhostButton("Выйти из профиля", tint = HsRose) { onLogout() }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ProfileGiftRow(gift: Gift, onSell: () -> Unit, onUpgrade: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(gift.emoji, fontSize = 28.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${gift.name} · ур. ${gift.level}",
                color = HsText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                if (gift.anonymous) "анонимный подарок" else "от ${gift.fromName ?: "друга"}",
                color = HsDim,
                fontSize = 10.sp,
            )
        }
        if (gift.status == "active") {
            Column(horizontalAlignment = Alignment.End) {
                Text("${gift.price} ✦", color = HsGold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "продать",
                        color = HsRose,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { onSell() },
                    )
                    Text(
                        "улучшить",
                        color = HsCyan,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { onUpgrade() },
                    )
                }
            }
        } else {
            Pill(gift.status, HsDim)
        }
    }
}
