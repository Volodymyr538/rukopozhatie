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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FriendsTab(onOpenFriend: (String) -> Unit, onHandshake: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun addFriend() {
        val name = query.trim().removePrefix("@")
        if (name.isBlank() || busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Api.requestFriend(name) }
                query = ""
                withContext(Dispatchers.IO) { Repo.refreshFriends() }
                Store.flash("Запрос отправлен")
            } catch (e: Exception) {
                Store.flash(humanError(e))
            } finally {
                busy = false
            }
        }
    }

    fun accept(friendshipId: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Api.acceptFriend(friendshipId) }
                withContext(Dispatchers.IO) { Repo.refreshFriends() }
                Store.flash("Теперь вы друзья")
            } catch (e: Exception) {
                Store.flash(humanError(e))
            }
        }
    }

    fun decline(friendshipId: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Api.declineFriend(friendshipId) }
                withContext(Dispatchers.IO) { Repo.refreshFriends() }
            } catch (e: Exception) {
                Store.flash(humanError(e))
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HsCard(padding = 14.dp) {
            SectionTitle("Найти друга")
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    HsField(query, { query = it }, "@логин друга")
                }
                Spacer(Modifier.width(8.dp))
                HsIconButton(
                    Icons.Outlined.Add,
                    contentDescription = "Добавить",
                    filled = true,
                    size = 48.dp,
                ) { addFriend() }
            }
        }

        if (Store.incoming.isNotEmpty()) {
            SectionTitle("Просят дружбы")
            Store.incoming.forEach { request ->
                HsCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(request.user.displayName, 44.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                request.user.displayName,
                                color = HsText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            Text("@${request.user.username}", color = HsDim, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            HsButton("Принять", icon = Icons.Outlined.Check) { accept(request.friendshipId) }
                        }
                        Box(Modifier.weight(1f)) {
                            HsGhostButton("Отклонить", icon = Icons.Outlined.Close) { decline(request.friendshipId) }
                        }
                    }
                }
            }
        }

        if (Store.outgoing.isNotEmpty()) {
            SectionTitle("Отправленные")
            Store.outgoing.forEach { request ->
                HsCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(request.user.displayName, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "ждём ответа от ${request.user.displayName}",
                            color = HsDim,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        SectionTitle("Мои люди")

        if (Store.friends.isEmpty()) {
            HsCard {
                EmptyState(Icons.Outlined.People, "Пока пусто", "Добавь друга по логину — и тряхните телефонами")
            }
        } else {
            Store.friends.forEach { friend ->
                FriendCard(friend, onOpenFriend, onHandshake)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FriendCard(friend: Friend, onOpenFriend: (String) -> Unit, onHandshake: (String) -> Unit) {
    HsCard(
        modifier = Modifier.clickable { onOpenFriend(friend.friendshipId) },
        padding = 14.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(friend.user.displayName, 50.dp, friend.user.premium, friend.online)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        friend.user.displayName,
                        color = HsText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (friend.user.premium) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            Icons.Outlined.WorkspacePremium,
                            contentDescription = null,
                            tint = HsText,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text("@${friend.user.username}", color = HsDim, fontSize = 11.sp)
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("${friend.streak} дн.", HsDim)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        vibeGlyph(friend.vibeFriend.key),
                        contentDescription = null,
                        tint = HsDim,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(friend.vibeFriend.label, color = HsDim, fontSize = 10.sp)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${friend.score.toInt()}%",
                    color = HsText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                )
                Text("дружба", color = HsDim, fontSize = 9.sp, letterSpacing = 0.4.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                HsGhostButton("Профиль") { onOpenFriend(friend.friendshipId) }
            }
            Box(Modifier.weight(1f)) {
                HsButton("Тряхнуть", icon = Icons.Outlined.Sync) { onHandshake(friend.friendshipId) }
            }
        }
    }
}
