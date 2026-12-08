package com.doordeck.multiplatform.sdk

import kotlin.jvm.JvmSynthetic

/**
 * Internal global constants used throughout the SDK.
 */
internal object Constants {
    /**
     * Base URL for Doordeck's content delivery network.
     */
    @JvmSynthetic
    internal const val CDN_URL = "https://cdn.doordeck.com"

    /**
     * Default host URL for Fusion APIs.
     */
    @JvmSynthetic
    internal const val DEFAULT_FUSION_HOST = "http://localhost:27700"
}