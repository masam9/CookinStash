package com.sabri.recipes.data

import java.util.Base64
import java.util.concurrent.locks.ReentrantReadWriteLock
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.read
import kotlin.concurrent.write

/** What reading a saved credential gives. */
sealed interface Secret {
    /** Nothing is saved. */
    data object None : Secret

    /** Something is saved, but the phone can't decrypt it, maybe only right now. */
    data object Unreadable : Secret

    /** On purpose not a data class: [text] must not end up in a log by printing this. */
    class Value(val text: String) : Secret
}

/** Where the encrypted values are. */
interface SecretFile {
    fun read(name: String): String?

    /** Null removes it. False: it's not on the disk. */
    fun write(name: String, value: String?): Boolean
}

/** The phone's Keystore: AES keys that never leave it. Every call can throw, also only for a moment. */
interface SecretKeys {
    /** Null when there's no such key. */
    fun get(alias: String): SecretKey?

    /** A new key; one with the same name is replaced. */
    fun create(alias: String): SecretKey
    fun delete(alias: String)
}

/**
 * Small encrypted key/value store for credentials (the Gemini API key).
 *
 * Values are encrypted with AES-256-GCM using a key that lives in the Android Keystore, so the key
 * material never leaves the phone's secure hardware, and [file] only holds ciphertext: Base64 of the
 * IV and the encrypted value.
 *
 * The Keystore can fail for a moment and work again right after. So everything is tried [TRIES] times,
 * reading never changes anything, and a save that fails leaves the old value as it was. [log] only
 * gets the kind of error, never a value.
 */
class SecretStore(
    private val file: SecretFile,
    private val keys: SecretKeys,
    /** Waits before the next try, [PAUSE_MS]. */
    private val pause: () -> Unit,
    private val log: (String) -> Unit,
) {
    // Reads don't wait for each other: the settings read on the main thread, maybe during an import.
    private val lock = ReentrantReadWriteLock()

    fun get(name: String): Secret = lock.read {
        val stored = file.read(name) ?: return Secret.None
        val bytes = runCatching { Base64.getDecoder().decode(stored) }.getOrNull()
        if (bytes == null || bytes.size <= IV_BYTES) {
            log("the saved value is damaged")
            return Secret.Unreadable
        }
        val text = attempt("read") { decrypt(bytes, keys.get(ALIAS) ?: throw NoKeystoreKey()) }
        return if (text == null) Secret.Unreadable else Secret.Value(text)
    }

    /**
     * Saves [value]; empty or null deletes what's saved. False: it isn't saved, and the old value is
     * still there. It can be read as before, except when its Keystore key was broken and had to be
     * replaced ([encryptAnew]).
     */
    fun put(name: String, value: String?): Boolean = lock.write {
        val old = file.read(name)
        val encrypted = if (value.isNullOrEmpty()) null else {
            attempt("save") {
                // Something is saved, but its key isn't there: maybe it's back in a moment.
                encrypt(value, keys.get(ALIAS) ?: if (old == null) keys.create(ALIAS) else throw NoKeystoreKey())
            } ?: encryptAnew(value) ?: return false
        }
        if (file.write(name, encrypted)) return true
        log("couldn't write the file")
        file.write(name, old)
        return false
    }

    /**
     * The Keystore key can't be used, and trying again didn't help. The old value is being replaced
     * anyway, so a new Keystore key may take its place: otherwise I could never save a key again.
     *
     * That makes the old value unreadable for good, so first a key that's only for trying shows that the
     * Keystore works at all, and then the old one gets a last chance.
     */
    private fun encryptAnew(value: String): String? = try {
        try {
            encrypt("test", keys.create(TRY_ALIAS))
        } finally {
            runCatching { keys.delete(TRY_ALIAS) }
        }
        val old = runCatching { keys.get(ALIAS)?.let { encrypt(value, it) } }.getOrNull()
        old ?: run {
            // Making a new one replaces the old one. It's only deleted first when that doesn't work.
            val key = attempt("replace the Keystore key") { keys.create(ALIAS) } ?: run {
                keys.delete(ALIAS)
                attempt("make a new Keystore key") { keys.create(ALIAS) }
            }
            key?.let {
                log("replaced the Keystore key")
                attempt("save with the new Keystore key") { encrypt(value, it) }
            }
        }
    } catch (e: Exception) {
        log("couldn't replace the Keystore key (${e.javaClass.simpleName})")
        null
    }

    /** [block], up to [TRIES] times. Null when it failed every time. */
    private fun <T : Any> attempt(what: String, block: () -> T): T? {
        repeat(TRIES) { n ->
            if (n > 0) pause()
            try {
                return block()
            } catch (e: Exception) {
                // Only the kind of error: its text could be anything.
                log("couldn't $what, try ${n + 1} (${e.javaClass.simpleName})")
            }
        }
        return null
    }

    /** Also reads it back: a key that can only encrypt must not count as saved. */
    private fun encrypt(value: String, key: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key) // Keystore picks a fresh random IV
        val iv = cipher.iv
        check(iv.size == IV_BYTES)
        val bytes = iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        check(decrypt(bytes, key) == value)
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun decrypt(bytes: ByteArray, key: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }

    private class NoKeystoreKey : Exception()

    companion object {
        const val TRIES = 3

        /** Settings read the key on the main thread, so all tries together wait only twice this long. */
        const val PAUSE_MS = 50L

        // Keeps the old app name on purpose: this names the key in the Android Keystore. A new name
        // would be a new key, and the saved Gemini API key could no longer be decrypted.
        private const val ALIAS = "recipe_saver_secrets"

        /** Only there for a moment, to see whether the Keystore works. */
        private const val TRY_ALIAS = "recipe_saver_try"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}
