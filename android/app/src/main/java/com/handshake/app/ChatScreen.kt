package com.handshake.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val chatTimeFormat = SimpleDateFormat("HH:mm", Locale("ru"))

@Composable
fun ChatScreen(friendshipId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var friend by remember {
        mutableStateOf(Store.friends.firstOrNull { it.friendshipId == friendshipId })
    }
    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var typingAt by remember { mutableStateOf(0L) }
    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    var playingId by remember { mutableStateOf<String?>(null) }
    var socket by remember { mutableStateOf<WsClient?>(null) }

    val recorder = remember { VoiceRecorder(context) }
    val player = remember { MediaPlayer() }

    fun append(message: Message) {
        if (messages.none { it.id == message.id }) {
            messages = messages + message
        }
    }

    fun sendTextMessage() {
        val body = text.trim()
        if (body.isEmpty() || sending) return
        text = ""
        sending = true
        scope.launch {
            try {
                val result = Repo.sendText(friendshipId, body)
                append(result.message)
                friend = result.friend
                if (result.points > 0) Store.flash("+${result.points} поинтов за серию")
            } catch (e: Exception) {
                text = body
                Store.flash(humanError(e))
            } finally {
                sending = false
            }
        }
    }

    fun upload(file: File, kind: String, mime: String, durationMs: Long = 0) {
        sending = true
        scope.launch {
            try {
                val result = Repo.sendFile(friendshipId, file, kind, "", durationMs, mime)
                append(result.message)
                friend = result.friend
            } catch (e: Exception) {
                Store.flash(humanError(e))
            } finally {
                sending = false
            }
        }
    }

    fun toggleVoice() {
        if (sending) return
        if (recording) {
            val result = recorder.stop()
            recording = false
            if (result == null) {
                Store.flash("Запись пустая")
                return
            }
            upload(result.first, "voice", "audio/mp4", result.second)
        } else {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Store.flash("Разрешите доступ к микрофону")
                return
            }
            if (recorder.start()) {
                recording = true
            } else {
                Store.flash("Микрофон недоступен")
            }
        }
    }

    fun playAudio(url: String, id: String) {
        try {
            player.reset()
            player.setDataSource(Api.url(url))
            player.setOnPreparedListener { media ->
                media.start()
                playingId = id
            }
            player.setOnCompletionListener { playingId = null }
            player.prepareAsync()
        } catch (e: Exception) {
            Store.flash("Не удалось воспроизвести")
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val (file, mime) = withContext(Dispatchers.IO) { copyToCache(context, uri) }
                    val kind = when {
                        mime.startsWith("image/") -> "image"
                        mime.startsWith("video/") -> "video"
                        else -> "file"
                    }
                    upload(file, kind, mime)
                } catch (e: Exception) {
                    Store.flash(humanError(e))
                }
            }
        }
    }

    LaunchedEffect(friendshipId) {
        try {
            val (loaded, fetchedFriend) = Repo.messages(friendshipId)
            messages = loaded
            friend = fetchedFriend
        } catch (e: Exception) {
            Store.flash(humanError(e))
        }
    }

    DisposableEffect(friendshipId) {
        val client = WsClient { event ->
            when (event.optString("op")) {
                "message" -> {
                    if (event.optString("friendshipId") == friendshipId) {
                        runCatching { Message.from(event.getJSONObject("message")) }
                            .getOrNull()
                            ?.let { append(it) }
                    }
                }

                "typing" -> {
                    if (event.optString("friendshipId") == friendshipId) {
                        typingAt = System.currentTimeMillis()
                    }
                }
            }
        }
        client.connect()
        socket = client
        onDispose {
            client.close()
            recorder.cancel()
            runCatching { player.release() }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) runCatching { listState.animateScrollToItem(messages.size - 1) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            clock = System.currentTimeMillis()
            delay(1000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Назад",
                    tint = HsText,
                    modifier = Modifier.size(20.dp),
                )
            }
            Avatar(friend?.user?.displayName ?: "Друг", 36.dp, friend?.user?.premium == true, friend?.online == true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    friend?.user?.displayName ?: "Чат",
                    color = HsText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val typing = clock - typingAt < 2500
                Text(
                    when {
                        typing -> "печатает…"
                        friend?.online == true -> "онлайн"
                        else -> "рукопожатие связывает вас"
                    },
                    color = if (typing) HsText else HsDim,
                    fontSize = 10.sp,
                )
            }
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .border(1.dp, HsStroke, CircleShape)
                    .clickable {
                        val name = friend?.user?.displayName ?: "Друг"
                        CallManager.startCall(friendshipId, name)
                        Store.flash("Звоним $name…")
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Call, contentDescription = "Позвонить", tint = HsText, modifier = Modifier.size(18.dp))
            }
        }

        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            state = listState,
            contentPadding = PaddingValues(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(messages, key = { it.id }) { message ->
                MessageRow(
                    message = message,
                    mine = message.senderId == Store.user?.id,
                    playingId = playingId,
                    onPlay = { url, id -> playAudio(url, id) },
                )
            }
        }

        if (recording) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(HsText),
                )
                Spacer(Modifier.width(8.dp))
                Text("идёт запись — нажми кнопку ещё раз, чтобы отправить", color = HsText, fontSize = 10.sp)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(1.dp, HsStroke, CircleShape)
                    .clickable { filePicker.launch("*/*") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.AttachFile, contentDescription = "Вложение", tint = HsText, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                HsField(
                    text,
                    {
                        text = it
                        if (it.length == 1) {
                            socket?.send(
                                JSONObject().put("op", "typing").put("friendshipId", friendshipId),
                            )
                        }
                    },
                    "сообщение…",
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (recording) HsText else Color.Transparent)
                    .border(1.dp, if (recording) Color.Transparent else HsStroke, CircleShape)
                    .clickable { toggleVoice() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                    contentDescription = if (recording) "Остановить запись" else "Голосовое",
                    tint = if (recording) HsOnAccent else HsText,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (text.isBlank() || sending) HsCard2 else HsText)
                    .clickable(enabled = text.isNotBlank() && !sending) { sendTextMessage() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Send,
                    contentDescription = "Отправить",
                    tint = if (text.isBlank() || sending) HsDim else HsOnAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun MessageRow(
    message: Message,
    mine: Boolean,
    playingId: String?,
    onPlay: (String, String) -> Unit,
) {
    val time = chatTimeFormat.format(Date(message.createdAt))
    val context = LocalContext.current

    fun openFile(url: String?) {
        if (url == null) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.url(url))))
        }.onFailure {
            Store.flash("Нет приложения, чтобы открыть файл")
        }
    }

    when (message.type) {
        "system" -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text(
                    message.text,
                    color = HsDim,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(HsCard2)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        "call" -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(HsCard2)
                        .border(1.dp, HsStroke, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Call, contentDescription = null, tint = HsDim, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${message.text} · ${formatDuration(((message.meta?.optInt("callSeconds") ?: 0) * 1000).toLong())}",
                        color = HsDim,
                        fontSize = 10.sp,
                    )
                }
            }
        }

        else -> {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
            ) {
                Column(
                    Modifier.widthIn(max = 300.dp),
                    horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
                ) {
                    Box(
                        Modifier
                            .clip(
                                RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (mine) 18.dp else 4.dp,
                                    bottomEnd = if (mine) 4.dp else 18.dp,
                                ),
                            )
                            .background(if (mine) HsText else HsCard2)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Column {
                            when (message.type) {
                                "image" -> {
                                    val url = message.file?.url
                                    if (url != null) {
                                        RemoteImage(
                                            url = url,
                                            modifier = Modifier
                                                .widthIn(max = 260.dp)
                                                .height(180.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { openFile(url) },
                                        )
                                    }
                                }

                                "voice" -> {
                                    val url = message.file?.url
                                    val duration = ((message.meta?.optInt("durationMs") ?: 0) / 1000)
                                    val tint = if (mine) HsOnAccent else HsText
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (playingId == message.id) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "голосовое · ${duration}с",
                                            color = tint,
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable {
                                                if (url != null) onPlay(url, message.id)
                                            },
                                        )
                                    }
                                }

                                "video" -> {
                                    val tint = if (mine) HsOnAccent else HsText
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Videocam, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            message.file?.name ?: "видео",
                                            color = tint,
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable { openFile(message.file?.url) },
                                        )
                                    }
                                }

                                "file" -> {
                                    val tint = if (mine) HsOnAccent else HsText
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.InsertDriveFile, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            message.file?.name ?: "файл",
                                            color = tint,
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable { openFile(message.file?.url) },
                                        )
                                    }
                                }

                                else -> Text(
                                    message.text,
                                    color = if (mine) HsOnAccent else HsText,
                                    fontSize = 14.sp,
                                )
                            }
                            if (message.type != "voice") {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    time,
                                    color = if (mine) HsOnAccent.copy(alpha = 0.55f) else HsDim,
                                    fontSize = 9.sp,
                                )
                            }
                        }
                    }
                    if (message.type == "voice") {
                        Text(time, color = HsDim, fontSize = 9.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun RemoteImage(url: String, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(Api.url(url)).build()
                Api.client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        BitmapFactory.decodeStream(response.body?.byteStream())
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }
    }

    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(modifier.background(HsCard2))
    }
}

private fun copyToCache(context: Context, uri: Uri): Pair<File, String> {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: "application/octet-stream"
    val extension = android.webkit.MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(mime) ?: "bin"
    val file = File(context.cacheDir, "upload_${System.currentTimeMillis()}.$extension")
    resolver.openInputStream(uri)?.use { input ->
        file.outputStream().use { output -> input.copyTo(output) }
    }
    return file to mime
}
