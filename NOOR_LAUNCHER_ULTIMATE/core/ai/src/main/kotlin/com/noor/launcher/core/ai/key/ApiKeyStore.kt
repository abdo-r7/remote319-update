package com.noor.launcher.core.ai.key

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Encrypts the API key at rest. */
interface KeyCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray

    /** Deletes the secret the key was sealed with, when the key is removed. */
    fun forget()
}

/**
 * AES-256-GCM with a key that never leaves the Android Keystore (in the phone's secure hardware
 * where it has some). The sealed form is `[1: version][1: IV length][IV][ciphertext + tag]`.
 */
class AndroidKeystoreCipher : KeyCipher {

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secret(create = true))
        val iv = cipher.iv
        return byteArrayOf(VERSION, iv.size.toByte()) + iv + cipher.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        require(sealed.size > 2 && sealed[0] == VERSION) { "unknown format" }
        val ivLength = sealed[1].toInt()
        require(ivLength in 12..16 && sealed.size > 2 + ivLength) { "bad IV" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val secret = secret(create = false) ?: error("no Keystore key")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, sealed, 2, ivLength))
        return cipher.doFinal(sealed, 2 + ivLength, sealed.size - 2 - ivLength)
    }

    override fun forget() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun secret(create: Boolean): SecretKey? {
        (keyStore().getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        if (!create) return null
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "noor_ai_api_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val VERSION: Byte = 1
    }
}

/** What NOOR knows about the stored key, for settings. */
sealed interface KeyStatus {
    data object None : KeyStatus

    /** A key is stored; [masked] shows its start and last four characters only. */
    data class Stored(val masked: String) : KeyStatus

    /** A key is stored but can't be decrypted (the Keystore lost its secret): add it again. */
    data object Unreadable : KeyStatus
}

/**
 * The user's Claude API key: entered by the user in NOOR AI's settings, never part of the app.
 * Kept encrypted ([KeyCipher]) in a file under `no_backup`, so it is never in a backup or on
 * another phone, and decrypted only to make a request.
 */
@Singleton
class ApiKeyStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cipher: KeyCipher,
) {
    private val lock = Mutex()
    private val file: File get() = File(context.noBackupFilesDir, FILE)
    private val _status = MutableStateFlow<KeyStatus?>(null)

    /** Null until first read. */
    val status: StateFlow<KeyStatus?> = _status.asStateFlow()

    /** The key, or null when there is none or it can't be read. */
    suspend fun read(): String? = lock.withLock { withContext(Dispatchers.IO) { load() } }

    /** Reads the key once so [status] is known. */
    suspend fun refresh() {
        read()
    }

    /** Stores [key] in place of any other. False if it doesn't look like an API key. */
    suspend fun save(key: String): Boolean {
        val clean = key.trim()
        if (!looksLikeKey(clean)) return false
        lock.withLock {
            withContext(Dispatchers.IO) {
                val sealed = cipher.encrypt(clean.toByteArray(Charsets.UTF_8))
                file.parentFile?.mkdirs()
                val temp = File(file.parentFile, "$FILE_NAME.tmp")
                temp.writeBytes(sealed)
                if (!temp.renameTo(file)) {
                    file.delete()
                    temp.renameTo(file)
                }
                _status.value = KeyStatus.Stored(mask(clean))
            }
        }
        return true
    }

    suspend fun clear() = lock.withLock {
        withContext(Dispatchers.IO) {
            file.delete()
            cipher.forget()
            _status.value = KeyStatus.None
        }
    }

    private fun load(): String? {
        val f = file
        if (!f.exists()) {
            _status.value = KeyStatus.None
            return null
        }
        val key = runCatching { cipher.decrypt(f.readBytes()).toString(Charsets.UTF_8) }.getOrNull()
        _status.value = if (key != null) KeyStatus.Stored(mask(key)) else KeyStatus.Unreadable
        return key
    }

    companion object {
        private const val FILE_NAME = "key.bin"
        private const val FILE = "ai/$FILE_NAME"
        private const val MIN_LENGTH = 20
        private const val MAX_LENGTH = 512

        /** Printable ASCII without spaces, of a key's length. The real check is the Test button. */
        fun looksLikeKey(key: String): Boolean =
            key.length in MIN_LENGTH..MAX_LENGTH && key.all { it in '!'..'~' }

        /** "sk-ant-…a1b2": enough to recognize a key, not to use it. */
        fun mask(key: String): String {
            val start = if (key.startsWith("sk-ant-")) "sk-ant-" else key.take(3)
            return start + "…" + key.takeLast(4)
        }
    }
}
