package com.handshake.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class ApiException(val code: String, message: String) : Exception(message)

object Api {
    @Volatile
    var baseUrl: String = "http://10.0.2.2:8080"

    @Volatile
    var token: String? = null

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    fun url(path: String): String =
        if (path.startsWith("http")) path else baseUrl.trimEnd('/') + path

    fun wsUrl(): String {
        val http = baseUrl.trimEnd('/')
        val ws = when {
            http.startsWith("https://") -> "wss://" + http.removePrefix("https://")
            http.startsWith("http://") -> "ws://" + http.removePrefix("http://")
            else -> http
        }
        return "$ws/ws?token=${token.orEmpty()}"
    }

    private fun builder(path: String): Request.Builder {
        val b = Request.Builder().url(url(path))
        token?.let { b.header("Authorization", "Bearer $it") }
        return b
    }

    private fun exec(request: Request): JSONObject {
        val response = try {
            client.newCall(request).execute()
        } catch (e: Exception) {
            throw ApiException("NETWORK", "Нет связи с сервером. Проверьте адрес ${baseUrl}")
        }
        response.use { r ->
            val text = r.body?.string().orEmpty()
            val json = try {
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } catch (e: Exception) {
                JSONObject()
            }
            if (!r.isSuccessful) {
                throw ApiException(
                    json.optString("code", "ERROR"),
                    json.optString("error", "Ошибка сервера (${r.code})"),
                )
            }
            return json
        }
    }

    private fun jsonBody(body: JSONObject): okhttp3.RequestBody =
        body.toString().toRequestBody(jsonType)

    // ---- auth ----

    fun register(username: String, password: String, displayName: String): Pair<String, User> {
        val body = JSONObject()
            .put("username", username)
            .put("password", password)
            .put("displayName", displayName)
        val j = exec(builder("/api/auth/register").post(jsonBody(body)).build())
        return j.getString("token") to User.from(j.getJSONObject("user"))
    }

    fun login(username: String, password: String): Pair<String, User> {
        val body = JSONObject().put("username", username).put("password", password)
        val j = exec(builder("/api/auth/login").post(jsonBody(body)).build())
        return j.getString("token") to User.from(j.getJSONObject("user"))
    }

    fun me(): MeResult {
        val j = exec(builder("/api/me").get().build())
        return MeResult(
            User.from(j.getJSONObject("user")),
            j.optJSONArray("gifts")?.objects()?.map { Gift.from(it) } ?: emptyList(),
        )
    }

    fun updateMe(displayName: String?, emoji: String?, bio: String?): User {
        val body = JSONObject()
        displayName?.let { body.put("displayName", it) }
        emoji?.let { body.put("emoji", it) }
        bio?.let { body.put("bio", it) }
        val j = exec(builder("/api/me").patch(jsonBody(body)).build())
        return User.from(j.getJSONObject("user"))
    }

    // ---- friends ----

    fun friends(): FriendsResult {
        val j = exec(builder("/api/friends").get().build())
        val requests = j.optJSONObject("requests")
        return FriendsResult(
            friends = j.optJSONArray("friends")?.objects()?.map { Friend.from(it) } ?: emptyList(),
            incoming = requests?.optJSONArray("incoming")?.objects()?.map { FriendRequest.from(it) }
                ?: emptyList(),
            outgoing = requests?.optJSONArray("outgoing")?.objects()?.map { FriendRequest.from(it) }
                ?: emptyList(),
        )
    }

    fun requestFriend(username: String): JSONObject =
        exec(builder("/api/friends/request").post(jsonBody(JSONObject().put("username", username))).build())

    fun acceptFriend(friendshipId: String): JSONObject =
        exec(builder("/api/friends/accept").post(jsonBody(JSONObject().put("friendshipId", friendshipId))).build())

    fun declineFriend(friendshipId: String): JSONObject =
        exec(builder("/api/friends/decline").post(jsonBody(JSONObject().put("friendshipId", friendshipId))).build())

    fun deleteFriend(friendshipId: String): JSONObject =
        exec(builder("/api/friends/$friendshipId").delete().build())

    fun friendDetail(friendshipId: String): FriendDetail {
        val j = exec(builder("/api/friends/$friendshipId").get().build())
        return FriendDetail(
            Friend.from(j.getJSONObject("friend")),
            j.optJSONArray("gifts")?.objects()?.map { Gift.from(it) } ?: emptyList(),
            j.optJSONObject("stats") ?: JSONObject(),
        )
    }

    // ---- chat ----

    fun messages(friendshipId: String, before: Long = 0): Pair<List<Message>, Friend> {
        val query = if (before > 0) "?before=$before" else ""
        val j = exec(builder("/api/friends/$friendshipId/messages$query").get().build())
        val list = j.optJSONArray("messages")?.objects()?.map { Message.from(it) } ?: emptyList()
        return list to Friend.from(j.getJSONObject("friend"))
    }

    fun sendText(friendshipId: String, text: String): SendResult {
        val j = exec(
            builder("/api/friends/$friendshipId/messages")
                .post(jsonBody(JSONObject().put("type", "text").put("text", text)))
                .build(),
        )
        return SendResult(
            Message.from(j.getJSONObject("message")),
            Friend.from(j.getJSONObject("friend")),
            j.optInt("points"),
            j.flag("streakBumped"),
            j.num("delta"),
        )
    }

