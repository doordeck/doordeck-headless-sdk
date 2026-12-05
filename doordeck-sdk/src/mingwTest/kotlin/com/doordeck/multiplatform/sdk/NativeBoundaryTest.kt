package com.doordeck.multiplatform.sdk

import com.doordeck.multiplatform.sdk.TestConstants.TEST_ENVIRONMENT
import com.doordeck.multiplatform.sdk.TestConstants.TEST_MAIN_USER_EMAIL
import com.doordeck.multiplatform.sdk.TestConstants.TEST_MAIN_USER_PASSWORD
import com.doordeck.multiplatform.sdk.context.Context
import com.doordeck.multiplatform.sdk.exceptions.SdkException
import com.doordeck.multiplatform.sdk.lifecycle.Lifecycle
import com.doordeck.multiplatform.sdk.lifecycle.LifecycleState
import com.doordeck.multiplatform.sdk.model.data.EncodedKeyPair
import com.doordeck.multiplatform.sdk.model.data.LoginData
import com.doordeck.multiplatform.sdk.model.data.ResultData
import com.doordeck.multiplatform.sdk.model.data.SdkConfigData
import com.doordeck.multiplatform.sdk.model.responses.BasicTokenResponse
import com.doordeck.multiplatform.sdk.model.responses.BasicUserDetailsResponse
import com.doordeck.multiplatform.sdk.storage.SecureStorageKeys
import com.doordeck.multiplatform.sdk.storage.hostClearEntries
import com.doordeck.multiplatform.sdk.storage.hostGetEntry
import com.doordeck.multiplatform.sdk.storage.hostSecureStorage
import com.doordeck.multiplatform.sdk.storage.hostSetEntry
import com.doordeck.multiplatform.sdk.storage.hostStorageEntries
import com.doordeck.multiplatform.sdk.storage.sdkSetSecureStorage
import com.doordeck.multiplatform.sdk.util.Utils.encodeByteArrayToBase64
import com.doordeck.multiplatform.sdk.util.fromJson
import com.doordeck.multiplatform.sdk.util.toJson
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Exercises the exported entry points (`sdk_initialize`, `sdk_call`, `sdk_release`, `sdk_set_secure_storage`) the way
 * a host process uses them.
 */
class NativeBoundaryTest : CallbackTest() {

    @BeforeTest
    fun clearHostStorage() {
        hostSecureStorage = null
        hostStorageEntries.clear()
    }

    @AfterTest
    fun forgetHostStorage() {
        hostSecureStorage = null
    }

