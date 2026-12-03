package com.doordeck.multiplatform.sdk.util

import com.doordeck.multiplatform.sdk.CallbackTest
import com.doordeck.multiplatform.sdk.SyncResultCallback
import com.doordeck.multiplatform.sdk.exceptions.SdkException
import com.doordeck.multiplatform.sdk.lastSyncResult
import com.doordeck.multiplatform.sdk.model.data.ResultData
import com.doordeck.multiplatform.sdk.randomLong
import com.doordeck.multiplatform.sdk.randomString
import com.doordeck.multiplatform.sdk.resultCallbackApiCall
import com.doordeck.multiplatform.sdk.unwrap
import com.doordeck.multiplatform.sdk.unwrapFailure
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MingwExtensionsTest : CallbackTest() {

    @Test
    fun shouldReplySuccess() = runTest {
        // Given
        val expectedResult = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<String>> { requestId, callback ->
            callback.reply(requestId) { expectedResult }
        }

        // Then
        assertEquals(expectedResult, result.unwrap())
    }

    @Test
    fun shouldReplyUnitAsEmptySuccess() = runTest {
        // When
        val result = resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            callback.reply(requestId) { }
        }

        // Then
        val success = assertNotNull(result.success)
        assertNull(success.result)
        assertNull(result.failure)
    }

    @Test
    fun shouldReplyNullAsEmptySuccess() = runTest {
        // When
        val result = resultCallbackApiCall<ResultData<String?>> { requestId, callback ->
            callback.reply<String?>(requestId) { null }
        }

        // Then
        assertNull(result.unwrap())
    }

    @Test
    fun shouldReplyFailure() = runTest {
        // Given
        val errorMessage = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<String>> { requestId, callback ->
            callback.reply<String>(requestId) { throw SdkException(errorMessage) }
        }

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, SdkException::class.simpleName!!)
        assertEquals(errorMessage, failure.exceptionMessage)
    }

    @Test
    fun shouldReplyBeforeReturning() = runTest {
        // Given
        val requestId = randomLong(1, Long.MAX_VALUE)
        val expectedResult = randomString()

        // When
        SyncResultCallback.reply(requestId) { expectedResult }

        // Then
        val (deliveredRequestId, json) = assertNotNull(lastSyncResult)
        assertEquals(requestId, deliveredRequestId)
        assertEquals(expectedResult, json.fromJson<ResultData<String>>().unwrap())
    }

    @Test
    fun shouldReplyAsyncSuccess() = runTest {
        // Given
        val expectedResult = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<String>> { requestId, callback ->
            callback.replyAsync(requestId) { expectedResult }
        }

        // Then
        assertEquals(expectedResult, result.unwrap())
    }

    @Test
    fun shouldReplyAsyncUnitAsEmptySuccess() = runTest {
        // When
        val result = resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            callback.replyAsync(requestId) { }
        }

        // Then
        assertEquals(Unit, result.unwrap())
    }

    @Test
    fun shouldReplyAsyncFailure() = runTest {
        // Given
        val errorMessage = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<String>> { requestId, callback ->
            callback.replyAsync<String>(requestId) { throw Exception(errorMessage) }
        }

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, Exception::class.simpleName!!)
        assertEquals(errorMessage, failure.exceptionMessage)
    }

    @Test
    fun shouldGuardAgainstEscapingExceptions() = runTest {
        // Given
        val errorMessage = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            callback.guard(requestId) { throw SdkException(errorMessage) }
        }

        // Then
        val failure = result.unwrapFailure()
        assertContains(failure.exceptionType, SdkException::class.simpleName!!)
        assertEquals(errorMessage, failure.exceptionMessage)
    }

    @Test
    fun shouldGuardWithoutInterferingWithReplies() = runTest {
        // Given
        val expectedResult = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<String>> { requestId, callback ->
            callback.guard(requestId) {
                callback.reply(requestId) { expectedResult }
            }
        }

        // Then
        assertEquals(expectedResult, result.unwrap())
    }

    @Test
    fun shouldFallBackToCauseMessage() = runTest {
        // Given
        val causeMessage = randomString()

        // When
        val result = resultCallbackApiCall<ResultData<Unit>> { requestId, callback ->
            callback.reply<Unit>(requestId) { throw Exception(null, IllegalStateException(causeMessage)) }
        }

        // Then
        assertEquals(causeMessage, result.unwrapFailure().exceptionMessage)
    }
}
