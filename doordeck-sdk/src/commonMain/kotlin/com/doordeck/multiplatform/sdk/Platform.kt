package com.doordeck.multiplatform.sdk

import com.doordeck.multiplatform.sdk.context.ConfigContext
import com.doordeck.multiplatform.sdk.exceptions.SdkException
import com.doordeck.multiplatform.sdk.logger.SdkLogger
import com.doordeck.multiplatform.sdk.model.responses.BasicAuthKeyResponse
import com.doordeck.multiplatform.sdk.model.responses.BasicUnknownKeyResponse
import com.doordeck.multiplatform.sdk.util.addCloudAuthInterceptor
import com.doordeck.multiplatform.sdk.util.addExceptionInterceptor
import com.doordeck.multiplatform.sdk.util.addFusionAuthInterceptor
import com.doordeck.multiplatform.sdk.util.installContentNegotiation
import com.doordeck.multiplatform.sdk.util.installDefaultRequest
import com.doordeck.multiplatform.sdk.util.installLogging
import com.doordeck.multiplatform.sdk.util.installResponseValidator
import com.doordeck.multiplatform.sdk.util.installTimeout
import com.doordeck.multiplatform.sdk.util.installUserAgent
import io.ktor.client.HttpClient
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlin.jvm.JvmSynthetic
import kotlin.time.Duration.Companion.seconds

enum class PlatformType {
    JVM,
    ANDROID,
    APPLE,
    APPLE_MAC,
    APPLE_IOS,
    APPLE_WATCH,
    WINDOWS,
    JS,
    JS_BROWSER,
    JS_NODE
}

@get:JvmSynthetic
internal val JSON = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    isLenient = true
    serializersModule = SerializersModule {
        // An application auth key with a kty this SDK version does not model is read as an unknown key instead of
        // failing the whole application response
        polymorphicDefaultDeserializer(BasicAuthKeyResponse::class) { BasicUnknownKeyResponse.serializer() }
    }
}

@JvmSynthetic
internal fun createCloudHttpClient(): HttpClient {
    return HttpClient {
        installContentNegotiation()
        installTimeout()
        installUserAgent()
        installLogging()
        installResponseValidator()
        installDefaultRequest { ConfigContext.getApiEnvironment().cloudHost }
    }.also {
        it.addExceptionInterceptor()
        it.addCloudAuthInterceptor()
    }
}

@JvmSynthetic
internal fun createFusionHttpClient(): HttpClient {
    return HttpClient {
        installContentNegotiation()
        installTimeout()
        installUserAgent()
        installLogging()
        installResponseValidator()
        installDefaultRequest { ConfigContext.getFusionHost() }
    }.also {
        it.addExceptionInterceptor()
        it.addFusionAuthInterceptor()
    }
}

@JvmSynthetic
internal fun createHttpClient(): HttpClient {
    return HttpClient {
        installContentNegotiation()
        installUserAgent()
        installTimeout()
        installLogging()
        expectSuccess = true
    }.also {
        it.addExceptionInterceptor()
    }
}

internal abstract class BaseHttpClient(
    private val clientProvider: () -> HttpClient
) {
    private var _client: HttpClient? = null

    @get:JvmSynthetic
    internal val client: HttpClient
        get() = _client ?: throw SdkException("Http client is not initialized")

    /**
     * Internal function used in testing to override the default HTTP client.
     */
    @JvmSynthetic
    internal fun overrideClient(httpClient: HttpClient) {
        _client = httpClient
    }

    /**
     * Closes the underlying HTTP client, releasing connection pools, threads and native resources.
     * In-flight requests are given up to 5 seconds to finish before being canceled.
     */
    @JvmSynthetic
    internal suspend fun close() {
        val client = _client ?: return
        _client = null
        try {
            client.close()
            withTimeoutOrNull(5.seconds) {
                client.coroutineContext.job.join()
            }
        } catch (exception: Exception) {
            SdkLogger.e(exception) { "Failed to close the HTTP client" }
        } finally {
            // Aborts whatever is still running, no-op if the client has already completed
            client.coroutineContext.cancel()
        }
    }

    /**
     * Creates a new HTTP client, allowing the SDK to be reused after [close]. The SDK lifecycle only initializes
     * after a release, so there is no previous client to close; a client installed via [overrideClient] is left open.
     */
    @JvmSynthetic
    internal fun initialize() {
        _client = clientProvider()
    }
}

internal object CloudHttpClient : BaseHttpClient(::createCloudHttpClient)
internal object FusionHttpClient : BaseHttpClient(::createFusionHttpClient)
internal object HttpClient : BaseHttpClient(::createHttpClient)

expect val platformType: PlatformType

internal expect object ApplicationContext