package app.caroule.account.adapter.outbound

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.account.port.AccountStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * [AccountStore] in SharedPreferences. The token is encrypted with an AES key kept in the Android Keystore, so it
 * is never stored in clear text on the phone.
 */
class SharedPreferencesAccountStore(context: Context) : AccountStore {
    private val sharedPreferences = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    override fun load(): Account? {
        val encrypted = sharedPreferences.getString(KEY_TOKEN, null) ?: return null
        val token = runCatching { TokenCipher.decrypt(encrypted) }.getOrNull() ?: return null
        val user = User(
            sharedPreferences.getInt(KEY_USER_ID, 0),
            sharedPreferences.getString(KEY_EMAIL, null) ?: return null,
            sharedPreferences.getString(KEY_FIRST_NAME, null) ?: return null,
        )
        return Account(token, user)
    }

    override fun save(account: Account) {
        sharedPreferences.edit(commit = true) {
            putString(KEY_TOKEN, TokenCipher.encrypt(account.token))
            putInt(KEY_USER_ID, account.user.id)
            putString(KEY_EMAIL, account.user.email)
            putString(KEY_FIRST_NAME, account.user.firstName)
        }
    }

    override fun clear() {
        sharedPreferences.edit(commit = true) { clear() }
    }

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EMAIL = "email"
        const val KEY_FIRST_NAME = "first_name"
    }
}

private object TokenCipher {
    private const val KEY_ALIAS = "caroule_token"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = cipher.iv + cipher.doFinal(plain.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val data = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, data, 0, IV_SIZE))
        }
        return String(cipher.doFinal(data, IV_SIZE, data.size - IV_SIZE))
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }
}
