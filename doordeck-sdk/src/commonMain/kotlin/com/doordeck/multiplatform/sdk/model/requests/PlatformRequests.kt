package com.doordeck.multiplatform.sdk.model.requests

import com.doordeck.multiplatform.sdk.model.data.BasicAuthKey
import com.doordeck.multiplatform.sdk.model.data.BasicCreateApplication
import com.doordeck.multiplatform.sdk.model.data.BasicEcKey
import com.doordeck.multiplatform.sdk.model.data.BasicEd25519Key
import com.doordeck.multiplatform.sdk.model.data.BasicMlDsaKey
import com.doordeck.multiplatform.sdk.model.data.BasicRsaKey
import kotlinx.serialization.Serializable
import kotlin.jvm.JvmSynthetic

@Serializable
internal data class CreateApplicationRequest(
    val name: String,
    val companyName: String,
    val mailingAddress: String,
    val privacyPolicy: String? = null,
    val supportContact: String? = null,
    val appLink: String? = null,
    val emailPreferences: EmailPreferencesRequest? = null,
    val logoUrl: String? = null
)

@Serializable
internal sealed interface UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationNameRequest(
    val name: String
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationCompanyNameRequest(
    val companyName: String
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationMailingAddressRequest(
    val mailingAddress: String
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationPrivacyPolicyRequest(
    val privacyPolicy: String
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationSupportContactRequest(
    val supportContact: String
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationAppLinkRequest(
    val appLink: String
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationEmailPreferencesRequest(
    val emailPreferences: EmailPreferencesRequest
): UpdateApplicationRequest

@Serializable
internal data class UpdateApplicationLogoUrlRequest(
    val logoUrl: String
): UpdateApplicationRequest

@Serializable
internal data class EmailPreferencesRequest(
    val senderEmail: String? = null,
    val senderName: String? = null,
    val primaryColour: String? = null,
    val secondaryColour: String? = null,
    val onlySendEssentialEmails: Boolean? = null,
    val callToAction: CallToActionRequest? = null
)

@Serializable
internal data class CallToActionRequest(
    val actionTarget: String,
    val headline: String,
    val actionText: String
)

@Serializable
internal data class AddAuthIssuerRequest(
    val url: String
)

@Serializable
internal data class DeleteAuthIssuerRequest(
    val url: String
)

@Serializable
internal data class AddCorsDomainRequest(
    val url: String
)

@Serializable
internal data class RemoveCorsDomainRequest(
    val url: String
)

@Serializable
internal data class AddApplicationOwnerRequest(
    val userId: String
)

@Serializable
internal data class RemoveApplicationOwnerRequest(
    val userId: String
)

@Serializable
internal data class GetLogoUploadUrlRequest(
    val contentType: String
)

@Serializable
internal sealed interface AddAuthKeyRequest {
    val kid: String
    val kty: String
    val use: String
    val alg: String?
}

@Serializable
internal data class AddRsaKeyRequest(
    override val kty: String,
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    val e: String,
    val n: String
): AddAuthKeyRequest

@Serializable
internal data class AddEcKeyRequest(
    override val kty: String,
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    val crv: String,
    val x: String,
    val y: String
): AddAuthKeyRequest

@Serializable
internal data class AddEd25519KeyRequest(
    override val kty: String,
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    val crv: String,
    val x: String
): AddAuthKeyRequest

@Serializable
internal data class AddMlDsaKeyRequest(
    override val kty: String,
    override val use: String,
    override val kid: String,
    override val alg: String,
    val pub: String
): AddAuthKeyRequest

@JvmSynthetic
internal fun BasicCreateApplication.toCreateApplicationRequest(): CreateApplicationRequest = CreateApplicationRequest(
    name = name,
    companyName = companyName,
    mailingAddress = mailingAddress,
    privacyPolicy = privacyPolicy,
    supportContact = supportContact,
    appLink = appLink,
    emailPreferences = emailPreferences?.let { emailPreference ->
        EmailPreferencesRequest(
            senderEmail = emailPreference.senderEmail,
            senderName = emailPreference.senderName,
            primaryColour = emailPreference.primaryColour,
            secondaryColour = emailPreference.secondaryColour,
            onlySendEssentialEmails = emailPreference.onlySendEssentialEmails,
            callToAction = emailPreference.callToAction?.let { callToAction ->
                CallToActionRequest(
                    actionTarget = callToAction.actionTarget,
                    headline = callToAction.headline,
                    actionText = callToAction.actionText
                )
            }
        )
    },
    logoUrl = logoUrl
)

@JvmSynthetic
internal fun BasicAuthKey.toAddAuthKeyRequest(): AddAuthKeyRequest = when(this) {
    is BasicRsaKey -> AddRsaKeyRequest(
        kty = kty,
        use = use,
        kid = kid,
        alg = alg,
        e = e,
        n = n
    )
    is BasicEcKey -> AddEcKeyRequest(
        kty = kty,
        use = use,
        kid = kid,
        alg = alg,
        crv = crv,
        x = x,
        y = y
    )
    is BasicEd25519Key -> AddEd25519KeyRequest(
        kty = kty,
        use = use,
        kid = kid,
        alg = alg,
        crv = crv,
        x = x
    )
    is BasicMlDsaKey -> AddMlDsaKeyRequest(
        kty = kty,
        use = use,
        kid = kid,
        alg = alg,
        pub = pub
    )
}