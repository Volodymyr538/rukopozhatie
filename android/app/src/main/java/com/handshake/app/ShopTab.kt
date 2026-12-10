package com.handshake.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ShopTab() {
    val shop = Store.shop
    val activeTier = shop?.myPremium ?: "none"
    val scope = rememberCoroutineScope()
    var giftTarget by remember { mutableStateOf<ShopGift?>(null) }
    var premiumFriendPlan by remember { mutableStateOf<PremiumPlan?>(null) }
    var amuletResult by remember { mutableStateOf<Pair<String, String>?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
                withContext(Dispatchers.IO) {
                    Repo.refreshShop()
                    Repo.refreshMe()
                }
            } catch (e: Exception) {
                Store.flash(humanError(e))
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Storefront, contentDescription = null, tint = HsText, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Магазин", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = HsText)
                    Text("трать поинты на тепло", color = HsDim, fontSize = 10.sp)
                }
                PointsBadge(shop?.balance ?: 0)
            }
        }

        SectionTitle("Подписка")
        shop?.premium?.forEach { plan ->
            HsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.WorkspacePremium,
                        contentDescription = null,
                        tint = HsText,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(plan.name, color = HsText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${plan.days} дней · ${plan.price} поинтов", color = HsDim, fontSize = 10.sp)
                    }
                    if (activeTier == plan.id || (activeTier == "pro" && plan.id == "standard")) {
                        Pill("активна", HsDim)
                    }
                }
                Spacer(Modifier.height(8.dp))
                plan.perks.forEach { perk ->
                    Text("— $perk", color = HsDim, fontSize = 10.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        HsButton("Себе", loading = busy) {
                            act {
                                Repo.buyPremium(plan.id, null)
                                Store.flash("Подписка «${plan.name}» активирована")
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        HsGhostButton("Другу") {
                            if (Store.friends.isEmpty()) Store.flash("Сначала добавь друга")
                            else premiumFriendPlan = plan
                        }
                    }
                }
            }
        }

        SectionTitle("Подарки")
        shop?.gifts?.forEach { gift ->
            HsCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GiftGlyph(gift.id, 28.dp, if (gift.locked) HsDim else HsText)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(gift.name, color = HsText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (gift.locked) (gift.lockText ?: "заблокировано") else "${gift.price} поинтов · ${gift.rarity}",
                            color = HsDim,
                            fontSize = 10.sp,
                        )
                    }
                    Box(Modifier.width(120.dp)) {
                        if (gift.locked) {
                            HsGhostButton("Заблокировано", icon = Icons.Outlined.Lock, enabled = false) {}
                        } else {
                            HsGhostButton("Подарить", icon = Icons.Outlined.CardGiftcard) { giftTarget = gift }
                        }
                    }
                }
            }
        }

        SectionTitle("Амулеты")
        shop?.amulets?.forEach { amulet ->
            HsCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AmuletGlyph(amulet.id, 26.dp, if (amulet.locked) HsDim else HsText)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(amulet.name, color = HsText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(amulet.description, color = HsDim, fontSize = 10.sp)
                        Text("${amulet.price} поинтов", color = HsDim, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (amulet.locked) {
                    HsGhostButton("Нужна подписка", icon = Icons.Outlined.Lock, enabled = false) {}
                } else {
                    HsGhostButton("Купить и применить", icon = Icons.Outlined.Shield) {
                        act {
                            val result = Repo.buyAmulet(amulet.id, Store.friends.firstOrNull()?.friendshipId)
                            val payload = result.json.optJSONObject("result")
                            amuletResult = (payload?.optString("title") ?: "Амулет сработал") to
                                (payload?.optString("text") ?: "")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    giftTarget?.let { gift ->
        GiftDialog(
            gift = gift,
            fixedFriend = null,
            onDismiss = { giftTarget = null },
            onSent = { giftTarget = null },
        )
    }

    premiumFriendPlan?.let { plan ->
        FriendPickerDialog(
            onDismiss = { premiumFriendPlan = null },
            onPick = { friend ->
                premiumFriendPlan = null
                act {
                    Repo.buyPremium(plan.id, friend.friendshipId)
                    Store.flash("Подписка «${plan.name}» подарена ${friend.user.displayName}")
                }
            },
        )
    }

    amuletResult?.let { (title, text) ->
        AlertDialog(
            onDismissRequest = { amuletResult = null },
            containerColor = HsCard,
            title = { Text(title, color = HsText) },
            text = { Text(text.ifBlank { "Судьба решила за тебя." }, color = HsDim) },
            confirmButton = {
                TextButton({ amuletResult = null }) { Text("Ок", color = HsText) }
            },
        )
    }
}

@Composable
fun GiftPickerDialog(onPick: (ShopGift) -> Unit, onDismiss: () -> Unit) {
    val gifts = Store.shop?.gifts?.filter { !it.locked } ?: emptyList()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HsCard,
        title = { Text("Выбери подарок", color = HsText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (gifts.isEmpty()) Text("Магазин пуст", color = HsDim)
                gifts.forEach { gift ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(gift) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GiftGlyph(gift.id, 22.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(gift.name, color = HsText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("${gift.price}", color = HsDim, fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onDismiss) { Text("Закрыть", color = HsDim) }
        },
    )
}

@Composable
fun FriendPickerDialog(onDismiss: () -> Unit, onPick: (Friend) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HsCard,
        title = { Text("Для кого?", color = HsText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Store.friends.forEach { friend ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(friend) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(friend.user.displayName, 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(friend.user.displayName, color = HsText, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onDismiss) { Text("Закрыть", color = HsDim) }
        },
    )
}

@Composable
fun GiftDialog(
    gift: ShopGift,
    fixedFriend: Friend?,
    onDismiss: () -> Unit,
    onSent: () -> Unit,
) {
    val candidates = if (fixedFriend != null) listOf(fixedFriend) else Store.friends
    var index by remember { mutableStateOf(0) }
    var comment by remember { mutableStateOf("") }
    var anonymous by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HsCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GiftGlyph(gift.id, 22.dp)
                Spacer(Modifier.width(8.dp))
                Text(gift.name, color = HsText)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Star, contentDescription = null, tint = HsDim, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("${gift.price} поинтов", color = HsDim, fontSize = 11.sp)
                }
                if (candidates.isEmpty()) {
                    Text("Сначала добавь друга", color = HsText, fontSize = 12.sp)
                }
                candidates.forEachIndexed { i, friend ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { index = i }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioDot(i == index)
                        Spacer(Modifier.width(9.dp))
                        Avatar(friend.user.displayName, 26.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(friend.user.displayName, color = HsText, fontSize = 13.sp)
                    }
                }
                HsField(comment, { comment = it }, "комментарий (необязательно)")
                Row(
                    Modifier.clickable { anonymous = !anonymous },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckBox(anonymous)
                    Spacer(Modifier.width(9.dp))
                    Text("анонимный подарок", color = HsDim, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton({
                if (!busy && candidates.isNotEmpty()) {
                    busy = true
                    val target = candidates[index.coerceIn(0, candidates.size - 1)]
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                Repo.sendGift(gift.id, target.friendshipId, comment, anonymous)
                            }
                            Store.flash("Подарок отправлен")
                            withContext(Dispatchers.IO) {
                                Repo.refreshShop()
                                Repo.refreshMe()
                                Repo.refreshFriends()
                            }
                            onSent()
                        } catch (e: Exception) {
                            Store.flash(humanError(e))
                        } finally {
                            busy = false
                        }
                    }
                }
            }) { Text(if (busy) "…" else "Отправить", color = HsText) }
        },
        dismissButton = {
            TextButton(onDismiss) { Text("Отмена", color = HsDim) }
        },
    )
}
