package com.sabri.recipes.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyStoreException
import java.security.ProviderException
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

private const val NAME = "gemini_api_key"
private const val ALIAS = "recipe_saver_secrets"

/** The saved Gemini key when the phone's Keystore fails, with a fake Keystore and real encryption. */
class SecretStoreTest {
    /** What's in the preferences file. */
    private class FakeFile : SecretFile {
        val values = mutableMapOf<String, String>()
        var writes = 0
        var diskFull = false
        override fun read(name: String) = values[name]
        override fun write(name: String, value: String?): Boolean {
            writes++
            if (value == null) values.remove(name) else values[name] = value
            return !diskFull
        }
    }

    /** Encrypts, but what it encrypted can't be decrypted with it. */
    private class NeverTheSame(private var bad: Int = Int.MAX_VALUE) : SecretKey {
        private var n = 0
        override fun getAlgorithm() = "AES"
        override fun getFormat() = "RAW"
        override fun getEncoded() = ByteArray(32) { if (n < bad) n.toByte() else 77 }.also { n++ }
    }

    private class FakeKeystore : SecretKeys {
        val keys = mutableMapOf<String, SecretKey>()
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()

        /** This many calls fail, then it works again. */
        var failures = 0
        var createFails: (alias: String) -> Boolean = { false }
        var onGet: () -> Unit = {}

        /** This many tries with the next new real key fail. */
        var weakLocks = 0
        private var next: Byte = 1

        private fun work() {
            if (failures > 0) {
                failures--
                throw KeyStoreException("the Keystore says no")
            }
        }

        override fun get(alias: String): SecretKey? { onGet(); work(); return keys[alias] }
        override fun create(alias: String): SecretKey {
            work()
            if (createFails(alias)) throw ProviderException("no new key")
            created += alias
            if (weakLocks > 0 && alias == ALIAS) return NeverTheSame(bad = 2 * weakLocks).also { keys[alias] = it }
            return SecretKeySpec(ByteArray(32) { next }, "AES").also { next++; keys[alias] = it }
        }
        override fun delete(alias: String) { work(); deleted += alias; keys.remove(alias) }
    }

    private val file = FakeFile()
    private val keystore = FakeKeystore()
    private var pauses = 0
    private val log = mutableListOf<String>()
    private val store = SecretStore(file, keystore, pause = { pauses++ }, log = { log += it })

    private fun read() = when (val secret = store.get(NAME)) {
        Secret.None -> "nothing stored"
        Secret.Unreadable -> "unreadable"
        is Secret.Value -> secret.text
    }

    /** The phone has "test-key" saved, and I look from here on. */
    private fun saved(): String {
        assertTrue(store.put(NAME, "test-key"))
        file.writes = 0
        keystore.created.clear()
        return file.values.getValue(NAME)
    }

    private fun assertUntouched(stored: String) {
        assertEquals(stored, file.values[NAME])
        assertEquals(0, file.writes)
        assertEquals(emptyList<String>(), keystore.created)
        assertEquals(emptyList<String>(), keystore.deleted)
    }

    // ── Reading ─────────────────────────────────────────────────────────────

    @Test fun savesAndReads() {
        assertEquals("nothing stored", read())
        saved()
        assertEquals("test-key", read())
        assertNotEquals("a new lock for every start", 0, keystore.keys.size)
        assertEquals(0, pauses)
    }

    @Test fun nothingStoredIsNotUnreadable() {
        keystore.failures = 100
        assertEquals("nothing stored", read())
        assertEquals("no Keystore needed", 100, keystore.failures)
    }

    @Test fun oneFailedReadLosesNothing() {
        val stored = saved()
        keystore.failures = 1
        assertEquals("test-key", read())
        assertUntouched(stored)
        assertEquals(1, pauses)
    }

    @Test fun failingEveryTimeIsUnreadableAndLaterItWorksAgain() {
        val stored = saved()
        keystore.failures = 100
        assertEquals("unreadable", read())
        assertEquals("three tries", 97, keystore.failures)
        assertEquals("at most 100 ms", 2, pauses)
        assertUntouched(stored)
        keystore.failures = 0
        assertEquals("test-key", read())
    }

    @Test fun aMissingLockIsUnreadableAndReadingMakesNoNewOne() {
        val stored = saved()
        val lock = keystore.keys.remove(ALIAS)!!
        assertEquals("unreadable", read())
        assertUntouched(stored)
        keystore.keys[ALIAS] = lock
        assertEquals("it was only missing for a moment", "test-key", read())
    }

    @Test fun aDamagedValueIsUnreadable() {
        val good = saved()
        for (damaged in listOf("", "not base64 !", "AAAA", good.dropLast(8), good.replaceRange(20, 22, if (good[20] == 'A') "BB" else "AA"))) {
            file.values[NAME] = damaged
            assertEquals(damaged, "unreadable", read())
            assertUntouched(damaged)
        }
    }

