package com.sabri.recipes.data

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val KEYSTORE = "AndroidKeyStore"

/**
 * The [SecretStore] on the phone. Its preferences file is excluded from backups (see
 * res/xml/backup_rules.xml and data_extraction_rules.xml): what's in it can't be decrypted on another
 * phone anyway.
 */
fun secretStore(context: Context): SecretStore = SecretStore(
    file = PrefsSecretFile(context),
    keys = AndroidKeystore,
    pause = { SystemClock.sleep(SecretStore.PAUSE_MS) },
    log = { Log.w("SecretStore", it) },
)

private class PrefsSecretFile(context: Context) : SecretFile {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    override fun read(name: String): String? = prefs.getString(name, null)

    // commit, not apply: it tells whether it's really saved.
    override fun write(name: String, value: String?): Boolean =
        prefs.edit().run { if (value == null) remove(name) else putString(name, value) }.commit()
}

private object AndroidKeystore : SecretKeys {
    private fun open(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    override fun get(alias: String): SecretKey? = open().getKey(alias, null) as? SecretKey

    override fun create(alias: String): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun delete(alias: String) = open().deleteEntry(alias)
}
