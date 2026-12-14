package com.messenger.app.data.local

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.*
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.cryptoDs by preferencesDataStore("crypto")

/**
 * E2E: RSA-2048 для обмена AES-ключом чата + AES-GCM для сообщений.
 * Упрощённая модель как в Telegram Secret Chat: один AES-ключ на чат, зашифрован публичными ключами участников.
 * Сервер хранит только публичные ключи и уже зашифрованный текст — расшифровать может только владелец приватного ключа.
 */
class CryptoManager(private val ctx: Context) {

    private val PRIVATE = stringPreferencesKey("rsa_private")
    private val PUBLIC = stringPreferencesKey("rsa_public")

    suspend fun ensureKeyPair(): Pair<String,String> {
        val prefs = ctx.cryptoDs.data.first()
        val pub = prefs[PUBLIC]; val priv = prefs[PRIVATE]
        if (pub != null && priv != null) return pub to priv
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val kp = kpg.generateKeyPair()
        val pubB64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        val privB64 = Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP)
        ctx.cryptoDs.edit { it[PUBLIC]=pubB64; it[PRIVATE]=privB64 }
        return pubB64 to privB64
    }

    suspend fun publicKey(): String = ensureKeyPair().first
    private suspend fun privateKey(): String = ensureKeyPair().second

    // AES ключ чата -> зашифровать RSA
    fun rsaEncrypt(plainB64Key: String, publicB64: String): String {
        val pub = KeyFactory.getInstance("RSA").generatePublic(java.security.spec.X509EncodedKeySpec(Base64.decode(publicB64, Base64.NO_WRAP)))
        val c = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
        c.init(Cipher.ENCRYPT_MODE, pub)
        return Base64.encodeToString(c.doFinal(Base64.decode(plainB64Key, Base64.NO_WRAP)), Base64.NO_WRAP)
    }
    suspend fun rsaDecrypt(cipherB64: String): String {
        val priv = KeyFactory.getInstance("RSA").generatePrivate(java.security.spec.PKCS8EncodedKeySpec(Base64.decode(privateKey(), Base64.NO_WRAP)))
        val c = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
        c.init(Cipher.DECRYPT_MODE, priv)
        return Base64.encodeToString(c.doFinal(Base64.decode(cipherB64, Base64.NO_WRAP)), Base64.NO_WRAP)
    }

    fun generateAesKey(): String {
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        return Base64.encodeToString(kg.generateKey().encoded, Base64.NO_WRAP)
    }

    // Сообщения: AES/GCM/NoPadding, iv 12 байт префикс
    fun aesEncrypt(plain: String, aesB64: String): String {
        val key = SecretKeySpec(Base64.decode(aesB64, Base64.NO_WRAP), "AES")
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        val ct = c.doFinal(plain.toByteArray())
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }
    fun aesDecrypt(cipherB64: String, aesB64: String): String {
        val raw = Base64.decode(cipherB64, Base64.NO_WRAP)
        val iv = raw.sliceArray(0 until 12); val ct = raw.sliceArray(12 until raw.size)
        val key = SecretKeySpec(Base64.decode(aesB64, Base64.NO_WRAP), "AES")
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        return String(c.doFinal(ct))
    }

    // хранение AES ключа чата локально
    private fun chatKeyPref(chatId: Int) = stringPreferencesKey("chat_aes_$chatId")
    suspend fun saveChatKey(chatId: Int, aesB64: String) { ctx.cryptoDs.edit { it[chatKeyPref(chatId)] = aesB64 } }
    suspend fun getChatKey(chatId: Int): String? = ctx.cryptoDs.data.first()[chatKeyPref(chatId)]
}