    @Test
    fun shouldReportUnknownArea() = runTest {
        // When
        val result = dispatch<Unit>("unknown.method")

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, SdkException::class.simpleName!!)
        assertEquals("Unknown method: unknown.method", failure.exceptionMessage)
    }

    @Test
    fun shouldReportUnknownMethod() = runTest {
        // When
        val result = dispatch<Unit>("account.unknown")

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, SdkException::class.simpleName!!)
        assertEquals("Unknown method: account.unknown", failure.exceptionMessage)
    }

    @Test
    fun shouldReportMissingArguments() = runTest {
        // When
        val result = dispatch<Unit>("accountless.login")

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, SdkException::class.simpleName!!)
        assertEquals("Missing arguments for accountless.login", failure.exceptionMessage)
    }

    @Test
    fun shouldReportInvalidArgumentsAsFailure() = runTest {
        // When
        val result = dispatch<Unit>("context.setApiEnvironment", "NOT_AN_ENVIRONMENT")

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, IllegalArgumentException::class.simpleName!!)
        assertEquals(TEST_ENVIRONMENT.name, dispatch<String>("context.getApiEnvironment").unwrap())
    }

    @Test
    fun shouldReportMalformedJsonAsFailure() = runTest {
        // When
        val result = dispatch<Unit>("context.setKeyPair", "not json")

        // Then
        result.unwrapFailure()
        assertNull(Context.getKeyPair())
    }

    @Test
    fun shouldCompleteSynchronousCallsBeforeReturning() = runTest {
        // Given
        val requestId = randomLong(1, Long.MAX_VALUE)
        val token = randomString()

        // When
        sdkCall("context.setCloudAuthToken", token, requestId, SyncResultCallback)

        // Then
        val (deliveredRequestId, json) = assertNotNull(lastSyncResult)
        assertEquals(requestId, deliveredRequestId)
        json.fromJson<ResultData<Unit>>().unwrap()
        assertEquals(token, dispatch<String?>("context.getCloudAuthToken").unwrap())
    }

    @Test
    fun shouldRoundTripContextValues() = runTest {
        // Given
        val token = randomString()
        val keyPair = EncodedKeyPair(
            publicKey = randomPublicKey().encodeByteArrayToBase64(),
            privateKey = randomPrivateKey().encodeByteArrayToBase64()
        )

        // When
        dispatch<Unit>("context.setCloudAuthToken", token).unwrap()
        dispatch<Unit>("context.setKeyPair", keyPair.toJson()).unwrap()

        // Then
        assertEquals(token, dispatch<String?>("context.getCloudAuthToken").unwrap())
        assertEquals(keyPair, dispatch<String?>("context.getKeyPair").unwrap()?.fromJson<EncodedKeyPair>())
        assertNull(dispatch<String?>("context.getUserEmail").unwrap())
    }

    @Test
    fun shouldDeliverEachResultToItsOwnRequest() = runTest {
        // Given
        val firstRequestId = randomLong(1, Long.MAX_VALUE / 2)
        val secondRequestId = randomLong(Long.MAX_VALUE / 2, Long.MAX_VALUE)
        val token = randomString()

        // When
        val first = resultCallbackApiCall<ResultData<Unit>>(firstRequestId) { requestId, callback ->
            sdkCall("context.setCloudAuthToken", token, requestId, callback)
        }
        val second = resultCallbackApiCall<ResultData<String?>>(secondRequestId) { requestId, callback ->
            sdkCall("context.getCloudAuthToken", null, requestId, callback)
        }

        // Then
        first.unwrap()
        assertEquals(token, second.unwrap())
    }

    @Test
    fun shouldRouteAsynchronousCalls() = runTest {
        // Given
        dispatch<BasicTokenResponse>(
            method = "accountless.login",
            args = LoginData(TEST_MAIN_USER_EMAIL, TEST_MAIN_USER_PASSWORD).toJson()
        ).unwrap()

        // When
        val response = dispatch<BasicUserDetailsResponse>("account.getUserDetails").unwrap()

        // Then
        assertEquals(TEST_MAIN_USER_EMAIL.lowercase(), response.email)
    }

    @Test
    fun shouldInitializeAndRelease() = runTest {
        // Given
        val config = SdkConfigData(
            apiEnvironment = TEST_ENVIRONMENT.name,
            cloudAuthToken = randomString(),
            cloudRefreshToken = randomString()
        )

        // When
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            sdkInitialize(config.toJson(), requestId, callback)
        }.unwrap()

        // Then
        assertEquals(LifecycleState.STARTED, Lifecycle.state)
        assertEquals(config.apiEnvironment, dispatch<String>("context.getApiEnvironment").unwrap())
        assertEquals(config.cloudAuthToken, dispatch<String?>("context.getCloudAuthToken").unwrap())
        assertEquals(config.cloudRefreshToken, dispatch<String?>("context.getCloudRefreshToken").unwrap())

        // When
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            sdkRelease(requestId, callback)
        }.unwrap()

        // Then
        assertEquals(LifecycleState.STOPPED, Lifecycle.state)
    }

    @Test
    fun shouldFailToInitializeTwice() = runTest {
        // Given
        val config = SdkConfigData(apiEnvironment = TEST_ENVIRONMENT.name).toJson()
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            sdkInitialize(config, requestId, callback)
        }.unwrap()

        // When
        val result = resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            sdkInitialize(config, requestId, callback)
        }

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, SdkException::class.simpleName!!)
        assertEquals(LifecycleState.STARTED, Lifecycle.state)
    }

    @Test
    fun shouldStoreContextInHostSecureStorage() = runTest {
        // Given
        val token = randomString()
        sdkSetSecureStorage(hostSetEntry, hostGetEntry, hostClearEntries)
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            sdkInitialize(SdkConfigData(apiEnvironment = TEST_ENVIRONMENT.name).toJson(), requestId, callback)
        }.unwrap()

        // When
        dispatch<Unit>("context.setCloudAuthToken", token).unwrap()

        // Then
        assertEquals(token, hostStorageEntries[SecureStorageKeys.CLOUD_AUTH_TOKEN])
        assertEquals(token, dispatch<String?>("context.getCloudAuthToken").unwrap())
    }

    @Test
    fun shouldUseTheHostSecureStorageForTheNextInitializationOnly() = runTest {
        // Given - an instance created with the host storage, then released
        val config = SdkConfigData(apiEnvironment = TEST_ENVIRONMENT.name).toJson()
        sdkSetSecureStorage(hostSetEntry, hostGetEntry, hostClearEntries)
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback -> sdkInitialize(config, requestId, callback) }.unwrap()
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback -> sdkRelease(requestId, callback) }.unwrap()

        // When - the next instance registers no storage
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback -> sdkInitialize(config, requestId, callback) }.unwrap()
        dispatch<Unit>("context.setCloudAuthToken", randomString()).unwrap()

        // Then - it does not inherit the previous one
        assertFalse { hostStorageEntries.containsKey(SecureStorageKeys.CLOUD_AUTH_TOKEN) }
    }

    @Test
    fun shouldKeepTheRunningInstanceStorageWhenASecondInitializationFails() = runTest {
        // Given - a running instance on the default storage
        val config = SdkConfigData(apiEnvironment = TEST_ENVIRONMENT.name).toJson()
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback -> sdkInitialize(config, requestId, callback) }.unwrap()

        // When - a second instance registers the host storage and is refused
        sdkSetSecureStorage(hostSetEntry, hostGetEntry, hostClearEntries)
        resultCallbackApiCall<ResultData<Unit>> { requestId, callback -> sdkInitialize(config, requestId, callback) }.unwrapFailure()
        val token = randomString()
        dispatch<Unit>("context.setCloudAuthToken", token).unwrap()

        // Then - the running instance still writes to its own storage
        assertFalse { hostStorageEntries.containsKey(SecureStorageKeys.CLOUD_AUTH_TOKEN) }
        assertEquals(token, dispatch<String?>("context.getCloudAuthToken").unwrap())
    }
}
