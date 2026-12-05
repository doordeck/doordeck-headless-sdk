package com.doordeck.multiplatform.sdk.storage

import com.doordeck.multiplatform.sdk.randomByteArray
import com.doordeck.multiplatform.sdk.randomEmail
import com.doordeck.multiplatform.sdk.randomString
import com.doordeck.multiplatform.sdk.randomUuidString
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MingwSecureStorageTest {

    private lateinit var storage: MingwSecureStorage

    @BeforeTest
    fun setUp() {
        hostStorageEntries.clear()
        storage = MingwSecureStorage(
            setEntryCp = hostSetEntry,
            getEntryCp = hostGetEntry,
            clearEntriesCp = hostClearEntries
        )
    }

    @Test
    fun shouldStoreAndRetrieveCloudAuthToken() = runTest {
        // Given
        val token = randomString()

        // When
        storage.addCloudAuthToken(token)

        // Then
        assertEquals(token, storage.getCloudAuthToken())
    }

    @Test
    fun shouldRemoveCloudAuthToken() = runTest {
        // Given
        val token = randomString()
        storage.addCloudAuthToken(token)

        // When
        storage.addCloudAuthToken(null)

        // Then
        assertNull(storage.getCloudAuthToken())
    }

    @Test
    fun shouldReturnNullForMissingCloudAuthToken() = runTest {
        assertNull(storage.getCloudAuthToken())
    }

    @Test
    fun shouldStoreAndRetrieveCloudRefreshToken() = runTest {
        // Given
        val token = randomString()

        // When
        storage.addCloudRefreshToken(token)

        // Then
        assertEquals(token, storage.getCloudRefreshToken())
    }

    @Test
    fun shouldRemoveCloudRefreshToken() = runTest {
        // Given
        val token = randomString()
        storage.addCloudRefreshToken(token)

        // When
        storage.addCloudRefreshToken(null)

        // Then
        assertNull(storage.getCloudRefreshToken())
    }

    @Test
    fun shouldReturnNullForMissingCloudRefreshToken() = runTest {
        assertNull(storage.getCloudRefreshToken())
    }

    @Test
    fun shouldStoreAndRetrieveFusionAuthToken() = runTest {
        // Given
        val token = randomString()

        // When
        storage.addFusionAuthToken(token)

        // Then
        assertEquals(token, storage.getFusionAuthToken())
    }

    @Test
    fun shouldReturnNullForMissingFusionAuthToken() = runTest {
        assertNull(storage.getFusionAuthToken())
    }

    @Test
    fun shouldStoreAndRetrievePublicKey() = runTest {
        // Given
        val key = randomByteArray()

        // When
        storage.addPublicKey(key)

        // Then
        assertContentEquals(key, storage.getPublicKey())
    }

    @Test
    fun shouldReturnNullForMissingPublicKey() = runTest {
        assertNull(storage.getPublicKey())
    }

    @Test
    fun shouldStoreAndRetrievePrivateKey() = runTest {
        // Given
        val key = randomByteArray()

        // When
        storage.addPrivateKey(key)

        // Then
        assertContentEquals(key, storage.getPrivateKey())
    }

    @Test
    fun shouldReturnNullForMissingPrivateKey() = runTest {
        assertNull(storage.getPrivateKey())
    }

    @Test
    fun shouldStoreAndRetrieveKeyPairVerified() = runTest {
        // Given
        val key = randomByteArray()

        // When
        storage.setKeyPairVerified(key)

        // Then
        assertContentEquals(key, storage.getKeyPairVerified())
    }

    @Test
    fun shouldStoreNullKeyPairVerified() = runTest {
        // Given
        val key = randomByteArray()
        storage.setKeyPairVerified(key)

        // When
        storage.setKeyPairVerified(null)

        // Then
        assertNull(storage.getKeyPairVerified())
    }

    @Test
    fun shouldReturnNullForMissingKeyPairVerified() = runTest {
        assertNull(storage.getKeyPairVerified())
    }

    @Test
    fun shouldStoreAndRetrieveUserId() = runTest {
        // Given
        val userId = randomUuidString()

        // When
        storage.addUserId(userId)

        // Then
        assertEquals(userId, storage.getUserId())
    }

    @Test
    fun shouldReturnNullForMissingUserId() = runTest {
        assertNull(storage.getUserId())
    }

    @Test
    fun shouldStoreAndRetrieveUserEmail() = runTest {
        // Given
        val email = randomEmail()

        // When
        storage.addUserEmail(email)

        // Then
        assertEquals(email, storage.getUserEmail())
    }

    @Test
    fun shouldReturnNullForMissingUserEmail() = runTest {
        assertNull(storage.getUserEmail())
    }

    @Test
    fun shouldStoreAndRetrieveCertificateChain() = runTest {
        // Given
        val chain = listOf(randomString(), randomString(), randomString())

        // When
        storage.addCertificateChain(chain)

        // Then
        assertEquals(chain, storage.getCertificateChain())
    }

    @Test
    fun shouldReturnNullForMissingCertificateChain() = runTest {
        assertNull(storage.getCertificateChain())
    }

    @Test
    fun shouldStoreAndRetrieveEmptyValue() = runTest {
        // Given
        val email = ""

        // When
        storage.addUserEmail(email)

        // Then
        assertEquals(email, storage.getUserEmail())
    }

    @Test
    fun shouldStoreAndRetrieveNonAsciiValue() = runTest {
        // Given
        val email = "jürgen.müller@dööördeck.com"

        // When
        storage.addUserEmail(email)

        // Then
        assertEquals(email, storage.getUserEmail())
    }

    @Test
    fun shouldClearAllData() = runTest {
        // Given
        storage.addCloudAuthToken(randomString())
        storage.addCloudRefreshToken(randomString())
        storage.addFusionAuthToken(randomString())
        storage.addPublicKey(randomByteArray())
        storage.addPrivateKey(randomByteArray())
        storage.setKeyPairVerified(randomByteArray())
        storage.addUserId(randomUuidString())
        storage.addUserEmail(randomEmail())
        storage.addCertificateChain(listOf(randomString()))

        // When
        storage.clear()

        // Then
        assertNull(storage.getCloudAuthToken())
        assertNull(storage.getCloudRefreshToken())
        assertNull(storage.getFusionAuthToken())
        assertNull(storage.getPublicKey())
        assertNull(storage.getPrivateKey())
        assertNull(storage.getKeyPairVerified())
        assertNull(storage.getUserId())
        assertNull(storage.getUserEmail())
        assertNull(storage.getCertificateChain())
    }

    @Test
    fun shouldOverwriteExistingValues() = runTest {
        // Given
        val firstToken = randomString()
        val secondToken = randomString()

        // When
        storage.addCloudAuthToken(firstToken)
        storage.addCloudAuthToken(secondToken)

        // Then
        assertEquals(secondToken, storage.getCloudAuthToken())
    }

    @Test
    fun shouldStoreEntriesUnderTheAgreedKeys() = runTest {
        // Given
        val publicKey = randomByteArray()
        val privateKey = randomByteArray()
        val verifiedKey = randomByteArray()

        // When
        storage.addPublicKey(publicKey)
        storage.addPrivateKey(privateKey)
        storage.setKeyPairVerified(verifiedKey)

        // Then
        assertTrue { hostStorageEntries[SecureStorageKeys.PUBLIC_KEY]!!.isNotEmpty() }
        assertTrue { hostStorageEntries[SecureStorageKeys.PRIVATE_KEY]!!.isNotEmpty() }
        assertTrue { hostStorageEntries[SecureStorageKeys.KEY_PAIR_VERIFIED]!!.isNotEmpty() }
        assertContentEquals(publicKey, storage.getPublicKey())
        assertContentEquals(privateKey, storage.getPrivateKey())
        assertContentEquals(verifiedKey, storage.getKeyPairVerified())
    }
}
