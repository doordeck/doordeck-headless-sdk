package com.doordeck.multiplatform.sdk

import com.doordeck.multiplatform.sdk.model.data.FailedResultData
import com.doordeck.multiplatform.sdk.model.data.ResultData
import com.doordeck.multiplatform.sdk.util.fromJson
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalAtomicApi::class)
internal val TestCallback: ResultCallback = staticCFunction(::testCallback)

/**
 * A [ResultCallback] that records the last result it received in [lastSyncResult] instead of suspending, for tests
 * that need to observe that a result was delivered before the call returned.
 */
internal val SyncResultCallback: ResultCallback = staticCFunction(::syncResultCallback)

internal var lastSyncResult: Pair<Long, String>? = null

/**
 * The call currently awaited by [callbackApiCall] or [resultCallbackApiCall].
 */
@OptIn(ExperimentalAtomicApi::class)
private val pendingCallback = AtomicReference<CompletableDeferred<Pair<Long, String>>?>(null)

/**
 * A call whose awaiting side gave up (a timeout cancelled the test body) while the SDK request was still running.
 * The SDK runs the request on `GlobalScope`, so it cannot be cancelled from here and its callback will still fire.
 * Until it does, the harness refuses to start another call: `TestCallback` cannot tell results apart (every test
 * calls the API with the default request id), so a straggler would otherwise be delivered to the next call that
 * happens to be waiting, even one in a later test.
 */
@OptIn(ExperimentalAtomicApi::class)
private val abandonedCallback = AtomicReference<CompletableDeferred<Pair<Long, String>>?>(null)

/**
 * Upper bound for waiting on an abandoned call. The SDK HTTP clients time out after 60 s, so a straggler always
 * arrives within that; anything longer means a request that will never complete, which is reported instead of being
 * waited on forever.
 */
private val ABANDONED_CALLBACK_TIMEOUT: Duration = 2.minutes

@OptIn(ExperimentalAtomicApi::class)
internal fun testCallback(requestId: Long, data: CPointer<ByteVar>) {
    (pendingCallback.load() ?: abandonedCallback.load())?.complete(requestId to data.toKString())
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
): T = awaitCallback { apiCall() }.second.fromJson<T>()

/**
 * Runs [apiCall] with a fresh [requestId] and [TestCallback], suspends until the callback delivers its result and
 * checks that the result was tagged with that same request id.
 */
internal suspend inline fun <reified T> resultCallbackApiCall(
    requestId: Long = randomLong(1, Long.MAX_VALUE),
    crossinline apiCall: (requestId: Long, callback: ResultCallback) -> Unit
): T {
    val (deliveredRequestId, json) = awaitCallback { apiCall(requestId, TestCallback) }
    assertEquals(requestId, deliveredRequestId, "The result was delivered for another request")
    return json.fromJson<T>()
}

/**
 * Starts [apiCall] once no abandoned call is outstanding and suspends until [TestCallback] delivers a result.
 *
 * If the wait is cancelled before the result arrives, the call is kept as the abandoned one so that its late callback
 * is routed to it and never to the next call. The next call, or the next test through [CallbackTest.resetCallback],
 * then waits for that straggler before starting.
 */
@OptIn(ExperimentalAtomicApi::class)
internal suspend fun awaitCallback(apiCall: () -> Unit): Pair<Long, String> {
    abandonedCallback.load()?.let { straggler ->
        straggler.await()
        abandonedCallback.store(null)
    }
    val deferred = CompletableDeferred<Pair<Long, String>>().also { pendingCallback.store(it) }
    var requestStarted = false
    try {
        apiCall()
        requestStarted = true
        return deferred.await()
    } finally {
        pendingCallback.store(null)
        // A call that failed before reaching the SDK has no request running, so nothing can arrive for it
        if (requestStarted && !deferred.isCompleted) {
            abandonedCallback.store(deferred)
        }
    }
}

/**
 * Dispatches [method] through [sdkCall] the way a host does and returns the decoded result.
 */
internal suspend inline fun <reified T> dispatch(method: String, args: String? = null): ResultData<T> =
    resultCallbackApiCall { requestId, callback -> sdkCall(method, args, requestId, callback) }

open class CallbackTest : IntegrationTest() {
    /**
     * Waits for the straggler of a call the previous test abandoned, so that it cannot be delivered to this test.
     * This blocks outside the test body on purpose: the wait must not count against the `runTest` timeout of either
     * test, and a hanging controller must still be reported by the test that hit it, not by the one after.
     */
    @OptIn(ExperimentalAtomicApi::class)
    @BeforeTest fun resetCallback() {
        pendingCallback.store(null)
        lastSyncResult = null
        abandonedCallback.load()?.let { straggler ->
            val delivered = runBlocking { withTimeoutOrNull(ABANDONED_CALLBACK_TIMEOUT) { straggler.await() } }
            abandonedCallback.store(null)
            if (delivered == null) {
                fail("A call abandoned by the previous test never delivered its result within $ABANDONED_CALLBACK_TIMEOUT")
            }
        }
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
