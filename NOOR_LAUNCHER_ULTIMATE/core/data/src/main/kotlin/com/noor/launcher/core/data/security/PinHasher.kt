package com.noor.launcher.core.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.StoredPin
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * A secret mixed into every PIN hash that never leaves the phone, so a copied hash can't be
 * guessed on another machine: 10^6 PINs are few, and only this phone can try them.
 */
interface Pepper {
    fun apply(input: ByteArray): ByteArray
}

/**
 * HMAC-SHA256 with a key generated inside the Android Keystore (in the phone's secure hardware
 * where it has some). The key can be used, never read.
 */
class KeystorePepper : Pepper {
    override fun apply(input: ByteArray): ByteArray {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(secret())
        return mac.doFinal(input)
    }

    private fun secret(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, PROVIDER)
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
        return generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "noor_lock_pepper"
        const val ALGORITHM = "HmacSHA256"
    }
}

/**
 * Turns a NOOR PIN into what is stored: PBKDF2-HMAC-SHA256 over the PIN with a random salt, then
 * the [Pepper]. The PIN itself is never written anywhere. [iterations] is stored with each hash,
 * so it can rise later without breaking PINs set before.
 */
class PinHasher(
    private val pepper: Pepper,
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {
    fun hash(pin: String): StoredPin {
        require(isValid(pin)) { "a PIN is 4 or 6 digits" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return StoredPin(
            salt = encode(salt),
            hash = encode(derive(pin, salt, iterations)),
            iterations = iterations,
            length = pin.length,
        )
    }

    /** Compares in constant time; false for anything malformed or unreadable. */
    fun matches(pin: String, stored: StoredPin): Boolean = runCatching {
        if (pin.length != stored.length || !isValid(pin)) return false
        val expected = Base64.getDecoder().decode(stored.hash)
        MessageDigest.isEqual(derive(pin, Base64.getDecoder().decode(stored.salt), stored.iterations), expected)
    }.getOrDefault(false)

    private fun derive(pin: String, salt: ByteArray, rounds: Int): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, rounds, HASH_BITS)
        return try {
            pepper.apply(SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded)
        } finally {
            spec.clearPassword()
            chars.fill('0')
        }
    }

    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    companion object {
        const val DEFAULT_ITERATIONS = 60_000
        private const val KDF = "PBKDF2WithHmacSHA256"
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256

        fun isValid(pin: String): Boolean = pin.length in LockSettings.pinLengths && pin.all { it in '0'..'9' }
    }
}
