package com.doordeck.multiplatform.sdk.model.responses

import com.doordeck.multiplatform.sdk.logger.SdkLogger
import com.doordeck.multiplatform.sdk.model.common.GrantType
import com.doordeck.multiplatform.sdk.model.common.MlDsaKey
import com.doordeck.multiplatform.sdk.util.isoToInstant
import com.doordeck.multiplatform.sdk.util.toInstant
import com.doordeck.multiplatform.sdk.util.toJson
import com.doordeck.multiplatform.sdk.util.toUri
import com.doordeck.multiplatform.sdk.util.toUrl
import com.doordeck.multiplatform.sdk.util.toUuid
import com.nimbusds.jose.jwk.JWK
import java.net.URI
import java.net.URL
import java.time.Instant
import java.util.UUID

data class ApplicationResponse(
    val applicationId: UUID,
    val name: String,
    val lastUpdated: Instant? = null,
    val owners: List<UUID> = emptyList(),
    val corsDomains: List<URI> = emptyList(),
    val authDomains: List<URI> = emptyList(),
    val logoUrl: URI? = null,
    val privacyPolicy: URI? = null,
    val mailingAddress: String? = null,
    val companyName: String? = null,
    val supportContact: URI? = null,
    val appLink: URI? = null,
    val slug: String? = null,
    val emailPreferences: EmailPreferencesResponse,
    val authKeys: Map<String, JWK>,
    val oauth: OauthResponseResponse? = null,
    val isDoordeckApplication: Boolean? = null
)

@JvmSynthetic
internal fun BasicAuthKeyResponse.toAuthKey(): JWK? {
    val json = toJson()
    // nimbusds does not support ML-DSA, so we need our own parse. A key that cannot be represented as a JWK is skipped:
    // one of a key type this SDK version does not model, or an AKP key of an algorithm other than the ML-DSA variants
    // that MlDsaKey models (AKP is shared with other post-quantum algorithms) or missing the members ML-DSA requires
    return when (this) {
        is BasicAkpKeyResponse -> when {
            alg == null || alg !in MlDsaKey.SUPPORTED_ALGORITHM_NAMES -> {
                SdkLogger.w { "Skipping AKP auth key $kid with an unsupported algorithm $alg" }
                null
            }
            pub == null -> {
                SdkLogger.w { "Skipping AKP auth key $kid without a public key" }
                null
            }
            else -> MlDsaKey.parse(json)
        }
        is BasicUnknownKeyResponse -> {
            SdkLogger.w { "Skipping auth key $kid with an unsupported key type $kty" }
            null
        }
        else -> JWK.parse(json)
    }
}

data class EmailPreferencesResponse(
    val senderEmail: String? = null,
    val senderName: String? = null,
    val primaryColour: String,
    val secondaryColour: String,
    val onlySendEssentialEmails: Boolean? = null,
    val callToAction: EmailCallToActionResponse? = null,
)

data class EmailCallToActionResponse(
    val actionTarget: URI,
    val headline: String,
    val actionText: String
)

data class OauthResponseResponse(
    val authorizationEndpoint: URI,
    val clientId: String,
    val grantType: GrantType
)

data class ApplicationOwnerDetailsResponse(
    val userId: UUID,
    val email: String,
    val displayName: String? = null,
    val orphan: Boolean,
    val foreign: Boolean
)

data class GetLogoUploadUrlResponse(
    val uploadUrl: URL
)

data class ApplicationUserResponse(
    val userId: UUID,
    val foreignKey: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val emailVerified: Boolean,
    val telephone: String? = null,
    val telephoneVerified: Boolean,
    val emailIndexed: Boolean,
    val telephoneIndexed: Boolean,
    val foreignKeyIndexed: Boolean,
    val lastUpdated: Instant
)

@JvmSynthetic
internal fun List<BasicApplicationResponse>.toApplicationResponse(): List<ApplicationResponse> = map {
    it.toApplicationResponse()
}

@JvmSynthetic
internal fun BasicApplicationResponse.toApplicationResponse(): ApplicationResponse = ApplicationResponse(
    applicationId = applicationId.toUuid(),
    name = name,
    lastUpdated = lastUpdated?.toInstant(),
    owners = owners.map { it.toUuid() },
    corsDomains = corsDomains.map { it.toUri() },
    authDomains = authDomains.map { it.toUri() },
    logoUrl = logoUrl?.toUri(),
    privacyPolicy = privacyPolicy?.toUri(),
    mailingAddress = mailingAddress,
    companyName = companyName,
    supportContact = supportContact?.toUri(),
    appLink = appLink?.toUri(),
    slug = slug,
    emailPreferences = emailPreferences.toEmailPreferencesResponse(),
    authKeys = authKeys.mapNotNull { entry -> entry.value.toAuthKey()?.let { entry.key to it } }.toMap(),
    oauth = oauth?.toOauthResponse(),
    isDoordeckApplication = isDoordeckApplication
)

@JvmSynthetic
internal fun BasicEmailPreferencesResponse.toEmailPreferencesResponse(): EmailPreferencesResponse = EmailPreferencesResponse(
    senderEmail = senderEmail,
    senderName = senderName,
    primaryColour = primaryColour,
    secondaryColour = secondaryColour,
    onlySendEssentialEmails = onlySendEssentialEmails,
    callToAction = callToAction?.toEmailCallToActionResponse(),
)

@JvmSynthetic
internal fun BasicEmailCallToActionResponse.toEmailCallToActionResponse(): EmailCallToActionResponse = EmailCallToActionResponse(
    actionTarget = actionTarget.toUri(),
    headline = headline,
    actionText = actionText
)

@JvmSynthetic
internal fun BasicOauthResponse.toOauthResponse(): OauthResponseResponse = OauthResponseResponse(
    authorizationEndpoint = authorizationEndpoint.toUri(),
    clientId = clientId,
    grantType = grantType
)

@JvmSynthetic
internal fun List<BasicApplicationOwnerDetailsResponse>.toApplicationOwnerDetailsResponse(): List<ApplicationOwnerDetailsResponse> = map { owner ->
    ApplicationOwnerDetailsResponse(
        userId = owner.userId.toUuid(),
        email = owner.email,
        displayName = owner.displayName,
        orphan = owner.orphan,
        foreign = owner.foreign
    )
}

@JvmSynthetic
internal fun BasicGetLogoUploadUrlResponse.toGetLogoUploadUrlResponse(): GetLogoUploadUrlResponse = GetLogoUploadUrlResponse(
    uploadUrl = uploadUrl.toUrl()
)

@JvmSynthetic
internal fun List<BasicApplicationUserResponse>.toApplicationUserResponse(): List<ApplicationUserResponse> = map { user ->
    ApplicationUserResponse(
        userId = user.userId.toUuid(),
        foreignKey = user.foreignKey,
        displayName = user.displayName,
        email = user.email,
        emailVerified = user.emailVerified,
        telephone = user.telephone,
        telephoneVerified = user.telephoneVerified,
        emailIndexed = user.emailIndexed,
        telephoneIndexed = user.telephoneIndexed,
        foreignKeyIndexed = user.foreignKeyIndexed,
        lastUpdated = user.lastUpdated.isoToInstant()
    )
}