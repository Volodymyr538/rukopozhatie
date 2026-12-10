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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Warning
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AuthScreen(onLoggedIn: () -> Unit) {
    var register by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(Store.serverUrl) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (loading) return
        if (username.isBlank() || password.isBlank()) {
            error = "Заполните логин и пароль"
            return
        }
        error = null
        loading = true
        Store.setBaseUrl(server)

        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    if (register) {
                        Api.register(
                            username.trim().lowercase(),
                            password,
                            displayName.trim().ifBlank { username.trim() },
                        )
                    } else {
                        Api.login(username.trim().lowercase(), password)
                    }
                }
                Store.saveAuth(result.first, result.second)
                onLoggedIn()
            } catch (e: Exception) {
                error = humanError(e)
            } finally {
                loading = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(HsCard)
                .border(1.dp, HsStroke, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Sync, contentDescription = null, tint = HsText, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "РУКОПОЖАТИЕ",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = HsText,
            letterSpacing = 4.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "дружба, которую можно потрогать",
            color = HsDim,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            letterSpacing = 0.4.sp,
        )
        Spacer(Modifier.height(28.dp))

        HsCard {
            Text(
                if (register) "Новый профиль" else "Вход",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = HsText,
                letterSpacing = 0.8.sp,
            )
            Spacer(Modifier.height(16.dp))

            HsField(username, { username = it }, "Логин (латиница)")
            Spacer(Modifier.height(10.dp))
            HsField(
                password,
                { password = it },
                "Пароль",
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
            )
            if (register) {
                Spacer(Modifier.height(10.dp))
                HsField(displayName, { displayName = it }, "Как тебя звать")
            }
            Spacer(Modifier.height(10.dp))
            HsField(server, { server = it }, "Адрес сервера")
            Spacer(Modifier.height(6.dp))
            Text(
                "эмулятор: http://10.0.2.2:8080 · телефон: http://IP:8080",
                color = HsDim,
                fontSize = 10.sp,
            )

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Warning, contentDescription = null, tint = HsText, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(error!!, color = HsText, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(18.dp))
            HsButton(if (register) "Создать профиль" else "Войти", loading = loading) { submit() }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { register = !register },
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    if (register) "Уже есть аккаунт? " else "Нет аккаунта? ",
                    color = HsDim,
                    fontSize = 11.sp,
                )
                Text(
                    if (register) "Войти" else "Создать",
                    color = HsText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "демо: mira / secret1 · lia / secret1",
            color = HsDim,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            letterSpacing = 0.3.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "нажми «Создать», чтобы зарегистрировать свой профиль",
            color = HsDim.copy(alpha = 0.65f),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
        )
    }
}
