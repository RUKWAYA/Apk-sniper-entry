package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing sensitive broker passwords
 * and EA pairing tokens locally without ever persisting plaintext passwords to disk or Firestore.
 */
class SecureCredentialVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    fun generateEaPairingToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "se_$hex"
    }

    fun sha256Prefixed(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return "sha256_" + digest.joinToString("") { "%02x".format(it) }
    }

    fun computeCredentialFingerprint(accountLogin: String, brokerServer: String, password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${accountLogin.trim()}|${brokerServer.trim()}|$password".toByteArray(Charsets.UTF_8))
        return "fp_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun storeAccountSecrets(accountId: String, brokerPassword: String, rawEaToken: String) {
        if (brokerPassword.isNotBlank()) {
            encryptAndSave(KEY_PASS_PREFIX + accountId, brokerPassword)
        }
        if (rawEaToken.isNotBlank()) {
            encryptAndSave(KEY_TOKEN_PREFIX + accountId, rawEaToken)
        }
    }

    fun saveEaToken(accountId: String, rawEaToken: String) {
        encryptAndSave(KEY_TOKEN_PREFIX + accountId, rawEaToken)
    }

    fun getEaToken(accountId: String): String? = decrypt(KEY_TOKEN_PREFIX + accountId)

    fun hasSavedPassword(accountId: String): Boolean = prefs.contains(KEY_PASS_PREFIX + accountId)

    fun clearAccountSecrets(accountId: String) {
        prefs.edit()
            .remove(KEY_PASS_PREFIX + accountId)
            .remove(KEY_TOKEN_PREFIX + accountId)
            .apply()
    }

    fun clearBrokerPasswordOnly(accountId: String) {
        prefs.edit().remove(KEY_PASS_PREFIX + accountId).apply()
    }

    private fun encryptAndSave(key: String, plainText: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val encoded = Base64.encodeToString(iv + cipherBytes, Base64.NO_WRAP)
            prefs.edit().putString(key, encoded).apply()
        }
    }

    private fun decrypt(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LEN) return null
            val iv = combined.copyOfRange(0, GCM_IV_LEN)
            val cipherBytes = combined.copyOfRange(GCM_IV_LEN, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val PREFS_NAME = "sniper_entry_keystore_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "sniper_entry_broker_vault_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LEN = 12
        private const val KEY_PASS_PREFIX = "enc_pass_"
        private const val KEY_TOKEN_PREFIX = "enc_token_"
    }
}
