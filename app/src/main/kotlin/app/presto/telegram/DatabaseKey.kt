package app.presto.telegram

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The key TDLib encrypts its database with (the session, chats, messages): 32 random bytes, kept in
 * the app's preferences encrypted by an AES key that lives in the Android Keystore and never leaves it.
 */
internal object DatabaseKey {
    private const val ALIAS = "presto_tdlib_database"
    private const val FILE = "tdlib"
    private const val KEY = "database_key"
    private const val IV_SIZE = 12

    fun get(context: Context, databaseDirectory: File): ByteArray {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.let { saved ->
            runCatching { decrypt(saved) }.getOrNull()?.let { return it }
            // The Keystore lost its key (it happens after some resets): the database can't be opened
            // any more, so it goes, and the user links Telegram again.
            databaseDirectory.deleteRecursively()
        }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit(commit = true) { putString(KEY, encrypt(key)) }
        return key
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private fun encrypt(data: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(data), Base64.NO_WRAP)
    }

    private fun decrypt(saved: String): ByteArray {
        val bytes = Base64.decode(saved, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        return cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
    }
}
