package com.handshake.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HandshakeScreen(friendshipId: String, onBack: () -> Unit, onOpenChat: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<HandshakeState?>(null) }
    var phase by remember { mutableStateOf("init") }
    var error by remember { mutableStateOf<String?>(null) }
    var live by remember { mutableStateOf<List<Float>>(emptyList()) }
    var attempt by remember { mutableStateOf(0) }
    var confirmBusy by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<SessionItem?>(null) }
    var challengeId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(friendshipId, attempt) {
        error = null
        phase = "init"
        live = emptyList()
        state = null
        session = null
        challengeId = null

        try {
            var hs = Repo.startHandshake(friendshipId)
            challengeId = hs.challenge.id

            // The second person to open the room accepts it and starts the countdown.
            if (!hs.challenge.iAmInitiator && hs.challenge.status == "waiting") {
                hs = Repo.acceptChallenge(hs.challenge.id)
            }

            var recorded = false

            while (true) {
                state = hs
                val challenge = hs.challenge

                if (challenge.status == "confirmed") {
                    phase = "confirmed"
                    break
                }
                if (challenge.status == "expired") {
                    phase = "expired"
                    break
                }

                when (challenge.status) {
                    "waiting" -> {
                        phase = "waiting"
                        delay(700)
                        hs = Repo.getChallenge(challenge.id)
                    }

                    "ready" -> {
                        phase = "ready"
                        val wait = challenge.goAt - System.currentTimeMillis()
                        delay(wait.coerceIn(0L, 3000L) + 80L)
                        hs = Repo.getChallenge(challenge.id)
                    }

                    "go" -> {
                        if (!recorded) {
                            phase = "recording"
                            live = emptyList()
                            val shake = recordShake(context, 2400) { live = it }
                            recorded = true
                            phase = "scoring"
                            hs = Repo.submitSamples(challenge.id, shake.samples, shake.energy)
                        } else {
                            delay(400)
                            hs = Repo.getChallenge(challenge.id)
                        }
                    }

                    "scored" -> {
                        phase = "scored"
                        delay(900)
                        hs = Repo.getChallenge(challenge.id)
                    }

                    else -> {
                        delay(700)
                        hs = Repo.getChallenge(challenge.id)
                    }
                }
            }

            // If the partner confirmed second, this is where we learn the session result.
            if (phase == "confirmed" && session == null) {
                challengeId?.let { id ->
                    runCatching { Repo.confirmChallenge(id) }.onSuccess {
                        session = it.session
                        state = it.state
                    }
                }
            }
        } catch (e: Exception) {
            error = humanError(e)
            phase = "error"
        }
    }

    val challenge = state?.challenge
    val partnerName = state?.partnerName ?: "Друг"
    val partnerEmoji = state?.partnerEmoji ?: "🫱"
    val matchPercent = challenge?.matchPercent
    val matched = (matchPercent ?: 0) >= 30
    val ringPercent = when {
        phase == "confirmed" && session != null -> 1f
        matchPercent != null -> matchPercent / 100f
        phase == "recording" -> (live.size / 130f).coerceIn(0f, 1f)
        else -> 0f
    }
    val ringColor = when {
        phase == "confirmed" -> HsGreen
        matchPercent == null -> HsViolet
        matched -> HsGreen
        else -> HsRose
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackRow("Рукопожатие", onBack)

        HsCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(partnerEmoji, 78.dp)
                Spacer(Modifier.height(8.dp))
                Text(partnerName, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = HsText)
                Text(statusLine(phase, partnerName, matchPercent, matched), color = HsDim, fontSize = 12.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                FriendshipRing(ringPercent, 138.dp, 12.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when {
                                matchPercent != null -> "$matchPercent%"
                                phase == "recording" -> "…"
                                else -> "🤝"
                            },
                            fontSize = if (matchPercent != null) 30.sp else 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (matchPercent != null) ringColor else HsText,
                        )
                        Text(
                            if (matchPercent != null) "совпадение" else "ритм",
                            color = HsDim,
                            fontSize = 10.sp,
                        )
                    }
                }

                if (session != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("+${session!!.points} ✦", HsGold)
                        Pill("🔥 серия ${session!!.streak}", HsRose)
                        Pill("${session!!.matchPercent}%", HsCyan)
                    }
                }
            }
        }

        if (phase == "recording" || phase == "scored" || phase == "confirmed") {
            HsCard(padding = 12.dp) {
                Waveform(
                    samples = live,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp),
                    color = if (matched || phase == "confirmed") HsGreen else HsViolet,
                )
                Text(
                    if (phase == "recording") "тряси телефон — ловим твой ритм"
                    else if (phase == "scored") "вот как вы совпали"
                    else "ваш общий ритм сохранён",
                    color = HsDim,
                    fontSize = 11.sp,
                )
            }
        }

        if (error != null) {
            HsCard {
                Text(error!!, color = HsRose, fontSize = 12.sp)
            }
        }

        when {
            phase == "confirmed" -> {
                HsButton("💬 Открыть чат") { onOpenChat() }
                HsGhostButton("Готово") { onBack() }
            }

            phase == "scored" && challenge?.myConfirm == true -> {
                HsCard {
                    Text(
                        "Ты подтвердил. Ждём ${partnerName}…",
                        color = HsCyan,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            phase == "scored" && matched -> {
                HsButton(
                    "Подтвердить рукопожатие",
                    loading = confirmBusy,
                ) {
                    if (!confirmBusy) {
                        confirmBusy = true
                        val id = challenge?.id
                        scope.launch {
                            try {
                                if (id != null) {
                                    val result = Repo.confirmChallenge(id)
                                    state = result.state
                                    if (result.session != null) session = result.session
                                    if (result.state.challenge.status == "confirmed") phase = "confirmed"
                                    Store.flash("Рукопожатие подтверждено")
                                }
                            } catch (e: Exception) {
                                Store.flash(humanError(e))
                            } finally {
                                confirmBusy = false
                            }
                        }
                    }
                }
            }

            phase == "scored" -> {
                HsCard {
                    Text(
                        "Ритмы не совпали. Это нормально — попробуйте ещё раз синхроннее.",
                        color = HsRose,
                        fontSize = 12.sp,
                    )
                }
                HsButton("Ещё раз") { attempt++ }
                HsGhostButton("Назад") { onBack() }
            }

            phase == "expired" || phase == "error" -> {
                HsButton("Ещё раз") { attempt++ }
                HsGhostButton("Назад") { onBack() }
            }

            phase == "waiting" -> {
                HsGhostButton("Отменить") { onBack() }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

private fun statusLine(phase: String, partner: String, matchPercent: Int?, matched: Boolean): String = when (phase) {
    "init" -> "готовим сессию…"
    "waiting" -> "ждём, пока $partner откроет рукопожатие"
    "ready" -> "приготовься… сейчас будет сигнал"
    "go" -> "тряси!"
    "recording" -> "записываем движение"
    "scoring" -> "сверяем ритмы…"
    "scored" -> if (matched) {
        "совпадение ${matchPercent ?: 0}% — подтвердите оба"
    } else {
        "ритмы не совпали"
    }
    "confirmed" -> "сеанс сохранён"
    "expired" -> "время истекло"
    "error" -> "что-то пошло не так"
    else -> ""
}

@Composable
fun Waveform(samples: List<Float>, modifier: Modifier = Modifier, color: Color = HsViolet) {
    Canvas(modifier) {
        if (samples.size < 2) return@Canvas
        val step = this.size.width / (samples.size - 1)
        val mid = this.size.height / 2f
        val path = Path()
        samples.forEachIndexed { index, value ->
            val x = index * step
            val y = (mid - (value - 1f) * this.size.height * 0.9f)
                .coerceIn(2f, this.size.height - 2f)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = color, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
    }
}
