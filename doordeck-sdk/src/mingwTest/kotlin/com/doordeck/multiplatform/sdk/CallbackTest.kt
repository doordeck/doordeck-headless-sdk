package com.doordeck.multiplatform.sdk

import com.doordeck.multiplatform.sdk.model.data.FailedResultData
import com.doordeck.multiplatform.sdk.model.data.ResultData
import com.doordeck.multiplatform.sdk.util.fromJson
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.fail

internal val TestCallback: ResultCallback = staticCFunction(::testCallback)

/**
 * A [ResultCallback] that records the last result it received in [lastSyncResult] instead of suspending, for tests
 * that need to observe that a result was delivered before the call returned.
 */
internal val SyncResultCallback: ResultCallback = staticCFunction(::syncResultCallback)

internal var lastSyncResult: Pair<Long, String>? = null

private var pendingCallback: CompletableDeferred<Pair<Long, String>>? = null

internal fun testCallback(requestId: Long, data: CPointer<ByteVar>) {
    pendingCallback?.complete(requestId to data.toKString())
}

internal fun syncResultCallback(requestId: Long, data: CPointer<ByteVar>) {
    lastSyncResult = requestId to data.toKString()
}

/**
 * Runs [apiCall] and suspends until [TestCallback] delivers its result.
 *
 * It suspends rather than blocking the thread, so that the timeouts of the enclosing test (`withTimeout`, `runTest`)
 * can cancel the wait when a callback never arrives. A blocking wait would hide the hang from them and the test
 * would only end with `runTest`'s uncancellable `UncompletedCoroutinesError`.
 */
internal suspend inline fun <reified T> callbackApiCall(
    crossinline apiCall: () -> Unit
): T {
    val deferred = CompletableDeferred<Pair<Long, String>>().also { pendingCallback = it }
    try {
        apiCall()
        return deferred.await().second.fromJson<T>()
    } finally {
        pendingCallback = null
    }
}

/**
 * Runs [apiCall] with a fresh [requestId] and [TestCallback], suspends until the callback delivers its result and
 * checks that the result was tagged with that same request id.
 */
internal suspend inline fun <reified T> resultCallbackApiCall(
    requestId: Long = randomLong(1, Long.MAX_VALUE),
    crossinline apiCall: (requestId: Long, callback: ResultCallback) -> Unit
): T {
    val deferred = CompletableDeferred<Pair<Long, String>>().also { pendingCallback = it }
    try {
        apiCall(requestId, TestCallback)
        val (deliveredRequestId, json) = deferred.await()
        assertEquals(requestId, deliveredRequestId, "The result was delivered for another request")
        return json.fromJson<T>()
    } finally {
        pendingCallback = null
    }
}

/**
 * Dispatches [method] through [sdkCall] the way a host does and returns the decoded result.
 */
internal suspend inline fun <reified T> dispatch(method: String, args: String? = null): ResultData<T> =
    resultCallbackApiCall { requestId, callback -> sdkCall(method, args, requestId, callback) }

open class CallbackTest : IntegrationTest() {
    @BeforeTest fun resetCallback() {
        pendingCallback = null
        lastSyncResult = null
    }
}

internal inline fun <reified T> ResultData<T>.unwrap(): T {
    failure?.let { fail("API error [${it.exceptionType}]: ${it.exceptionMessage}") }
    val success = checkNotNull(success) { "Both success and failure were null" }
    val result = success.result
    @Suppress("UNCHECKED_CAST")
    return when {
        result != null -> result
        T::class == Unit::class -> Unit as T
        null is T -> null as T
        else -> fail("Expected ${T::class.simpleName} but success.result was null")
    }
}

internal fun <T> ResultData<T>.unwrapFailure(): FailedResultData {
    success?.let {
        fail("Expected failure but got success")
    }
    return checkNotNull(failure) {
        "Expected failure but both success and failure were null"
    }
}
