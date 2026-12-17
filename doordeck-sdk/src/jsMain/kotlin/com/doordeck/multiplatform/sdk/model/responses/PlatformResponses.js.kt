package com.doordeck.multiplatform.sdk.model.responses

import com.doordeck.multiplatform.sdk.logger.SdkLogger
import com.doordeck.multiplatform.sdk.util.emptyJsArray
import com.doordeck.multiplatform.sdk.util.toJsArray
import com.doordeck.multiplatform.sdk.util.toJsMap
import kotlin.js.collections.JsArray
import kotlin.js.collections.JsMap

@JsExport
data class ApplicationResponse(
    val applicationId: String,
    val name: String,
    val lastUpdated: Double? = null,
    val owners: JsArray<String> = emptyJsArray(),
    val corsDomains: JsArray<String> = emptyJsArray(),
    val authDomains: JsArray<String> = emptyJsArray(),
    val logoUrl: String? = null,
    val privacyPolicy: String? = null,
    val mailingAddress: String? = null,
    val companyName: String? = null,
    val supportContact: String? = null,
    val appLink: String? = null,
    val slug: String? = null,
    val emailPreferences: EmailPreferencesResponse,
    val authKeys: JsMap<String, AuthKeyResponse>,
    val oauth: OauthResponse? = null,
    val isDoordeckApplication: Boolean? = null
)

@JsExport
sealed interface AuthKeyResponse {
    val kid: String
    val use: String
    val alg: String?
    val ops: JsArray<String>?
    val x5u: String?
    val x5t: String?
    val x5t256: String?
    val x5c: JsArray<String>?
    val exp: Long?
    val nbf: Long?
    val iat: Long?
}

@JsExport
data class RsaKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    override val ops: JsArray<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    override val x5t256: String? = null,
    override val x5c: JsArray<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val e: String,
    val n: String
): AuthKeyResponse

@JsExport
data class EcKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    override val ops: JsArray<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    override val x5t256: String? = null,
    override val x5c: JsArray<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val crv: String,
    val x: String,
    val y: String
): AuthKeyResponse

@JsExport
data class Ed25519KeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    override val ops: JsArray<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    override val x5t256: String? = null,
    override val x5c: JsArray<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val crv: String,
    val x: String
): AuthKeyResponse

@JsExport
data class AkpKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String,
    override val ops: JsArray<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    override val x5t256: String? = null,
    override val x5c: JsArray<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val pub: String
): AuthKeyResponse

@JsExport
data class UnknownKeyResponse(
    val kty: String,
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    override val ops: JsArray<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    override val x5t256: String? = null,
    override val x5c: JsArray<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null
): AuthKeyResponse

@JsExport
data class EmailPreferencesResponse(
    val senderEmail: String? = null,
    val senderName: String? = null,
    val primaryColour: String,
    val secondaryColour: String,
    val onlySendEssentialEmails: Boolean? = null,
    val callToAction: EmailCallToActionResponse? = null,
)

@JsExport
data class EmailCallToActionResponse(
    val actionTarget: String,
    val headline: String,
    val actionText: String
)

@JsExport
data class OauthResponse(
    val authorizationEndpoint: String,
    val clientId: String,
    val grantType: String
)

@JsExport
data class ApplicationOwnerDetailsResponse(
    val userId: String,
    val email: String,
    val displayName: String? = null,
    val orphan: Boolean,
    val foreign: Boolean
)

@JsExport
data class GetLogoUploadUrlResponse(
    val uploadUrl: String
)

@JsExport
data class ApplicationUserResponse(
    val userId: String,
    val foreignKey: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val emailVerified: Boolean,
    val telephone: String? = null,
    val telephoneVerified: Boolean,
    val emailIndexed: Boolean,
    val telephoneIndexed: Boolean,
    val foreignKeyIndexed: Boolean,
    val lastUpdated: String
)

internal fun List<BasicApplicationResponse>.toApplicationResponse(): JsArray<ApplicationResponse> = map {
    it.toApplicationResponse()
}.toJsArray()

internal fun BasicApplicationResponse.toApplicationResponse(): ApplicationResponse = ApplicationResponse(
    applicationId = applicationId,
    name = name,
    lastUpdated = lastUpdated,
    owners = owners.toJsArray(),
    corsDomains = corsDomains.toJsArray(),
    authDomains = authDomains.toJsArray(),
    logoUrl = logoUrl,
    privacyPolicy = privacyPolicy,
    mailingAddress = mailingAddress,
    companyName = companyName,
    supportContact = supportContact,
    appLink = appLink,
    slug = slug,
    emailPreferences = emailPreferences.toEmailPreferencesResponse(),
    authKeys = authKeys.mapNotNull { entry -> entry.value.toAuthKeyResponse()?.let { entry.key to it } }.toJsMap(),
    oauth = oauth?.toOauthResponse(),
    isDoordeckApplication = isDoordeckApplication
)