    fun sendFile(
        friendshipId: String,
        file: File,
        kind: String,
        text: String = "",
        durationMs: Long = 0,
        mime: String = "application/octet-stream",
    ): SendResult {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("kind", kind)
            .addFormDataPart("text", text)
            .addFormDataPart("durationMs", durationMs.toString())
            .addFormDataPart("file", file.name, file.asRequestBody(mime.toMediaTypeOrNull()))
            .build()
        val j = exec(builder("/api/friends/$friendshipId/upload").post(body).build())
        return SendResult(
            Message.from(j.getJSONObject("message")),
            Friend.from(j.getJSONObject("friend")),
            j.optInt("points"),
            j.flag("streakBumped"),
            j.num("delta"),
        )
    }

    // ---- handshake ----

    private fun parseState(j: JSONObject): HandshakeState {
        val partner = j.optJSONObject("partner")
        return HandshakeState(
            Challenge.from(j.getJSONObject("challenge")),
            partner?.str("displayName") ?: "Друг",
            partner?.str("emoji") ?: "🫱",
        )
    }

    fun startHandshake(friendshipId: String): HandshakeState =
        parseState(
            exec(builder("/api/handshake/start").post(jsonBody(JSONObject().put("friendId", friendshipId))).build()),
        )

    fun getChallenge(id: String): HandshakeState =
        parseState(exec(builder("/api/handshake/$id").get().build()))

    fun acceptChallenge(id: String): HandshakeState =
        parseState(exec(builder("/api/handshake/$id/accept").post(jsonBody(JSONObject())).build()))

    fun submitSamples(id: String, samples: List<Float>, energy: Double): HandshakeState {
        val body = JSONObject()
            .put("samples", JSONArray(samples))
            .put("energy", energy)
            .put("durationMs", 2400)
        return parseState(exec(builder("/api/handshake/$id/samples").post(jsonBody(body)).build()))
    }

    fun confirmChallenge(id: String): ConfirmResult {
        val j = exec(builder("/api/handshake/$id/confirm").post(jsonBody(JSONObject())).build())
        val session = j.optJSONObject("session")?.let { SessionItem.from(it) }
        return ConfirmResult(parseState(j), session, j.flag("streakBumped"))
    }

    fun sessions(): List<SessionItem> {
        val j = exec(builder("/api/sessions").get().build())
        return j.optJSONArray("sessions")?.objects()?.map { SessionItem.from(it) } ?: emptyList()
    }

    // ---- shop ----

    fun shop(): ShopData {
        val j = exec(builder("/api/shop").get().build())
        val premium = j.optJSONArray("premium")?.objects()?.map { p ->
            PremiumPlan(
                p.str("id"),
                p.str("name"),
                p.ints("price"),
                p.ints("days"),
                p.optJSONArray("perks")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList(),
            )
        } ?: emptyList()
        val gifts = j.optJSONArray("gifts")?.objects()?.map { g ->
            ShopGift(
                g.str("id"),
                g.str("name"),
                g.str("emoji", "🎁"),
                g.ints("price"),
                g.str("rarity", "common"),
                g.flag("locked"),
                if (g.isNull("lockText")) null else g.str("lockText"),
            )
        } ?: emptyList()
        val amulets = j.optJSONArray("amulets")?.objects()?.map { a ->
            ShopAmulet(
                a.str("id"),
                a.str("name"),
                a.str("emoji", "🧿"),
                a.ints("price"),
                a.str("description"),
                a.flag("locked"),
                if (a.isNull("lockText")) null else a.str("lockText"),
            )
        } ?: emptyList()
        return ShopData(
            balance = j.optInt("balance"),
            myPremium = j.str("myPremium", "none"),
            premium = premium,
            gifts = gifts,
            amulets = amulets,
            received = j.optJSONArray("received")?.objects()?.map { Gift.from(it) } ?: emptyList(),
        )
    }

    fun buyPremium(tier: String, forFriendId: String?): JSONObject {
        val body = JSONObject().put("tier", tier)
        forFriendId?.let { body.put("forFriendId", it) }
        return exec(builder("/api/shop/premium").post(jsonBody(body)).build())
    }

    fun sendGift(giftId: String, friendshipId: String, comment: String, anonymous: Boolean): JSONObject {
        val body = JSONObject()
            .put("giftId", giftId)
            .put("friendshipId", friendshipId)
            .put("comment", comment)
            .put("anonymous", anonymous)
        return exec(builder("/api/shop/gift").post(jsonBody(body)).build())
    }

    fun buyAmulet(amuletId: String, friendshipId: String?): JSONObject {
        val body = JSONObject().put("amuletId", amuletId)
        friendshipId?.let { body.put("friendshipId", it) }
        return exec(builder("/api/shop/amulet").post(jsonBody(body)).build())
    }

    fun sellGift(giftId: String): JSONObject =
        exec(builder("/api/gifts/$giftId/sell").post(jsonBody(JSONObject())).build())

    fun upgradeGift(giftId: String): JSONObject =
        exec(builder("/api/gifts/$giftId/upgrade").post(jsonBody(JSONObject())).build())

    fun points(): JSONObject = exec(builder("/api/points").get().build())
}
