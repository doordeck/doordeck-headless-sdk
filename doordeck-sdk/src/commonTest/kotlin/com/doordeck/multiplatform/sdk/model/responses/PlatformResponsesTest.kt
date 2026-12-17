package com.doordeck.multiplatform.sdk.model.responses

import com.doordeck.multiplatform.sdk.TestConstants
import com.doordeck.multiplatform.sdk.util.fromJson
import com.doordeck.multiplatform.sdk.util.toJson
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class PlatformResponsesTest {

    @Test
    fun shouldDeserializeApplicationWithEveryKeyType() = runTest {
        // Given - the application example of RFC 9964 / issue #611, with every key type the SDK knows
        val json = applicationJson(
            """
            "my-rsa-key": {
              "kty": "RSA",
              "use": "sig",
              "key_ops": ["verify"],
              "kid": "my-rsa-key",
              "alg": "RS256",
              "e": "AQAB",
              "n": "7PsoesJRZIBUKN3AlhGCJPflQd08U9n9EsdeQS70Dbr8ce-aIpVjNAWxPaNdddYQJBUcj6wy3jKe8Vzu04tCrfaf"
            },
            "my-ec-key": {
              "kty": "EC",
              "use": "sig",
              "key_ops": ["verify"],
              "kid": "my-ec-key",
              "crv": "P-256",
              "x": "MKBCTNIcKUSDii11ySs3526iDZ8AiTo7Tu6KPAqv7D4",
              "y": "4Etl6SRW2YiLUrN5vfvVHuhp7x8PxltmWWlbbM4IFyM"
            },
            "my-ed25519-key": {
              "kty": "OKP",
              "use": "sig",
              "kid": "my-ed25519-key",
              "alg": "EdDSA",
              "crv": "Ed25519",
              "x": "11qYAYKxCrfVS_7TyWQHOg7hcvPapiMlrwIaaPcHURo"
            },
            "${TestConstants.TEST_ML_DSA_44_KEY_ID}": {
              "kty": "AKP",
              "use": "sig",
              "key_ops": ["verify"],
              "alg": "ML-DSA-44",
              "kid": "${TestConstants.TEST_ML_DSA_44_KEY_ID}",
              "pub": "${TestConstants.TEST_ML_DSA_44_PUBLIC_KEY}"
            }
            """
        )

        // When
        val application = json.fromJson<BasicApplicationResponse>()

        // Then
        assertEquals(4, application.authKeys.size)
        val rsaKey = assertIs<BasicRsaKeyResponse>(application.authKeys["my-rsa-key"])
        assertEquals("AQAB", rsaKey.e)
        val ecKey = assertIs<BasicEcKeyResponse>(application.authKeys["my-ec-key"])
        assertEquals("P-256", ecKey.crv)
        assertNull(ecKey.alg)
        val ed25519Key = assertIs<BasicEd25519KeyResponse>(application.authKeys["my-ed25519-key"])
        assertEquals("Ed25519", ed25519Key.crv)
        val mlDsaKey = assertIs<BasicAkpKeyResponse>(application.authKeys[TestConstants.TEST_ML_DSA_44_KEY_ID])
        assertEquals("sig", mlDsaKey.use)
        assertEquals(listOf("verify"), mlDsaKey.ops)
        assertEquals("ML-DSA-44", mlDsaKey.alg)
        assertEquals(TestConstants.TEST_ML_DSA_44_KEY_ID, mlDsaKey.kid)
        assertEquals(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY, mlDsaKey.pub)
    }

    @Test
    fun shouldDeserializeApplicationWithUnknownKeyType() = runTest {
        // Given - a key type this SDK version does not model, next to a known one
        val json = applicationJson(
            """
            "my-ec-key": {
              "kty": "EC",
              "use": "sig",
              "kid": "my-ec-key",
              "crv": "P-256",
              "x": "MKBCTNIcKUSDii11ySs3526iDZ8AiTo7Tu6KPAqv7D4",
              "y": "4Etl6SRW2YiLUrN5vfvVHuhp7x8PxltmWWlbbM4IFyM"
            },
            "my-future-key": {
              "kty": "FUTURE",
              "use": "sig",
              "key_ops": ["verify"],
              "kid": "my-future-key",
              "alg": "FUTURE-1",
              "exp": 1735689600,
              "material": "AQAB"
            }
            """
        )

        // When
        val application = json.fromJson<BasicApplicationResponse>()

        // Then
        assertEquals(2, application.authKeys.size)
        assertIs<BasicEcKeyResponse>(application.authKeys["my-ec-key"])
        val unknownKey = assertIs<BasicUnknownKeyResponse>(application.authKeys["my-future-key"])
        assertEquals("FUTURE", unknownKey.kty)
        assertEquals("sig", unknownKey.use)
        assertEquals("my-future-key", unknownKey.kid)
        assertEquals("FUTURE-1", unknownKey.alg)
        assertEquals(listOf("verify"), unknownKey.ops)
        assertEquals(1735689600L, unknownKey.exp)
    }

    @Test
    fun shouldDeserializeUnknownKeyWithoutOptionalJwkMembers() = runTest {
        // Given - kid and use are optional in a JWK, and a key type this SDK version does not model may omit them
        val json = applicationJson(
            """
            "my-bare-key": {
              "kty": "FUTURE",
              "material": "AQAB"
            }
            """
        )

        // When
        val application = json.fromJson<BasicApplicationResponse>()

        // Then
        val unknownKey = assertIs<BasicUnknownKeyResponse>(application.authKeys["my-bare-key"])
        assertEquals("FUTURE", unknownKey.kty)
        assertNull(unknownKey.kid)
        assertNull(unknownKey.use)
    }

    @Test
    fun shouldKeepRealKeyTypeOfUnknownKeyThroughJson() = runTest {
        // Given - an unknown key as the Windows wrappers receive it, re-encoded through the shared JSON
        val key: BasicAuthKeyResponse = BasicUnknownKeyResponse(kty = "FUTURE", use = "sig", kid = "my-future-key", alg = "FUTURE-1")

        // When
        val json = key.toJson()

        // Then
        assertEquals("FUTURE", Json.parseToJsonElement(json).jsonObject["kty"]?.jsonPrimitive?.content)
        assertEquals(key, json.fromJson<BasicAuthKeyResponse>())
    }

    @Test
    fun shouldDeserializeApplicationWithOtherAkpKeys() = runTest {
        // Given - AKP is a key type shared by several algorithms: a key of another post-quantum algorithm, and one that
        // misses the members the key type requires
        val json = applicationJson(
            """
            "my-slh-dsa-key": {
              "kty": "AKP",
              "use": "sig",
              "kid": "my-slh-dsa-key",
              "alg": "SLH-DSA-SHA2-128s",
              "pub": "AQAB"
            },
            "my-bare-akp-key": {
              "kty": "AKP",
              "use": "sig",
              "kid": "my-bare-akp-key"
            }
            """
        )

        // When
        val application = json.fromJson<BasicApplicationResponse>()

        // Then
        assertEquals(2, application.authKeys.size)
        val slhDsaKey = assertIs<BasicAkpKeyResponse>(application.authKeys["my-slh-dsa-key"])
        assertEquals("SLH-DSA-SHA2-128s", slhDsaKey.alg)
        assertEquals("AQAB", slhDsaKey.pub)
        val bareKey = assertIs<BasicAkpKeyResponse>(application.authKeys["my-bare-akp-key"])
        assertEquals("my-bare-akp-key", bareKey.kid)
        assertNull(bareKey.alg)
        assertNull(bareKey.pub)
    }

    @Test
    fun shouldSerializeKeyTypeWhenEncodingAuthKey() = runTest {
        // Given
        val keys: List<BasicAuthKeyResponse> = listOf(
            BasicRsaKeyResponse(use = "sig", kid = "rsa", e = "AQAB", n = "AQAB"),
            BasicEcKeyResponse(use = "sig", kid = "ec", crv = "P-256", x = "AQAB", y = "AQAB"),
            BasicEd25519KeyResponse(use = "sig", kid = "okp", crv = "Ed25519", x = "AQAB"),
            BasicAkpKeyResponse(use = "sig", kid = "akp", alg = "ML-DSA-65", pub = TestConstants.TEST_ML_DSA_44_PUBLIC_KEY),
            BasicUnknownKeyResponse(kty = "FUTURE", use = "sig", kid = "future")
        )

        // When
        val encoded = keys.map { it.toJson() }

        // Then - the key type is always written, and every key reads back as the same subtype
        assertEquals(listOf("RSA", "EC", "OKP", "AKP", "FUTURE"), encoded.map { json ->
            Json.parseToJsonElement(json).jsonObject["kty"]?.jsonPrimitive?.content
        })
        assertEquals(keys, encoded.map { it.fromJson<BasicAuthKeyResponse>() })
    }

    private fun applicationJson(authKeys: String): String = """
        {
          "applicationId": "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00",
          "name": "Test application",
          "emailPreferences": {
            "primaryColour": "#000000",
            "secondaryColour": "#FFFFFF"
          },
          "authKeys": {
            $authKeys
          }
        }
    """
}
