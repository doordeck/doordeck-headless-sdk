package com.doordeck.multiplatform.sdk.model.data

import com.doordeck.multiplatform.sdk.randomBoolean
import com.doordeck.multiplatform.sdk.randomString
import com.doordeck.multiplatform.sdk.randomUrlString
import com.doordeck.multiplatform.sdk.util.fromJson
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SdkConfigDataTest {

    @Test
    fun shouldDecodeEmptyConfigToDefaults() = runTest {
        // Given
        val json = "{}"

        // When
        val result = json.fromJson<SdkConfigData>()

        // Then
        assertEquals(ApiEnvironment.PROD.name, result.apiEnvironment)
        assertNull(result.cloudAuthToken)
        assertNull(result.cloudRefreshToken)
        assertNull(result.fusionHost)
        assertFalse(result.debugLogging)
    }

    @Test
    fun shouldDecodeExplicitNulls() = runTest {
        // Given
        val json = """{"apiEnvironment":"DEV","cloudAuthToken":null,"cloudRefreshToken":null,"fusionHost":null}"""

        // When
        val result = json.fromJson<SdkConfigData>()

        // Then
        assertEquals(ApiEnvironment.DEV.name, result.apiEnvironment)
        assertNull(result.cloudAuthToken)
        assertNull(result.cloudRefreshToken)
        assertNull(result.fusionHost)
    }

    @Test
    fun shouldDecodeFullConfig() = runTest {
        // Given
        val apiEnvironment = ApiEnvironment.entries.random().name
        val cloudAuthToken = randomString()
        val cloudRefreshToken = randomString()
        val fusionHost = randomUrlString()
        val debugLogging = randomBoolean()
        val json = """
            {
              "apiEnvironment": "$apiEnvironment",
              "cloudAuthToken": "$cloudAuthToken",
              "cloudRefreshToken": "$cloudRefreshToken",
              "fusionHost": "$fusionHost",
              "debugLogging": $debugLogging
            }
        """.trimIndent()

        // When
        val result = json.fromJson<SdkConfigData>()

        // Then
        assertEquals(apiEnvironment, result.apiEnvironment)
        assertEquals(cloudAuthToken, result.cloudAuthToken)
        assertEquals(cloudRefreshToken, result.cloudRefreshToken)
        assertEquals(fusionHost, result.fusionHost)
        assertEquals(debugLogging, result.debugLogging)
    }
}
