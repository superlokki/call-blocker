package com.example.callblocker.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages the SQLCipher database encryption passphrase.
 *
 * A random 32-byte passphrase is generated once, encrypted with an AES-256-GCM key
 * stored in the Android Keystore, and persisted (encrypted) in SharedPreferences.
 * On subsequent launches the encrypted passphrase is decrypted via the Keystore key.
 *
 * If the Keystore key is invalidated (e.g. device factory reset, app data cleared),
 * decryption fails. In that case the corrupted prefs and database are deleted and a fresh
 * passphrase is generated — call history is lost but the app remains functional.
 */
object DatabaseKeyManager {

    private const val TAG = "CallBlocker"
    private const val KEYSTORE_ALIAS = "callblocker_db_key"
    private const val PREFS_NAME = "db_key_prefs"
    private const val PREFS_KEY_ENCRYPTED = "encrypted_passphrase"
    private const val PREFS_KEY_IV = "passphrase_iv"

    fun getPassphrase(context : Context) : ByteArray {
        val prefs = context.getSharedPreferences(PREFS_NAME , Context.MODE_PRIVATE)
        val encryptedBase64 = prefs.getString(PREFS_KEY_ENCRYPTED , null)
        val ivBase64 = prefs.getString(PREFS_KEY_IV , null)

        if (encryptedBase64 != null && ivBase64 != null) {
            try {
                return decrypt(
                    Base64.decode(encryptedBase64 , Base64.NO_WRAP) ,
                    Base64.decode(ivBase64 , Base64.NO_WRAP)
                )
            } catch (e : Exception) {
                when (e) {
                    is GeneralSecurityException , is IllegalArgumentException -> {
                        clearCorruptedPassphrase(context , prefs , e)
                    }

                    else -> throw e
                }
            }
        }

        val passphrase = generateRandomPassphrase()
        try {
            val (encrypted , iv) = encrypt(passphrase)
            prefs.edit {
                putString(PREFS_KEY_ENCRYPTED , Base64.encodeToString(encrypted , Base64.NO_WRAP))
                putString(PREFS_KEY_IV , Base64.encodeToString(iv , Base64.NO_WRAP))
            }
        } catch (e : GeneralSecurityException) {
            Log.e(
                TAG , "CRITICAL: Failed to encrypt DB passphrase — Keystore unavailable. " +
                        "Using ephemeral passphrase; data WILL BE LOST on next restart." , e
            )
        }

        return passphrase
    }

    private fun generateRandomPassphrase() : ByteArray {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes
    }

    private fun getOrCreateKeystoreKey() : SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        keyStore.getKey(KEYSTORE_ALIAS , null)?.let { return it as SecretKey }

        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS ,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        val keyGenerator =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES , "AndroidKeyStore")
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(data : ByteArray) : Pair<ByteArray , ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE , getOrCreateKeystoreKey())
        return Pair(cipher.doFinal(data) , cipher.iv)
    }

    private fun decrypt(encryptedData : ByteArray , iv : ByteArray) : ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE , getOrCreateKeystoreKey() , GCMParameterSpec(128 , iv))
        return cipher.doFinal(encryptedData)
    }

    private fun clearCorruptedPassphrase(
        context : Context ,
        prefs : android.content.SharedPreferences ,
        error : Exception
    ) {
        Log.e(
            TAG ,
            "Cannot recover DB passphrase (${error.javaClass.simpleName}). " +
                    "Clearing and regenerating." ,
            error
        )
        prefs.edit { clear() }
        context.deleteDatabase(AppDatabase.DB_NAME)
    }
}
