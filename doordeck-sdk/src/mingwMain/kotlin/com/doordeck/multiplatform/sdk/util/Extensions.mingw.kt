package com.doordeck.multiplatform.sdk.util

import com.doordeck.multiplatform.sdk.ResultCallback
import com.doordeck.multiplatform.sdk.model.data.FailedResultData
import com.doordeck.multiplatform.sdk.model.data.ResultData
import com.doordeck.multiplatform.sdk.model.data.SuccessResultData
import io.ktor.client.HttpClientConfig
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

internal actual fun HttpClientConfig<*>.installCertificatePinner() {
    // Certificate pinner is not supported on the WinHttp engine
}

/**
 * Runs [block] and reports anything it throws through the callback as a failure for request [id]. Kotlin/Native
 * terminates the process when an exception reaches a C entry point, so nothing may propagate out of the exported
 * functions: a caller that gets a request wrong must receive a failure, not lose its process.
 */
internal inline fun ResultCallback.guard(id: Long, block: () -> Unit) {
    try {
        block()
    } catch (exception: Throwable) {
        reply<Unit>(id) { throw exception }
    }
}

/**
 * Runs [block] on the calling thread and delivers its outcome to the callback before returning, so the caller can
 * treat the operation as synchronous.
 */
internal inline fun <reified T> ResultCallback.reply(id: Long, block: () -> T) =
    emit(id, runCatching { block() })

/**
 * Runs the suspend [block] on a worker thread and delivers its outcome to the callback once it completes.
 */
internal inline fun <reified T> ResultCallback.replyAsync(id: Long, crossinline block: suspend () -> T) {
    GlobalScope.launch(Dispatchers.Default) { emit(id, runCatching { block() }) }
}

/**
 * Serializes [outcome] into a `ResultData` JSON document and hands it to the callback tagged with request [id]. The
 * string only lives for the duration of the callback.
 */
internal inline fun <reified T> ResultCallback.emit(id: Long, outcome: Result<T>) {
    val json = outcome.fold(
        onSuccess = { ResultData(SuccessResultData(it.takeIf { value -> value != Unit })) },
        onFailure = {
            ResultData(
                failure = FailedResultData(
                    exceptionType = it.toString(),
                    exceptionMessage = it.message ?: it.cause?.message ?: "Unknown error occurred"
                )
            )
        }
    ).toJson()
    memScoped { invoke(id, json.cstr.ptr) }
}
