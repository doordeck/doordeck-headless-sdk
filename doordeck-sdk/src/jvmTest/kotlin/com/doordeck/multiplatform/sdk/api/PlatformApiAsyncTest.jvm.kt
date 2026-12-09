package com.doordeck.multiplatform.sdk.api

import com.doordeck.multiplatform.sdk.IntegrationTest
import com.doordeck.multiplatform.sdk.PlatformTestConstants.PLATFORM_TEST_MAIN_USER_ID
import com.doordeck.multiplatform.sdk.PlatformTestConstants.PLATFORM_TEST_SUPPLEMENTARY_USER_ID
import com.doordeck.multiplatform.sdk.TestConstants.TEST_MAIN_APPLICATION_NAME
import com.doordeck.multiplatform.sdk.TestConstants.TEST_MAIN_USER_EMAIL
import com.doordeck.multiplatform.sdk.TestConstants.TEST_MAIN_USER_PASSWORD
import com.doordeck.multiplatform.sdk.context.ContextManager
import com.doordeck.multiplatform.sdk.crypto.CryptoManager
import com.doordeck.multiplatform.sdk.crypto.CryptoManager.signWithPrivateKey
import com.doordeck.multiplatform.sdk.TestConstants
import com.doordeck.multiplatform.sdk.model.common.MlDsaKey
import com.doordeck.multiplatform.sdk.model.data.ApiEnvironment
import com.doordeck.multiplatform.sdk.model.data.ApplicationJwtBody
import com.doordeck.multiplatform.sdk.model.data.ApplicationJwtHeader
import com.doordeck.multiplatform.sdk.model.data.PlatformOperations
import com.doordeck.multiplatform.sdk.randomEmail
import com.doordeck.multiplatform.sdk.randomString
import com.doordeck.multiplatform.sdk.randomUri
import com.doordeck.multiplatform.sdk.randomUuid
import com.doordeck.multiplatform.sdk.randomUuidString
import com.doordeck.multiplatform.sdk.util.Utils.encodeByteArrayToBase64
import com.doordeck.multiplatform.sdk.util.now
import com.doordeck.multiplatform.sdk.util.toJson
import com.doordeck.multiplatform.sdk.util.toUri
import com.nimbusds.jose.Algorithm
import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.ECKey
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.OctetKeyPair
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.util.Base64URL
import kotlinx.coroutines.future.await
import kotlinx.coroutines.runBlocking
import org.junit.After
import java.security.interfaces.EdECPublicKey
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class PlatformApiAsyncTest : IntegrationTest() {

    @After
    fun cleanUp() = runBlocking {
        AccountlessApi.loginAsync(TEST_MAIN_USER_EMAIL, TEST_MAIN_USER_PASSWORD).await()
        PlatformApi.listApplicationsAsync().await().filter { (val name, val owners) ->
            name.startsWith(TEST_MAIN_APPLICATION_NAME) &&
                    owners.any { it == PLATFORM_TEST_MAIN_USER_ID }
        }.forEach { application ->
            val _ = runCatching {
                PlatformApi.deleteApplicationAsync(application.applicationId).await()
            }
        }
    }

    private suspend fun withApplication(block: suspend (TestApplication) -> Unit) {
        val authTokens = AccountlessApi.loginAsync(TEST_MAIN_USER_EMAIL, TEST_MAIN_USER_PASSWORD).await()
        val newApplication = PlatformOperations.CreateApplication(
            name = "$TEST_MAIN_APPLICATION_NAME - ${randomUuidString()}",
            companyName = randomString(),
            mailingAddress = randomEmail(),
            privacyPolicy = randomUri(),
            supportContact = randomUri()
        )
        val applicationId = PlatformApi.createApplicationAsync(newApplication).await()
        try {
            block(TestApplication(newApplication, applicationId, authTokens.authToken))
        } finally {
            val _ = runCatching {
                PlatformApi.deleteApplicationAsync(applicationId).await()
            }
        }
    }

    private data class TestApplication(
        val request: PlatformOperations.CreateApplication,
        val applicationId: UUID,
        val authToken: String
    )

    @Test
    fun shouldCreateApplicationAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // When
            val application = PlatformApi.listApplicationsAsync().await().firstOrNull {
                it.name.equals(request.name, true)
            }

            // Then
            assertNotNull(application)
            assertEquals(applicationId, application.applicationId)
            assertEquals(request.name, application.name)
            assertEquals(request.companyName, application.companyName)
            assertEquals(request.mailingAddress, application.mailingAddress)
            assertEquals(request.privacyPolicy, application.privacyPolicy)
            assertEquals(request.supportContact, application.supportContact)
        }
    }

    @Test
    fun shouldDeleteApplicationAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // When
            PlatformApi.deleteApplicationAsync(applicationId).await()

            // Then
            val applications = PlatformApi.listApplicationsAsync().await()
            assertFalse { applications.any { it.applicationId == applicationId } }
        }
    }

    @Test
    fun shouldUpdateApplicationDetailsAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - shouldUpdateApplicationName
            val updatedApplicationName = "$TEST_MAIN_APPLICATION_NAME - ${randomUuidString()}"

            // When
            PlatformApi.updateApplicationNameAsync(applicationId, updatedApplicationName).await()

            // Then
            var application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationName, application.name)

            // Given - shouldUpdateApplicationCompanyName
            val updatedApplicationCompanyName = randomString()

            // When
            PlatformApi.updateApplicationCompanyNameAsync(applicationId, updatedApplicationCompanyName).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationCompanyName, application.companyName)

            // Given - shouldUpdateApplicationMailingAddress
            val updatedApplicationMailingAddress = randomEmail()

            // When
            PlatformApi.updateApplicationMailingAddressAsync(applicationId, updatedApplicationMailingAddress).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationMailingAddress, application.mailingAddress)
        }
    }

    @Test
    fun shouldUpdateApplicationLinksAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - shouldUpdateApplicationPrivacyPolicy
            val updatedApplicationPrivacyPolicy = randomUri()

            // When
            PlatformApi.updateApplicationPrivacyPolicyAsync(applicationId, updatedApplicationPrivacyPolicy).await()

            // Then
            var application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationPrivacyPolicy, application.privacyPolicy)

            // Given - shouldUpdateApplicationSupportContact
            val updatedApplicationSupportContact = randomUri()

            // When
            PlatformApi.updateApplicationSupportContactAsync(applicationId, updatedApplicationSupportContact).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationSupportContact, application.supportContact)

            // Given - shouldUpdateApplicationAppLink
            val updatedApplicationAppLink = randomUri()

            // When
            PlatformApi.updateApplicationAppLinkAsync(applicationId, updatedApplicationAppLink).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationAppLink, application.appLink)

            // Given - shouldUpdateApplicationLogoUrl
            val updatedApplicationLogoUrl = "https://cdn.doordeck.com/application/test".toUri()

            // When
            PlatformApi.updateApplicationLogoUrlAsync(applicationId, updatedApplicationLogoUrl).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationLogoUrl, application.logoUrl)
        }
    }

    @Test
    fun shouldUpdateApplicationEmailPreferencesAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given
            val updatedApplicationEmailPreferences = PlatformOperations.EmailPreferences(
                senderEmail = randomEmail(),
                senderName = "test",
                primaryColour = "#000000",
                secondaryColour = "#000000",
                onlySendEssentialEmails = true,
                callToAction = PlatformOperations.EmailCallToAction(
                    actionTarget = randomUri(),
                    headline = "test",
                    actionText = "test"
                )
            )

            // When
            PlatformApi.updateApplicationEmailPreferencesAsync(applicationId, updatedApplicationEmailPreferences).await()

            // Then
            val application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(updatedApplicationEmailPreferences.senderEmail, application.emailPreferences.senderEmail)
            assertEquals(updatedApplicationEmailPreferences.senderName, application.emailPreferences.senderName)
            assertEquals(updatedApplicationEmailPreferences.primaryColour, application.emailPreferences.primaryColour)
            assertEquals(updatedApplicationEmailPreferences.secondaryColour, application.emailPreferences.secondaryColour)
            assertEquals(updatedApplicationEmailPreferences.onlySendEssentialEmails, application.emailPreferences.onlySendEssentialEmails)
            assertEquals(updatedApplicationEmailPreferences.callToAction?.actionTarget, application.emailPreferences.callToAction?.actionTarget)
            assertEquals(updatedApplicationEmailPreferences.callToAction?.headline, application.emailPreferences.callToAction?.headline)
            assertEquals(updatedApplicationEmailPreferences.callToAction?.actionText, application.emailPreferences.callToAction?.actionText)
        }
    }

    @Test
    fun shouldAddAndDeleteAuthIssuerAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - shouldAddAuthIssuer
            val addedApplicationAuthIssuer = randomUri()

            // When
            PlatformApi.addAuthIssuerAsync(applicationId, addedApplicationAuthIssuer).await()

            // Then
            var application = PlatformApi.getApplicationAsync(applicationId).await()
            assertNotEquals(0, application.authDomains.size)
            assertTrue { application.authDomains.any { it == addedApplicationAuthIssuer } }

            // Given - shouldDeleteAuthIssuer
            val removedApplicationAuthIssuer = addedApplicationAuthIssuer

            // When
            PlatformApi.deleteAuthIssuerAsync(applicationId, removedApplicationAuthIssuer).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(0, application.authDomains.size)
            assertFalse { application.authDomains.any { it == removedApplicationAuthIssuer } }
        }
    }

    @Test
    fun shouldAddAndRemoveCorsDomainAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - shouldAddCorsDomain
            val addedApplicationCorsDomain = randomUri()

            // When
            PlatformApi.addCorsDomainAsync(applicationId, addedApplicationCorsDomain).await()

            // Then
            var application = PlatformApi.getApplicationAsync(applicationId).await()
            assertNotEquals(0, application.corsDomains.size)
            assertTrue { application.corsDomains.any { it == addedApplicationCorsDomain } }

            // Given - shouldDeleteCorsDomain
            val removedApplicationCorsDomain = addedApplicationCorsDomain

            // When
            PlatformApi.removeCorsDomainAsync(applicationId, removedApplicationCorsDomain).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            assertEquals(0, application.corsDomains.size)
            assertFalse { application.corsDomains.any { it == removedApplicationCorsDomain } }
        }
    }

    @Test
    fun shouldAddAuthKeysAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - shouldAddEd25519AuthKey
            val ed25519KeyPair = CryptoManager.generateKeyPair()
            val ed25519Key = OctetKeyPair.Builder(Curve.Ed25519,
                Base64URL((ed25519KeyPair.public as EdECPublicKey).encoded.takeLast(32).toByteArray().encodeByteArrayToBase64()))
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(Algorithm.parse("EdDSA"))
                .keyID(randomUuidString())
                .build()

            // When
            PlatformApi.addAuthKeyAsync(applicationId, ed25519Key).await()

            // Then
            var application = PlatformApi.getApplicationAsync(applicationId).await()
            val actualEd25519Key = application.authKeys.entries.firstOrNull {
                it.key == ed25519Key.keyID
            }?.value as? OctetKeyPair
            assertNotNull(actualEd25519Key)
            assertEquals(ed25519Key.keyUse, actualEd25519Key.keyUse)
            assertEquals(ed25519Key.keyID, actualEd25519Key.keyID)
            assertEquals(ed25519Key.algorithm, actualEd25519Key.algorithm)
            assertEquals(ed25519Key.curve, actualEd25519Key.curve)
            assertEquals(ed25519Key.x, actualEd25519Key.x)

            // Given - shouldAddRsaAuthKey
            val rsaKey = RSAKey.Builder(
                Base64URL("7PsoesJRZIBUKN3AlhGCJPflQd08U9n9EsdeQS70Dbr8ce-aIpVjNAWxPaNdddYQJBUcj6wy3jKe8Vzu04tCrfafjBR6Db8pZGhTEjRQP6wQKxuo7GbnqUeCgrbT2cE5W-zRJGX4ImSuaoOyNXuDjpmDA4stWqXrMeDZIUqXcFpcOTMfi-cbSZ0A4fgX43bTCef-noprBtBAig-kaz3W7NFcBSkA3faUdlaJ6Bj9DHpqkQYpUR-MuqmAyGUOli0JY0x6QhoVrNGFQ1ejivbvMH3lkuhrJwJlJEt0wD3JoH0Q03XBKcJSBeUl6pzZV0oD2lNrQIrQdsQ1_0yLUEVVWQ"),
                Base64URL("AQAB"))
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(Algorithm.parse("RS256"))
                .keyID(randomUuidString())
                .build()

            // When
            PlatformApi.addAuthKeyAsync(applicationId, rsaKey).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            val actualRsaKey = application.authKeys.entries.firstOrNull {
                it.key == rsaKey.keyID
            }?.value as? RSAKey
            assertNotNull(actualRsaKey)
            assertEquals(rsaKey.keyUse, actualRsaKey.keyUse)
            assertEquals(rsaKey.keyID, actualRsaKey.keyID)
            assertEquals(rsaKey.algorithm, actualRsaKey.algorithm)
            assertEquals(rsaKey.publicExponent, actualRsaKey.publicExponent)
            assertEquals(rsaKey.modulus, actualRsaKey.modulus)

            // Given - shouldAddEcAuthKey
            val ecKey = ECKey.Builder(Curve.SECP256K1, Base64URL("L9Oy_4lde8GqwXyF9rRtkkTOr9iZF65S02JToBFzuPA"), Base64URL("ac69MlrUIJQXlSEsp1lBG6erAZjBwSA6M3dT7pBOtMU"))
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(Algorithm.parse("ES256"))
                .keyID(randomUuidString())
                .build()

            // When
            PlatformApi.addAuthKeyAsync(applicationId, ecKey).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            val actualKeyEcKey = application.authKeys.entries.firstOrNull {
                it.key == ecKey.keyID
            }?.value as? ECKey
            assertNotNull(actualKeyEcKey)
            assertEquals(ecKey.keyUse, actualKeyEcKey.keyUse)
            assertEquals(ecKey.keyID, actualKeyEcKey.keyID)
            assertEquals(ecKey.algorithm, actualKeyEcKey.algorithm)
            assertEquals(ecKey.curve, actualKeyEcKey.curve)
            assertEquals(ecKey.x, actualKeyEcKey.x)
            assertEquals(ecKey.y, actualKeyEcKey.y)

            // Given - shouldAddMlDsaAuthKey
            val mlDsaKey = MlDsaKey.Builder(MlDsaKey.ML_DSA_44, Base64URL(TestConstants.TEST_ML_DSA_44_PUBLIC_KEY))
                .keyUse(KeyUse.SIGNATURE)
                .keyID(randomUuidString())
                .build()

            // When
            PlatformApi.addAuthKeyAsync(applicationId, mlDsaKey).await()

            // Then
            application = PlatformApi.getApplicationAsync(applicationId).await()
            val actualMlDsaKey = application.authKeys.entries.firstOrNull {
                it.key == mlDsaKey.keyID
            }?.value as? MlDsaKey
            assertNotNull(actualMlDsaKey)
            assertEquals(mlDsaKey.keyUse, actualMlDsaKey.keyUse)
            assertEquals(mlDsaKey.keyID, actualMlDsaKey.keyID)
            assertEquals(mlDsaKey.algorithm, actualMlDsaKey.algorithm)
            assertEquals(mlDsaKey.pub, actualMlDsaKey.pub)
        }
    }

    @Test
    fun shouldGetApplicationUsersAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - an auth issuer and an Ed25519 auth key to sign the application user token with
            val addedApplicationAuthIssuer = randomUri()
            PlatformApi.addAuthIssuerAsync(applicationId, addedApplicationAuthIssuer).await()

            val ed25519KeyPair = CryptoManager.generateKeyPair()
            val ed25519KeyId = randomUuidString()
            PlatformApi.addAuthKeyAsync(
                applicationId,
                OctetKeyPair.Builder(Curve.Ed25519,
                    Base64URL((ed25519KeyPair.public as EdECPublicKey).encoded.takeLast(32).toByteArray().encodeByteArrayToBase64()))
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(Algorithm.parse("EdDSA"))
                    .keyID(ed25519KeyId)
                    .build()
            ).await()

            val applicationUserEmail = "training+${randomUuid()}@doordeck.com"
            val applicationUserId = randomUuid()
            val applicationJwtHeader = ApplicationJwtHeader("Ed25519", ed25519KeyId)
            val applicationJwtBody = ApplicationJwtBody(
                iss = addedApplicationAuthIssuer.toString(),
                exp = now().epochSecond + 1.days.inWholeSeconds,
                iat = now().epochSecond,
                aud = ApiEnvironment.PROD.cloudHost,
                sub = applicationUserId.toString(),
                email = applicationUserEmail,
                emailVerified = true,
                name = "Training Training"
            )
            val headerB64 = applicationJwtHeader.toJson().encodeToByteArray().encodeByteArrayToBase64()
            val bodyB64 = applicationJwtBody.toJson().encodeToByteArray().encodeByteArrayToBase64()
            val signatureB64 = "$headerB64.$bodyB64".signWithPrivateKey(ed25519KeyPair.private.encoded).encodeByteArrayToBase64()
            val applicationAuthToken = "$headerB64.$bodyB64.$signatureB64"

            // When
            ContextManager.clearContext()
            ContextManager.setCloudAuthToken(applicationAuthToken) // Override the context auth token with the application auth token
            AccountApi.getUserDetailsAsync().await() // Perform a request to create the new user and attach it to the application
            ContextManager.clearContext()
            ContextManager.setCloudAuthToken(authToken) // Restore the context token

            // Then
            val applicationUsers = PlatformApi.getApplicationUsersAsync(applicationId).await()
            assertEquals(1, applicationUsers.size)
            assertEquals(applicationUserEmail, applicationUsers.first().email)
            assertEquals(applicationJwtBody.name, applicationUsers.first().displayName)
            assertEquals(applicationUserId.toString(), applicationUsers.first().foreignKey)

            ContextManager.clearContext()
            ContextManager.setCloudAuthToken(applicationAuthToken) // Override the context auth token with the application auth token
            AccountApi.deleteAccountAsync().await() // Cleanup the application user
            ContextManager.clearContext()
            ContextManager.setCloudAuthToken(authToken) // Restore the context token
        }
    }

    @Test
    fun shouldAddAndRemoveApplicationOwnerAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given - shouldGetApplicationOwnersDetails
            // When
            var applicationOwnerDetails = PlatformApi.getApplicationOwnersDetailsAsync(applicationId).await()

            // Then
            assertTrue { applicationOwnerDetails.isNotEmpty() }
            assertTrue { applicationOwnerDetails.any { it.userId == PLATFORM_TEST_MAIN_USER_ID } }

            // Given - shouldAddApplicationOwner
            // When
            PlatformApi.addApplicationOwnerAsync(applicationId, PLATFORM_TEST_SUPPLEMENTARY_USER_ID).await()

            // Then
            applicationOwnerDetails = PlatformApi.getApplicationOwnersDetailsAsync(applicationId).await()
            assertTrue { applicationOwnerDetails.isNotEmpty() }
            assertTrue { applicationOwnerDetails.any { it.userId == PLATFORM_TEST_SUPPLEMENTARY_USER_ID } }

            // Given - shouldRemoveApplicationOwner
            // When
            PlatformApi.removeApplicationOwnerAsync(applicationId, PLATFORM_TEST_SUPPLEMENTARY_USER_ID).await()

            // Then
            applicationOwnerDetails = PlatformApi.getApplicationOwnersDetailsAsync(applicationId).await()
            assertTrue { applicationOwnerDetails.isNotEmpty() }
            assertFalse { applicationOwnerDetails.any { it.userId == PLATFORM_TEST_SUPPLEMENTARY_USER_ID } }
        }
    }

    @Test
    fun shouldGetLogoUploadUrlAsync() = runTest {
        withApplication { (request, applicationId, authToken) ->
            // Given
            val contentType = "image/png"

            // When
            val url = PlatformApi.getLogoUploadUrlAsync(applicationId, contentType).await()

            // Then
            assertTrue { url.uploadUrl.host.contains("doordeck-upload") }
        }
    }
}
