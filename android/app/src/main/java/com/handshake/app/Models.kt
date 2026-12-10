package com.handshake.app

import org.json.JSONArray
import org.json.JSONObject

fun JSONObject.str(key: String, fallback: String = ""): String =
    if (isNull(key)) fallback else optString(key, fallback)

fun JSONObject.num(key: String, fallback: Double = 0.0): Double = optDouble(key, fallback)

fun JSONObject.ints(key: String, fallback: Int = 0): Int = optInt(key, fallback)

fun JSONObject.flag(key: String, fallback: Boolean = false): Boolean =
    optBoolean(key, fallback) || optInt(key, 0) > 0

fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

data class User(
    val id: String,
    val username: String,
    val displayName: String,
    val emoji: String,
    val bio: String,
    val points: Int,
    val premiumTier: String,
) {
    val premium: Boolean get() = premiumTier != "none"

    companion object {
        fun from(j: JSONObject): User = User(
            id = j.str("id"),
            username = j.str("username"),
            displayName = j.str("displayName"),
            emoji = j.str("emoji", "🫱"),
            bio = j.str("bio"),
            points = j.ints("points"),
            premiumTier = j.str("premiumTier", "none"),
        )
    }
}

data class Vibe(val key: String, val label: String, val emoji: String) {
    companion object {
        fun from(j: JSONObject?): Vibe = Vibe(
            key = j?.str("key") ?: "unknown",
            label = j?.str("label") ?: "не раскрыт",
            emoji = j?.str("emoji") ?: "🌱",
        )
    }
}

data class Friend(
    val friendshipId: String,
    val user: User,
    val score: Double,
    val streak: Int,
    val todayStreak: Boolean,
    val vibeMe: Vibe,
    val vibeFriend: Vibe,
    val msgs: Int,
    val days: Int,
    val online: Boolean,
) {
    companion object {
        fun from(j: JSONObject): Friend = Friend(
            friendshipId = j.str("friendshipId"),
            user = User.from(j.getJSONObject("user")),
            score = j.num("score"),
            streak = j.ints("streak"),
            todayStreak = j.flag("todayStreak"),
            vibeMe = Vibe.from(j.optJSONObject("vibeMe")),
            vibeFriend = Vibe.from(j.optJSONObject("vibeFriend")),
            msgs = j.ints("msgs"),
            days = j.ints("days"),
            online = j.flag("online"),
        )
    }
}

data class FriendRequest(val friendshipId: String, val user: User, val at: Long) {
    companion object {
        fun from(j: JSONObject): FriendRequest = FriendRequest(
            friendshipId = j.str("friendshipId"),
            user = User.from(j.optJSONObject("from") ?: j.optJSONObject("to") ?: JSONObject()),
            at = j.optLong("at"),
        )
    }
}

data class FriendsResult(
    val friends: List<Friend>,
    val incoming: List<FriendRequest>,
    val outgoing: List<FriendRequest>,
)

data class FileRef(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val url: String,
) {
    companion object {
        fun from(j: JSONObject?): FileRef? {
            if (j == null) return null
            return FileRef(
                id = j.str("id"),
                name = j.str("name"),
                mime = j.str("mime"),
                size = j.optLong("size"),
                url = j.str("url"),
            )
        }
    }
}

data class Message(
    val id: String,
    val friendshipId: String,
    val senderId: String,
    val type: String,
    val text: String,
    val file: FileRef?,
    val meta: JSONObject?,
    val createdAt: Long,
) {
    companion object {
        fun from(j: JSONObject): Message = Message(
            id = j.str("id"),
            friendshipId = j.str("friendshipId"),
            senderId = j.str("senderId"),
            type = j.str("type"),
            text = j.str("text"),
            file = FileRef.from(j.optJSONObject("file")),
            meta = j.optJSONObject("meta"),
            createdAt = j.optLong("createdAt"),
        )
    }
}

