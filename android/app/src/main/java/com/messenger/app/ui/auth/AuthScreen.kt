package com.messenger.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messenger.app.data.local.CryptoManager
import com.messenger.app.data.remote.ApiService
import com.messenger.app.ui.theme.CaduceiColors
import kotlinx.coroutines.launch
import retrofit2.HttpException

@Composable
fun AuthScreen(api: ApiService, onLoggedIn: (String, Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) } // 0 email, 1 code
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var sentMask by remember { mutableStateOf("") }
    var resendSec by remember { mutableStateOf(0) }
    LaunchedEffect(step) { if (step == 1) { resendSec = 60; while (resendSec > 0) { kotlinx.coroutines.delay(1000); resendSec-- } } }

    fun maskEmail(e: String): String {
        val at = e.indexOf('@')
        if (at <= 1) return e
        return e[0] + "***" + e.substring(at)
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(11.dp)).background(CaduceiColors.Brand), contentAlignment = Alignment.Center) {
                Text("C", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            }
            Spacer(Modifier.width(8.dp))
            Text("Caducei", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(Modifier.height(18.dp))
        Text(if (step == 0) "Ваш аккаунт" else "Проверьте почту", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(
            if (step == 0) "Вход и восстановление доступа" else "Мы отправили код на $sentMask. Введите его, чтобы подтвердить адрес.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp)
        )
        Spacer(Modifier.height(18.dp))

        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                if (step == 0) {
                    Box(modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Text("✉", fontSize = 22.sp) }
                    Spacer(Modifier.height(14.dp))
                    Text("Электронная почта", fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("Укажите адрес, чтобы получить одноразовый код. Письмо придёт с noreply@caducei.ru", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("Адрес электронной почты", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF706A77))
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = email, onValueChange = { email = it; error = null }, placeholder = { Text("name@example.com", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f)) }, singleLine = true, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface, cursorColor = MaterialTheme.colorScheme.primary, focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outline))
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (!email.contains("@")) { error = "Введите корректный email"; return@Button }
                            loading = true; error = null
                            scope.launch {
                                try {
                                    val r = api.sendCode(mapOf("email" to email.trim().lowercase()))
                                    sentMask = maskEmail(email.trim().lowercase())
                                    // DEBUG: если SMTP заблокирован, сервер вернет code в ответе — подставим сразу
                                    val debugCode = r["code"] as? String
                                    if (!debugCode.isNullOrBlank()) { code = debugCode; error = "DEBUG code: $debugCode" }
                                    step = 1
                                    resendSec = 60
                                } catch (e: Exception) { error = prettyAuthError(e) } finally { loading = false }
                            }
                        },
                        enabled = !loading && email.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CaduceiColors.Brand),
                        modifier = Modifier.fillMaxWidth().height(45.dp)
                    ) { Text(if (loading) "Отправка..." else "Получить код", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Text("Код действует 10 минут", fontSize = 9.sp, color = Color(0xFFAAA4AE), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                } else {
                    Box(modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Text("✉", fontSize = 22.sp) }
                    Spacer(Modifier.height(14.dp))
                    Text("Код из письма", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text("Письмо от noreply@caducei.ru. Проверьте папку Спам.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("Код (6 цифр)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF706A77))
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = code, onValueChange = { if (it.length <= 6) code = it.filter { c -> c.isDigit() }; error = null }, placeholder = { Text("••••••", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f)) }, singleLine = true, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface, cursorColor = MaterialTheme.colorScheme.primary, focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outline))
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (code.length < 4) { error = "Введите код из письма"; return@Button }
                            loading = true; error = null
                            scope.launch {
                                try {
                                    val res = api.verifyCode(mapOf("email" to email.trim().lowercase(), "code" to code.trim()))
                                    try { val crypto = CryptoManager(ctx); val pub = crypto.publicKey(); api.uploadPublicKey(mapOf("publicKey" to pub)) } catch (_: Exception) {}
                                    onLoggedIn(res.token, res.user.id)
                                } catch (e: Exception) { error = prettyAuthError(e) } finally { loading = false }
                            }
                        },
                        enabled = !loading && code.length >= 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CaduceiColors.Brand),
                        modifier = Modifier.fillMaxWidth().height(45.dp)
                    ) { Text(if (loading) "Проверка..." else "Подтвердить код", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(8.dp))
                    if (resendSec > 0) {
                        Text("Повторно запросить через 0:${String.format("%02d", resendSec)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    } else {
                        TextButton(onClick = {
                            loading = true; error = null
                            scope.launch {
                                try {
                                    val r = api.sendCode(mapOf("email" to email.trim().lowercase()))
                                    val debugCode = r["code"] as? String
                                    if (!debugCode.isNullOrBlank()) { code = debugCode }
                                    resendSec = 60; error = "Код отправлен повторно"
                                } catch (e: Exception) { error = prettyAuthError(e) } finally { loading = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Отправить код повторно", color = CaduceiColors.Brand, fontSize = 12.sp) }
                    }
                    TextButton(onClick = { step = 0; code = ""; error = null }) { Text("Изменить email", color = CaduceiColors.Brand, fontSize = 12.sp) }
                }

                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(color = Color(0xFFFFE9E9), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = Color(0xFFFF3B30), modifier = Modifier.size(26.dp)) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) } }
                            Spacer(Modifier.width(10.dp))
                            Text(error!!, color = Color(0xFF6B1A1A), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Продолжая, вы принимаете Условия использования и Политику конфиденциальности Caducei", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(24.dp))
    }
}

private fun prettyAuthError(e: Exception): String {
    val msg = (e as? HttpException)?.let { ex ->
        try { val body = ex.response()?.errorBody()?.string(); Regex("\"error\"\\s*:\\s*\"([^\"]+)\"").find(body ?: "")?.groupValues?.get(1) } catch (_: Exception) { null }
    } ?: e.message ?: ""
    val low = msg.lowercase()
    return when {
        "already taken" in low || "уже существует" in low -> "Такой email уже используется."
        "401" in msg || "unauthorized" in low || "неверный" in low || "просроченный" in low -> "Неверный или просроченный код. Запросите новый."
        msg.isBlank() -> "Нет соединения с сервером."
        else -> msg
    }
}
