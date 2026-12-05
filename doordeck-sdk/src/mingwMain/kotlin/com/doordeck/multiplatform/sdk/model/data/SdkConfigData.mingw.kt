package com.doordeck.multiplatform.sdk.model.data

import kotlinx.serialization.Serializable

/**
 * Configuration accepted by `sdk_initialize`. Secure storage is not part of it: an implementation supplied by the
 * host is registered separately through `sdk_set_secure_storage`, since function pointers cannot travel as JSON.
 */
@Serializable
internal data class SdkConfigData(
    val apiEnvironment: String = ApiEnvironment.PROD.name,
    val cloudAuthToken: String? = null,
    val cloudRefreshToken: String? = null,
    val fusionHost: String? = null,
    val debugLogging: Boolean = false
)