data class SendResult(
    val message: Message,
    val friend: Friend,
    val points: Int,
    val streakBumped: Boolean,
    val delta: Double,
)

data class SessionItem(
    val id: String,
    val friendshipId: String,
    val matchPercent: Int,
    val points: Int,
    val streak: Int,
    val createdAt: Long,
    val friend: User?,
) {
    companion object {
        fun from(j: JSONObject): SessionItem = SessionItem(
            id = j.str("id"),
            friendshipId = j.str("friendshipId"),
            matchPercent = j.ints("matchPercent"),
            points = j.ints("points"),
            streak = j.ints("streak"),
            createdAt = j.optLong("createdAt"),
            friend = j.optJSONObject("friend")?.let { User.from(it) },
        )
    }
}

data class Gift(
    val id: String,
    val giftId: String,
    val name: String,
    val emoji: String,
    val level: Int,
    val price: Int,
    val fromName: String?,
    val comment: String,
    val anonymous: Boolean,
    val status: String,
    val createdAt: Long,
) {
    companion object {
        fun from(j: JSONObject): Gift = Gift(
            id = j.str("id"),
            giftId = j.str("giftId"),
            name = j.str("name"),
            emoji = j.str("emoji", "🎁"),
            level = j.ints("level", 1),
            price = j.ints("price"),
            fromName = j.optJSONObject("from")?.str("displayName"),
            comment = j.str("comment"),
            anonymous = j.flag("anonymous"),
            status = j.str("status", "active"),
            createdAt = j.optLong("createdAt"),
        )
    }
}

data class ShopGift(
    val id: String,
    val name: String,
    val emoji: String,
    val price: Int,
    val rarity: String,
    val locked: Boolean,
    val lockText: String?,
)

data class ShopAmulet(
    val id: String,
    val name: String,
    val emoji: String,
    val price: Int,
    val description: String,
    val locked: Boolean,
    val lockText: String?,
)

data class PremiumPlan(val id: String, val name: String, val price: Int, val days: Int, val perks: List<String>)

data class ShopData(
    val balance: Int,
    val myPremium: String,
    val premium: List<PremiumPlan>,
    val gifts: List<ShopGift>,
    val amulets: List<ShopAmulet>,
    val received: List<Gift>,
)

data class MeResult(val user: User, val gifts: List<Gift>)

data class Challenge(
    val id: String,
    val friendshipId: String,
    val status: String,
    val goAt: Long,
    val iAmInitiator: Boolean,
    val mySamples: Boolean,
    val partnerSamples: Boolean,
    val matchPercent: Int?,
    val shakePoints: Int,
    val confirmPoints: Int,
    val myConfirm: Boolean,
    val partnerConfirm: Boolean,
    val sessionId: String?,
) {
    companion object {
        fun from(j: JSONObject): Challenge = Challenge(
            id = j.str("id"),
            friendshipId = j.str("friendshipId"),
            status = j.str("status"),
            goAt = j.optLong("goAt"),
            iAmInitiator = j.flag("iAmInitiator"),
            mySamples = j.flag("mySamples"),
            partnerSamples = j.flag("partnerSamples"),
            matchPercent = if (j.isNull("matchPercent")) null else j.optInt("matchPercent"),
            shakePoints = j.ints("shakePoints"),
            confirmPoints = j.ints("confirmPoints"),
            myConfirm = j.flag("myConfirm"),
            partnerConfirm = j.flag("partnerConfirm"),
            sessionId = if (j.isNull("sessionId")) null else j.str("sessionId"),
        )
    }
}

data class HandshakeState(
    val challenge: Challenge,
    val partnerName: String,
    val partnerEmoji: String,
)

data class ConfirmResult(
    val state: HandshakeState,
    val session: SessionItem?,
    val streakBumped: Boolean,
)

data class FriendDetail(val friend: Friend, val gifts: List<Gift>, val stats: JSONObject)
