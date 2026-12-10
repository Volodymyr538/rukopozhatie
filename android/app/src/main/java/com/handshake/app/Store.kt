package com.handshake.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Store {
    private lateinit var prefs: SharedPreferences

    var token by mutableStateOf<String?>(null)
        private set

    var user by mutableStateOf<User?>(null)
    var serverUrl by mutableStateOf("http://10.0.2.2:8080")
        private set

    var friends by mutableStateOf<List<Friend>>(emptyList())
    var incoming by mutableStateOf<List<FriendRequest>>(emptyList())
    var outgoing by mutableStateOf<List<FriendRequest>>(emptyList())
    var sessions by mutableStateOf<List<SessionItem>>(emptyList())
    var shop by mutableStateOf<ShopData?>(null)
    var gifts by mutableStateOf<List<Gift>>(emptyList())
    var toast by mutableStateOf<String?>(null)
    var ready by mutableStateOf(false)

    val loggedIn: Boolean get() = token != null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("handshake", Context.MODE_PRIVATE)
        serverUrl = prefs.getString("baseUrl", serverUrl) ?: serverUrl
        val saved = prefs.getString("token", null)
        token = saved
        Api.baseUrl = serverUrl
        Api.token = saved
        ready = true
    }

    fun setBaseUrl(value: String) {
        val clean = value.trim().trimEnd('/').ifBlank { "http://10.0.2.2:8080" }
        serverUrl = clean
        Api.baseUrl = clean
        if (this::prefs.isInitialized) prefs.edit().putString("baseUrl", clean).apply()
    }

    fun saveAuth(newToken: String, newUser: User) {
        token = newToken
        user = newUser
        Api.token = newToken
        if (this::prefs.isInitialized) {
            prefs.edit().putString("token", newToken).putString("baseUrl", serverUrl).apply()
        }
    }

    fun clearAuth() {
        token = null
        user = null
        Api.token = null
        friends = emptyList()
        incoming = emptyList()
        outgoing = emptyList()
        sessions = emptyList()
        shop = null
        gifts = emptyList()
        if (this::prefs.isInitialized) prefs.edit().remove("token").apply()
    }

    fun flash(message: String?) {
        toast = message
    }
}

fun humanError(error: Throwable): String = when (error) {
    is ApiException -> error.message ?: "Ошибка"
    else -> error.message ?: "Не удалось выполнить запрос"
}

object Repo {
    suspend fun refreshMe() {
        val result = withContext(Dispatchers.IO) { Api.me() }
        Store.user = result.user
        Store.gifts = result.gifts
    }

    suspend fun refreshFriends() {
        val result = withContext(Dispatchers.IO) { Api.friends() }
        Store.friends = result.friends
        Store.incoming = result.incoming
        Store.outgoing = result.outgoing
    }

    suspend fun refreshSessions() {
        Store.sessions = withContext(Dispatchers.IO) { Api.sessions() }
    }

    suspend fun refreshShop() {
        Store.shop = withContext(Dispatchers.IO) { Api.shop() }
    }

    suspend fun refreshAll() {
        refreshMe()
        refreshFriends()
        refreshSessions()
        refreshShop()
    }

    suspend fun sendText(friendshipId: String, text: String): SendResult =
        withContext(Dispatchers.IO) { Api.sendText(friendshipId, text) }

    suspend fun sendFile(
        friendshipId: String,
        file: java.io.File,
        kind: String,
        text: String = "",
        durationMs: Long = 0,
        mime: String = "application/octet-stream",
    ): SendResult = withContext(Dispatchers.IO) {
        Api.sendFile(friendshipId, file, kind, text, durationMs, mime)
    }

    suspend fun messages(friendshipId: String, before: Long = 0): Pair<List<Message>, Friend> =
        withContext(Dispatchers.IO) { Api.messages(friendshipId, before) }

    suspend fun friendDetail(friendshipId: String): FriendDetail =
        withContext(Dispatchers.IO) { Api.friendDetail(friendshipId) }

    // handshake
    suspend fun startHandshake(friendshipId: String): HandshakeState =
        withContext(Dispatchers.IO) { Api.startHandshake(friendshipId) }

    suspend fun getChallenge(id: String): HandshakeState =
        withContext(Dispatchers.IO) { Api.getChallenge(id) }

    suspend fun acceptChallenge(id: String): HandshakeState =
        withContext(Dispatchers.IO) { Api.acceptChallenge(id) }

    suspend fun submitSamples(id: String, samples: List<Float>, energy: Double): HandshakeState =
        withContext(Dispatchers.IO) { Api.submitSamples(id, samples, energy) }

    suspend fun confirmChallenge(id: String): ConfirmResult =
        withContext(Dispatchers.IO) { Api.confirmChallenge(id) }

    // shop
    suspend fun buyPremium(tier: String, forFriendId: String?): JSONObjectOrInt =
        withContext(Dispatchers.IO) {
            val result = Api.buyPremium(tier, forFriendId)
            JSONObjectOrInt(result, result.optInt("balance"))
        }

    suspend fun sendGift(
        giftId: String,
        friendshipId: String,
        comment: String,
        anonymous: Boolean,
    ): JSONObjectOrInt = withContext(Dispatchers.IO) {
        val result = Api.sendGift(giftId, friendshipId, comment, anonymous)
        JSONObjectOrInt(result, result.optInt("balance"))
    }

    suspend fun buyAmulet(amuletId: String, friendshipId: String?): JSONObjectOrInt =
        withContext(Dispatchers.IO) {
            val result = Api.buyAmulet(amuletId, friendshipId)
            JSONObjectOrInt(result, result.optInt("balance"))
        }

    suspend fun sellGift(giftId: String): JSONObjectOrInt = withContext(Dispatchers.IO) {
        val result = Api.sellGift(giftId)
        JSONObjectOrInt(result, result.optInt("balance"))
    }

    suspend fun upgradeGift(giftId: String): JSONObjectOrInt = withContext(Dispatchers.IO) {
        val result = Api.upgradeGift(giftId)
        JSONObjectOrInt(result, result.optInt("balance"))
    }
}

data class JSONObjectOrInt(val json: org.json.JSONObject, val balance: Int)