internal fun BasicAuthKeyResponse.toAuthKeyResponse(): AuthKeyResponse? = when(this) {
    is BasicRsaKeyResponse -> RsaKeyResponse(
        use = use,
        kid = kid,
        alg = alg,
        ops = ops?.toJsArray(),
        x5u = x5u,
        x5t = x5t,
        x5t256 = x5t256,
        x5c = x5c?.toJsArray(),
        exp = exp,
        nbf = nbf,
        iat = iat,
        e = e,
        n = n
    )
    is BasicEcKeyResponse -> EcKeyResponse(
        use = use,
        kid = kid,
        alg = alg,
        ops = ops?.toJsArray(),
        x5u = x5u,
        x5t = x5t,
        x5t256 = x5t256,
        x5c = x5c?.toJsArray(),
        exp = exp,
        nbf = nbf,
        iat = iat,
        crv = crv,
        x = x,
        y = y
    )
    is BasicEd25519KeyResponse -> Ed25519KeyResponse(
        use = use,
        kid = kid,
        alg = alg,
        ops = ops?.toJsArray(),
        x5u = x5u,
        x5t = x5t,
        x5t256 = x5t256,
        x5c = x5c?.toJsArray(),
        exp = exp,
        nbf = nbf,
        iat = iat,
        crv = crv,
        x = x
    )
    // AKP is a key type shared by several algorithms, so the key is exposed with whatever algorithm it names. A key
    // that misses the members the key type requires is exposed like a key of an unknown type instead
    is BasicAkpKeyResponse -> if (alg != null && pub != null) {
        AkpKeyResponse(
            use = use,
            kid = kid,
            alg = alg,
            ops = ops?.toJsArray(),
            x5u = x5u,
            x5t = x5t,
            x5t256 = x5t256,
            x5c = x5c?.toJsArray(),
            exp = exp,
            nbf = nbf,
            iat = iat,
            pub = pub
        )
    } else {
        UnknownKeyResponse(
            kty = kty,
            use = use,
            kid = kid,
            alg = alg,
            ops = ops?.toJsArray(),
            x5u = x5u,
            x5t = x5t,
            x5t256 = x5t256,
            x5c = x5c?.toJsArray(),
            exp = exp,
            nbf = nbf,
            iat = iat
        )
    }
    // The members every model here requires are optional in a JWK, so a key of an unknown type may miss them; such a
    // key cannot be exposed and is skipped
    is BasicUnknownKeyResponse -> if (use != null && kid != null) {
        UnknownKeyResponse(
            kty = kty,
            use = use,
            kid = kid,
            alg = alg,
            ops = ops?.toJsArray(),
            x5u = x5u,
            x5t = x5t,
            x5t256 = x5t256,
            x5c = x5c?.toJsArray(),
            exp = exp,
            nbf = nbf,
            iat = iat
        )
    } else {
        SdkLogger.w { "Skipping auth key $kid of the unsupported key type $kty without a use or a kid" }
        null
    }
}

internal fun BasicEmailPreferencesResponse.toEmailPreferencesResponse(): EmailPreferencesResponse = EmailPreferencesResponse(
    senderEmail = senderEmail,
    senderName = senderName,
    primaryColour = primaryColour,
    secondaryColour = secondaryColour,
    onlySendEssentialEmails = onlySendEssentialEmails,
    callToAction = callToAction?.toEmailCallToActionResponse(),
)

internal fun BasicEmailCallToActionResponse.toEmailCallToActionResponse(): EmailCallToActionResponse = EmailCallToActionResponse(
    actionTarget = actionTarget,
    headline = headline,
    actionText = actionText
)

internal fun BasicOauthResponse.toOauthResponse(): OauthResponse = OauthResponse(
    authorizationEndpoint = authorizationEndpoint,
    clientId = clientId,
    grantType = grantType.name
)

internal fun List<BasicApplicationOwnerDetailsResponse>.toApplicationOwnerDetailsResponse(): JsArray<ApplicationOwnerDetailsResponse> = map { owner ->
    ApplicationOwnerDetailsResponse(
        userId = owner.userId,
        email = owner.email,
        displayName = owner.displayName,
        orphan = owner.orphan,
        foreign = owner.foreign
    )
}.toJsArray()

internal fun BasicGetLogoUploadUrlResponse.toGetLogoUploadUrlResponse(): GetLogoUploadUrlResponse = GetLogoUploadUrlResponse(
    uploadUrl = uploadUrl
)

internal fun List<BasicApplicationUserResponse>.toApplicationUserResponse(): JsArray<ApplicationUserResponse> = map { user ->
    ApplicationUserResponse(
        userId = user.userId,
        foreignKey = user.foreignKey,
        displayName = user.displayName,
        email = user.email,
        emailVerified = user.emailVerified,
        telephone = user.telephone,
        telephoneVerified = user.telephoneVerified,
        emailIndexed = user.emailIndexed,
        telephoneIndexed = user.telephoneIndexed,
        foreignKeyIndexed = user.foreignKeyIndexed,
        lastUpdated = user.lastUpdated
    )
}.toJsArray()