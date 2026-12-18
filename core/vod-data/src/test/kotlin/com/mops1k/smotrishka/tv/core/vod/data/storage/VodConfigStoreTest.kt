package com.mops1k.smotrishka.tv.core.vod.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.mops1k.smotrishka.tv.core.data.AesGcmSecretCipher
import com.mops1k.smotrishka.tv.core.data.SecretStore
import com.mops1k.smotrishka.tv.core.vod.domain.VodPortalStatus
import com.mops1k.smotrishka.tv.core.vod.domain.error.VodFailure
import com.mops1k.smotrishka.tv.core.vod.domain.model.VodPortalConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator

/**
 * TDD-спецификация хранилища подключения медиатеки: последнее успешное подключение
 * помнится по адресу и отпечатку ключа, а неудачная попытка его не затирает.
 */
class VodConfigStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var portalData: DataStore<Preferences>
    private lateinit var store: VodConfigStore

    @Before
    fun setUp() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        portalData = PreferenceDataStoreFactory.create(scope = scope) {
            File(tempFolder.root, "portal.preferences_pb")
        }
        val secretData: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) {
            File(tempFolder.root, "portal-secrets.preferences_pb")
        }
        store = VodConfigStore(portalData, SecretStore(secretData, AesGcmSecretCipher(key)))
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private val config = VodPortalConfig.from("http://portal.example/api/v1/", "key-A")!!
    private val otherConfig = VodPortalConfig.from("http://other.example/api/v1/", "key-B")!!

    @Test
    fun `успешное подключение запоминает url и отпечаток ключа`() = runTest {
        assertThat(store.lastConnectedIdentity()).isNull()

        store.saveConnected(config)

        val identity = store.lastConnectedIdentity()
        assertThat(identity).isNotNull()
        assertThat(identity!!.url).isEqualTo(config.url)
        assertThat(identity.keyFingerprint).isEqualTo(config.identity.keyFingerprint)
        assertThat(identity.keyFingerprint).doesNotContain("key-A")
        assertThat(otherConfig.identity.keyFingerprint).isNotEqualTo(identity.keyFingerprint)
    }

    @Test
    fun `неудачная проверка не затирает connected и идентичность`() = runTest {
        store.saveConnected(config)

        store.saveFailed(otherConfig, VodFailure.SubscriptionRequired)

        val status = store.status.first()
        assertThat(status).isInstanceOf(VodPortalStatus.Connected::class.java)
        assertThat((status as VodPortalStatus.Connected).config).isEqualTo(config)
        assertThat(store.lastConnectedIdentity()).isEqualTo(config.identity)
    }

    @Test
    fun `успешная смена портала меняет идентичность`() = runTest {
        store.saveConnected(config)
        val first = store.lastConnectedIdentity()

        store.saveConnected(otherConfig)

        val second = store.lastConnectedIdentity()
        assertThat(second).isEqualTo(otherConfig.identity)
        assertThat(second).isNotEqualTo(first)
        assertThat((store.status.first() as VodPortalStatus.Connected).config).isEqualTo(otherConfig)
    }

    @Test
    fun `отключение удаляет идентичность`() = runTest {
        store.saveConnected(config)

        store.clear()

        assertThat(store.lastConnectedIdentity()).isNull()
        assertThat(store.status.first()).isEqualTo(VodPortalStatus.NotConfigured)
    }

    @Test
    fun `идентичность старого подключения восстанавливается из Connected`() = runTest {
        store.saveConnected(config)
        portalData.edit { preferences ->
            preferences.remove(stringPreferencesKey("vod_portal_connected_url"))
            preferences.remove(stringPreferencesKey("vod_portal_connected_key_fingerprint"))
        }

        assertThat(store.lastConnectedIdentity()).isEqualTo(config.identity)
    }
}
