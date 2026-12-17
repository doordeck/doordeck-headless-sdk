package com.doordeck.multiplatform.sdk.model.common

import com.doordeck.multiplatform.sdk.TestConstants
import com.doordeck.multiplatform.sdk.model.data.BasicAkpKey
import com.doordeck.multiplatform.sdk.model.data.toBasicAuthKey
import com.doordeck.multiplatform.sdk.model.responses.BasicAkpKeyResponse
import com.doordeck.multiplatform.sdk.model.responses.BasicApplicationResponse
import com.doordeck.multiplatform.sdk.model.responses.BasicUnknownKeyResponse
import com.doordeck.multiplatform.sdk.model.responses.toApplicationResponse
import com.doordeck.multiplatform.sdk.model.responses.toAuthKey
import com.doordeck.multiplatform.sdk.util.fromJson
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.JWK
import com.nimbusds.jose.jwk.KeyOperation
import com.nimbusds.jose.jwk.KeyType
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.util.Base64URL
import java.text.ParseException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MlDsaKeyTest {

    private val rfcKeyJson = """
        {
          "kty": "AKP",
          "alg": "ML-DSA-44",
          "kid": "${TestConstants.TEST_ML_DSA_44_KEY_ID}",
          "use": "sig",
          "pub": "${TestConstants.TEST_ML_DSA_44_PUBLIC_KEY}"
        }
    """

    @Test
    fun shouldParseRfcExampleKey() {
        // When
        val key = MlDsaKey.parse(rfcKeyJson)

        // Then
        assertEquals(MlDsaKey.KEY_TYPE, key.keyType)
        assertEquals("AKP", key.keyType.value)
        assertEquals(MlDsaKey.ML_DSA_44, key.algorithm)
        assertEquals(TestConstants.TEST_ML_DSA_44_KEY_ID, key.keyID)
        assertEquals(KeyUse.SIGNATURE, key.keyUse)
        assertEquals(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY, key.pub.toString())
        assertEquals(1312, key.decodedPub.size)
        assertEquals(1312 * 8, key.size())
        assertFalse(key.isPrivate)
        assertNull(key.keyOperations)
    }

    @Test
    fun shouldComputeRfcThumbprint() {
        // Given
        val key = MlDsaKey.parse(rfcKeyJson)

        // When
        val thumbprint = key.computeThumbprint().toString()

        // Then
        assertEquals(TestConstants.TEST_ML_DSA_44_KEY_ID, thumbprint)
        assertEquals(listOf("alg", "kty", "pub"), key.requiredParams.keys.toList())
    }

    @Test
    fun shouldRoundTripThroughJson() {
        // Given
        val key = MlDsaKey.Builder(MlDsaKey.ML_DSA_65, Base64URL(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY))
            .keyUse(KeyUse.SIGNATURE)
            .keyOperations(setOf(KeyOperation.VERIFY))
            .keyID("my-key")
            .build()

        // When
        val json = key.toJSONString()
        val parsed = MlDsaKey.parse(json)

        // Then
        assertEquals(key, parsed)
        assertEquals(key.hashCode(), parsed.hashCode())
        val jsonObject = key.toJSONObject()
        assertEquals("AKP", jsonObject["kty"])
        assertEquals("ML-DSA-65", jsonObject["alg"])
        assertEquals(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY, jsonObject["pub"])
        assertEquals(listOf("verify"), jsonObject["key_ops"])
        assertFalse(jsonObject.containsKey("priv"))
    }

    @Test
    fun shouldSetKeyIdFromThumbprint() {
        // When
        val key = MlDsaKey.Builder(MlDsaKey.ML_DSA_44, Base64URL(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY))
            .keyIDFromThumbprint()
            .build()

        // Then
        assertEquals(TestConstants.TEST_ML_DSA_44_KEY_ID, key.keyID)
    }

    @Test
    fun shouldRecogniseMlDsaAlgorithms() {
        assertTrue(MlDsaKey.isMlDsaAlgorithm(JWSAlgorithm.parse("ML-DSA-44")))
        assertTrue(MlDsaKey.isMlDsaAlgorithm(JWSAlgorithm.parse("ML-DSA-65")))
        assertTrue(MlDsaKey.isMlDsaAlgorithm(JWSAlgorithm.parse("ML-DSA-87")))
        assertFalse(MlDsaKey.isMlDsaAlgorithm(JWSAlgorithm.EdDSA))
        assertFalse(MlDsaKey.isMlDsaAlgorithm(null))
    }

    @Test
    fun shouldRejectInvalidKeys() {
        // Wrong key type
        assertFailsWith<ParseException> {
            MlDsaKey.parse(rfcKeyJson.replace("\"AKP\"", "\"OKP\""))
        }
        // Missing algorithm
        assertFailsWith<ParseException> {
            MlDsaKey.parse(rfcKeyJson.replace("\"alg\": \"ML-DSA-44\",", ""))
        }
        // Unsupported algorithm
        assertFailsWith<ParseException> {
            MlDsaKey.parse(rfcKeyJson.replace("ML-DSA-44", "ML-DSA-99"))
        }
        // Missing public key
        assertFailsWith<ParseException> {
            MlDsaKey.parse(rfcKeyJson.replace("\"pub\"", "\"x\""))
        }
        // Private key
        assertFailsWith<ParseException> {
            MlDsaKey.parse(rfcKeyJson.replace("\"use\": \"sig\",", "\"use\": \"sig\", \"priv\": \"AQAB\","))
        }
        // Not an ML-DSA algorithm at construction
        assertFailsWith<IllegalArgumentException> {
            MlDsaKey.Builder(JWSAlgorithm.EdDSA, Base64URL(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY)).build()
        }
    }

    @Test
    fun shouldNotBeParsedByNimbus() {
        // nimbus does not know AKP keys, which is why the SDK carries its own subclass
        assertFailsWith<ParseException> { JWK.parse(rfcKeyJson) }
        assertEquals(KeyType.parse("AKP"), MlDsaKey.KEY_TYPE)
    }

    @Test
    fun shouldMapToAndFromBasicModels() {
        // Given
        val key = MlDsaKey.parse(rfcKeyJson)

        // When
        val basicKey = key.toBasicAuthKey()

        // Then
        val basicMlDsaKey = assertIs<BasicAkpKey>(basicKey)
        assertEquals("AKP", basicMlDsaKey.kty)
        assertEquals("sig", basicMlDsaKey.use)
        assertEquals(TestConstants.TEST_ML_DSA_44_KEY_ID, basicMlDsaKey.kid)
        assertEquals("ML-DSA-44", basicMlDsaKey.alg)
        assertEquals(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY, basicMlDsaKey.pub)

        // Given
        val response = BasicAkpKeyResponse(
            use = "sig",
            kid = TestConstants.TEST_ML_DSA_44_KEY_ID,
            alg = "ML-DSA-44",
            ops = listOf("verify"),
            pub = TestConstants.TEST_ML_DSA_44_PUBLIC_KEY
        )

        // When
        val jwk = response.toAuthKey()

        // Then
        val mlDsaJwk = assertIs<MlDsaKey>(jwk)
        assertEquals(key.pub, mlDsaJwk.pub)
        assertEquals(key.keyID, mlDsaJwk.keyID)
        assertEquals(setOf(KeyOperation.VERIFY), mlDsaJwk.keyOperations)
        assertEquals(key.computeThumbprint(), mlDsaJwk.computeThumbprint())
    }

    @Test
    fun shouldSkipUnknownKeyTypes() {
        // Given
        val response = BasicUnknownKeyResponse(kty = "FUTURE", use = "sig", kid = "future")

        // When
        val jwk = response.toAuthKey()

        // Then
        assertNull(jwk)
    }

    @Test
    fun shouldSkipAkpKeysOfOtherAlgorithms() {
        // Given - AKP is a key type shared by several algorithms, and MlDsaKey models the ML-DSA ones only
        val response = BasicAkpKeyResponse(
            use = "sig",
            kid = "slh-dsa",
            alg = "SLH-DSA-SHA2-128s",
            pub = TestConstants.TEST_ML_DSA_44_PUBLIC_KEY
        )

        // When
        val jwk = response.toAuthKey()

        // Then
        assertNull(jwk)
    }

    @Test
    fun shouldSkipAkpKeysMissingMandatoryMembers() {
        // Given
        val withoutAlgorithm = BasicAkpKeyResponse(use = "sig", kid = "no-alg", pub = TestConstants.TEST_ML_DSA_44_PUBLIC_KEY)
        val withoutPublicKey = BasicAkpKeyResponse(use = "sig", kid = "no-pub", alg = "ML-DSA-44")

        // When / Then
        assertNull(withoutAlgorithm.toAuthKey())
        assertNull(withoutPublicKey.toAuthKey())
    }

    @Test
    fun shouldLeaveOutUnsupportedAkpKeysFromApplication() {
        // Given - an application with a supported key next to an AKP key of another algorithm
        val json = """
            {
              "applicationId": "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00",
              "name": "Test application",
              "emailPreferences": {
                "primaryColour": "#000000",
                "secondaryColour": "#FFFFFF"
              },
              "authKeys": {
                "my-ed25519-key": {
                  "kty": "OKP",
                  "use": "sig",
                  "kid": "my-ed25519-key",
                  "alg": "EdDSA",
                  "crv": "Ed25519",
                  "x": "11qYAYKxCrfVS_7TyWQHOg7hcvPapiMlrwIaaPcHURo"
                },
                "${TestConstants.TEST_ML_DSA_44_KEY_ID}": $rfcKeyJson,
                "my-slh-dsa-key": {
                  "kty": "AKP",
                  "use": "sig",
                  "kid": "my-slh-dsa-key",
                  "alg": "SLH-DSA-SHA2-128s",
                  "pub": "AQAB"
                }
              }
            }
        """

        // When
        val application = json.fromJson<BasicApplicationResponse>().toApplicationResponse()

        // Then - the application is readable, without the key that cannot be represented
        assertEquals(setOf("my-ed25519-key", TestConstants.TEST_ML_DSA_44_KEY_ID), application.authKeys.keys)
        assertIs<MlDsaKey>(application.authKeys[TestConstants.TEST_ML_DSA_44_KEY_ID])
    }
}
