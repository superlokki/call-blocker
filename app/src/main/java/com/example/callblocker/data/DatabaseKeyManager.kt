package com.example.callblocker.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object DatabaseKeyManager {

    private const val TAG = "CallBlocker"
    private const val KEYSTORE_ALIAS = "callblocker_db_key"
    private const val PREFS_NAME = "db_key_prefs"
    private const val PREFS_KEY_ENCRYPTED = "encrypted_passphrase"
    private const val PREFS_KEY_IV = "passphrase_iv"

    fun getPassphrase(context: android.content.Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val encryptedBase64 = prefs.getString(PREFS_KEY_ENCRYPTED, null)
        val ivBase64 = prefs.getString(PREFS_KEY_IV, null)

        if (encryptedBase64 != null && ivBase64 != null) {
            return decrypt(
                android.util.Base64.decode(encryptedBase64, android.util.Base64.NO_WRAP),
                android.util.Base64.decode(ivBase64, android.util.Base64.NO_WRAP)
            )
        }

        val passphrase = generateRandomPassphrase()
        val (encrypted, iv) = encrypt(passphrase)

        prefs.edit {
            putString(PREFS_KEY_ENCRYPTED, android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP))
            putString(PREFS_KEY_IV, android.util.Base64.encodeToString(iv, android.util.Base64.NO_WRAP))
        }

        return passphrase
    }

    private fun generateRandomPassphrase(): ByteArray {
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        return bytes
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        keyStore.getKey(KEYSTORE_ALIAS, null)?.let { return it as SecretKey }

        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(data: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        return Pair(cipher.doFinal(data), cipher.iv)
    }

    private fun decrypt(encryptedData: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encryptedData)
    }
}
