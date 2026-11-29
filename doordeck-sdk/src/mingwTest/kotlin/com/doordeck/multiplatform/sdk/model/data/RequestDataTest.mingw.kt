package com.doordeck.multiplatform.sdk.model.data

import com.doordeck.multiplatform.sdk.randomString
import com.doordeck.multiplatform.sdk.util.fromJson
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The C# and Python wrappers serialise every parameter of a request, so an optional parameter the caller
 * left out arrives as an explicit `null` rather than being omitted. Both forms must decode.
 */
class RequestDataTest {

    @Test
    fun shouldDecodeRefreshTokenDataWithNullToken() = runTest {
        // Given
        val json = """{"refreshToken":null}"""

        // When
        val result = json.fromJson<RefreshTokenData>()

        // Then
        assertNull(result.refreshToken)
    }

    @Test
    fun shouldDecodeRefreshTokenDataWithoutToken() = runTest {
        // Given
        val json = "{}"

        // When
        val result = json.fromJson<RefreshTokenData>()

        // Then
        assertNull(result.refreshToken)
    }

    @Test
    fun shouldDecodeRefreshTokenDataWithToken() = runTest {
        // Given
        val refreshToken = randomString()
        val json = """{"refreshToken":"$refreshToken"}"""

        // When
        val result = json.fromJson<RefreshTokenData>()

        // Then
        assertEquals(refreshToken, result.refreshToken)
    }

    @Test
    fun shouldDecodeRegisterEphemeralKeyDataWithNullKeys() = runTest {
        // Given
        val json = """{"publicKey":null,"privateKey":null}"""

        // When
        val result = json.fromJson<RegisterEphemeralKeyData>()

        // Then
        assertNull(result.publicKey)
        assertNull(result.privateKey)
    }

    @Test
    fun shouldDecodeRegisterEphemeralKeyDataWithoutKeys() = runTest {
        // Given
        val json = "{}"

        // When
        val result = json.fromJson<RegisterEphemeralKeyData>()

        // Then
        assertNull(result.publicKey)
        assertNull(result.privateKey)
    }

    @Test
    fun shouldDecodeRegisterEphemeralKeyDataWithKeys() = runTest {
        // Given
        val publicKey = randomString()
        val privateKey = randomString()
        val json = """{"publicKey":"$publicKey","privateKey":"$privateKey"}"""

        // When
        val result = json.fromJson<RegisterEphemeralKeyData>()

        // Then
        assertEquals(publicKey, result.publicKey)
        assertEquals(privateKey, result.privateKey)
    }

    @Test
    fun shouldDecodeAssistedRegisterEphemeralKeyDataWithNullKeys() = runTest {
        // Given
        val json = """{"publicKey":null,"privateKey":null}"""

        // When
        val result = json.fromJson<AssistedRegisterEphemeralKeyData>()

        // Then
        assertNull(result.publicKey)
        assertNull(result.privateKey)
    }

    @Test
    fun shouldDecodeAssistedRegisterEphemeralKeyDataWithoutKeys() = runTest {
        // Given
        val json = "{}"

        // When
        val result = json.fromJson<AssistedRegisterEphemeralKeyData>()

        // Then
        assertNull(result.publicKey)
        assertNull(result.privateKey)
    }

    @Test
    fun shouldDecodeAssistedRegisterEphemeralKeyDataWithKeys() = runTest {
        // Given
        val publicKey = randomString()
        val privateKey = randomString()
        val json = """{"publicKey":"$publicKey","privateKey":"$privateKey"}"""

        // When
        val result = json.fromJson<AssistedRegisterEphemeralKeyData>()

        // Then
        assertEquals(publicKey, result.publicKey)
        assertEquals(privateKey, result.privateKey)
    }
}
