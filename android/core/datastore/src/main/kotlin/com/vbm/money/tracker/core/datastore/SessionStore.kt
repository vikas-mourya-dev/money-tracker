package com.vbm.money.tracker.core.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.vbm.money.tracker.core.model.Session
import com.vbm.money.tracker.core.model.SignedInUser
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** Encrypts small secrets such as tokens before they are written to disk. */
interface SecretCipher {
    fun encrypt(plain: String): String
    fun decrypt(sealed: String): String?
}

/** AES-GCM with a key that never leaves the Android Keystore. */
@Singleton
class KeystoreSecretCipher @Inject constructor() : SecretCipher {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    override fun decrypt(sealed: String): String? = runCatching {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "money_tracker_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SessionPreferences

/**
 * The signed-in session. Tokens are encrypted with [SecretCipher]; the file is excluded from
 * backups (see the app's backup rules), and a key lost on restore just means signing in again.
 */
@Singleton
class SessionStore @Inject constructor(
    @SessionPreferences private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {
    val session: Flow<Session?> = dataStore.data.map { prefs ->
        val sealed = prefs[SESSION] ?: return@map null
        cipher.decrypt(sealed)?.let(::decode)
    }

    suspend fun current(): Session? = session.first()

    suspend fun save(session: Session) = dataStore.edit { it[SESSION] = cipher.encrypt(encode(session)) }

    suspend fun clear() = dataStore.edit { it.remove(SESSION) }

    private companion object {
        val SESSION = stringPreferencesKey("session")
        const val SEP = "\u001f"

        fun encode(s: Session) = listOf(
            s.user.id.toString(), s.user.email, s.user.fullName.orEmpty(), s.user.emailVerified.toString(),
            s.accessToken, s.accessExpiresAt?.toString().orEmpty(), s.refreshToken, s.refreshExpiresAt?.toString().orEmpty(),
        ).joinToString(SEP)

        fun decode(text: String): Session? = runCatching {
            val p = text.split(SEP)
            Session(
                user = SignedInUser(UUID.fromString(p[0]), p[1], p[2].ifEmpty { null }, p[3].toBoolean()),
                accessToken = p[4],
                accessExpiresAt = p[5].toLongOrNull(),
                refreshToken = p[6],
                refreshExpiresAt = p[7].toLongOrNull(),
            )
        }.getOrNull()
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SessionModule {
    @Binds abstract fun cipher(impl: KeystoreSecretCipher): SecretCipher

    companion object {
        @Provides
        @Singleton
        @SessionPreferences
        fun sessionDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("session") }
    }
}