    @Test fun aKeySavedByAnOlderVersionStillReads() {
        // Written the way 0.8.2 does it: Base64 of the 12 byte IV and the AES-GCM result.
        val lock = SecretKeySpec(ByteArray(32) { 9 }, "AES")
        val iv = ByteArray(12) { it.toByte() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, lock, GCMParameterSpec(128, iv)) }
        file.values[NAME] = Base64.getEncoder().encodeToString(iv + cipher.doFinal("test-key".toByteArray()))
        keystore.keys[ALIAS] = lock
        assertEquals("test-key", read())
    }

    // ── Saving ──────────────────────────────────────────────────────────────

    @Test fun aFailedSaveLeavesTheOldKey() {
        val stored = saved()
        keystore.failures = 100
        assertFalse(store.put(NAME, "new-key"))
        keystore.failures = 0
        assertUntouched(stored)
        assertEquals("test-key", read())
    }

    @Test fun savingTriesAgain() {
        saved()
        keystore.failures = 2
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("new-key", read())
        assertEquals("the same lock", emptyList<String>(), keystore.created)
    }

    @Test fun aLockThatsBrokenForGoodIsReplacedWhenSaving() {
        saved()
        keystore.keys[ALIAS] = SecretKeySpec(ByteArray(5), "AES") // no cipher takes this one
        assertEquals("unreadable", read())
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("new-key", read())
        assertEquals("only the lock is left, nothing I tried with", setOf(ALIAS), keystore.keys.keys)
    }

    @Test fun aMissingLockIsReplacedWhenSaving() {
        saved()
        keystore.keys.clear()
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("new-key", read())
        assertEquals("tried again first", 2, pauses)
    }

    @Test fun theLockIsOnlyReplacedWhenTheKeystoreCanMakeNewOnes() {
        val stored = saved()
        val lock = keystore.keys.getValue(ALIAS)
        keystore.keys[ALIAS] = SecretKeySpec(ByteArray(5), "AES")
        keystore.createFails = { true }
        assertFalse(store.put(NAME, "new-key"))
        assertEquals(stored, file.values[NAME])
        assertFalse(ALIAS in keystore.deleted)
        // The broken lock was only broken for a while.
        keystore.keys[ALIAS] = lock
        assertEquals("test-key", read())
    }

    @Test fun aLockThatWorksAgainMeanwhileIsKept() {
        saved()
        keystore.failures = 3 // all tries fail, and then the Keystore is back
        assertTrue(store.put(NAME, "new-key"))
        assertFalse(ALIAS in keystore.created)
        assertEquals("new-key", read())
    }

    @Test fun aLockThatCantBeOverwrittenIsDeletedFirst() {
        saved()
        keystore.keys[ALIAS] = SecretKeySpec(ByteArray(5), "AES")
        keystore.createFails = { it == ALIAS && ALIAS in keystore.keys }
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("new-key", read())
    }

    @Test fun makingTheNewLockIsTriedAgainBeforeTheOldOneIsDeleted() {
        saved()
        keystore.keys[ALIAS] = SecretKeySpec(ByteArray(5), "AES")
        var fails = 2
        keystore.createFails = { it == ALIAS && fails-- > 0 }
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("new-key", read())
        assertFalse(ALIAS in keystore.deleted)
    }

    @Test fun theNewLockGetsMoreThanOneTry() {
        saved()
        keystore.keys[ALIAS] = SecretKeySpec(ByteArray(5), "AES")
        keystore.weakLocks = 1
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("new-key", read())
    }

    @Test fun aLockThatCanOnlyEncryptIsReplaced() {
        saved()
        keystore.keys[ALIAS] = NeverTheSame()
        assertTrue(store.put(NAME, "new-key"))
        assertEquals("saved means I can read it", "new-key", read())
    }

    @Test fun aFullDiskIsAFailedSave() {
        val stored = saved()
        file.diskFull = true
        assertFalse(store.put(NAME, "new-key"))
        assertEquals(stored, file.values[NAME])
        assertFalse(store.put(NAME, null))
        assertEquals("test-key", read())
    }

    @Test fun anEmptyValueDeletesAndNeedsNoKeystore() {
        saved()
        keystore.failures = 100
        assertTrue(store.put(NAME, ""))
        assertNull(file.values[NAME])
        assertEquals("nothing stored", read())
    }

    // ── At the same time ────────────────────────────────────────────────────

    @Test fun readsDontWaitForEachOther() {
        saved()
        val both = CountDownLatch(2)
        keystore.onGet = { both.countDown(); assertTrue("the other read is in here too", both.await(5, TimeUnit.SECONDS)) }
        val results = java.util.Collections.synchronizedList(mutableListOf<String>())
        List(2) { thread { results += read() } }.forEach { it.join() }
        assertEquals(listOf("test-key", "test-key"), results)
    }

    @Test fun readingWhileSavingGivesTheOldOrTheNewKey() {
        saved()
        val seen = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        val readers = List(4) { thread { repeat(200) { seen += read() } } }
        repeat(100) { assertTrue(store.put(NAME, if (it % 2 == 0) "new-key" else "test-key")) }
        readers.forEach { it.join() }
        assertEquals(emptySet<String>(), seen - setOf("test-key", "new-key"))
    }

    // ── The log ─────────────────────────────────────────────────────────────

    @Test fun theLogOnlyHasTheKindOfError() {
        val stored = saved()
        keystore.failures = 100
        read()
        store.put(NAME, "new-key")
        assertTrue(log.isNotEmpty())
        for (line in log) {
            assertTrue(line, "KeyStoreException" in line)
            for (secret in listOf("test-key", "new-key", stored, "the Keystore says no")) assertFalse(line, secret in line)
        }
        assertFalse("test-key" in Secret.Value("test-key").toString())
    }
}
