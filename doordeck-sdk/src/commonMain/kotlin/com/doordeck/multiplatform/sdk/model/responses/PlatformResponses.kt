package com.doordeck.multiplatform.sdk.model.responses

import com.doordeck.multiplatform.sdk.model.common.GrantType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

@Serializable
internal data class BasicApplicationResponse(
    val applicationId: String,
    val name: String,
    val lastUpdated: Double? = null,
    val owners: List<String> = emptyList(),
    val corsDomains: List<String> = emptyList(),
    val authDomains: List<String> = emptyList(),
    val logoUrl: String? = null,
    val privacyPolicy: String? = null,
    val mailingAddress: String? = null,
    val companyName: String? = null,
    val supportContact: String? = null,
    val appLink: String? = null,
    val slug: String? = null,
    val emailPreferences: BasicEmailPreferencesResponse,
    val authKeys: Map<String, BasicAuthKeyResponse>,
    val oauth: BasicOauthResponse? = null,
    val isDoordeckApplication: Boolean? = null
)

@Serializable
@JsonClassDiscriminator("kty")
internal sealed interface BasicAuthKeyResponse {
    val kid: String
    val use: String
    val alg: String?
    val ops: List<String>?
    val x5u: String?
    val x5t: String?
    val x5t256: String?
    val x5c: List<String>?
    val exp: Long?
    val nbf: Long?
    val iat: Long?
}

@Serializable
@SerialName("RSA")
internal data class BasicRsaKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    @SerialName("key_ops")
    override val ops: List<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    @SerialName("x5t#S256")
    override val x5t256: String? = null,
    override val x5c: List<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val e: String,
    val n: String
): BasicAuthKeyResponse

@Serializable
@SerialName("EC")
internal data class BasicEcKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    @SerialName("key_ops")
    override val ops: List<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    @SerialName("x5t#S256")
    override val x5t256: String? = null,
    override val x5c: List<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val crv: String,
    val x: String,
    val y: String
): BasicAuthKeyResponse

@Serializable
@SerialName("OKP")
internal data class BasicEd25519KeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    @SerialName("key_ops")
    override val ops: List<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    @SerialName("x5t#S256")
    override val x5t256: String? = null,
    override val x5c: List<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val crv: String,
    val x: String
): BasicAuthKeyResponse

/**
 * A key of the `AKP` (algorithm key pair) key type, which ML-DSA and other post-quantum algorithms share: [alg] names
 * the algorithm and [pub] holds the public key. Both are mandatory for the key type, but they are optional here so that
 * a malformed key never fails the deserialization of the whole response; the platform mappings decide what to do with
 * a key that misses them.
 */
@Serializable
@SerialName("AKP")
internal data class BasicAkpKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    @SerialName("key_ops")
    override val ops: List<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    @SerialName("x5t#S256")
    override val x5t256: String? = null,
    override val x5c: List<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null,
    val pub: String? = null
): BasicAuthKeyResponse

@Serializable
@SerialName("UNKNOWN")
internal data class BasicUnknownKeyResponse(
    override val use: String,
    override val kid: String,
    override val alg: String? = null,
    @SerialName("key_ops")
    override val ops: List<String>? = null,
    override val x5u: String? = null,
    override val x5t: String? = null,
    @SerialName("x5t#S256")
    override val x5t256: String? = null,
    override val x5c: List<String>? = null,
    override val exp: Long? = null,
    override val nbf: Long? = null,
    override val iat: Long? = null
): BasicAuthKeyResponse

@Serializable
internal data class BasicEmailPreferencesResponse(
    val senderEmail: String? = null,
    val senderName: String? = null,
    val primaryColour: String,
    val secondaryColour: String,
    val onlySendEssentialEmails: Boolean? = null,
    val callToAction: BasicEmailCallToActionResponse? = null,
)

@Serializable
internal data class BasicEmailCallToActionResponse(
    val actionTarget: String,
    val headline: String,
    val actionText: String
)

@Serializable
internal data class BasicOauthResponse(
    val authorizationEndpoint: String,
    val clientId: String,
    val grantType: GrantType
)

@Serializable
internal data class BasicApplicationOwnerDetailsResponse(
    val userId: String,
    val email: String,
    val displayName: String? = null,
    val orphan: Boolean,
    val foreign: Boolean
)

@Serializable
internal data class BasicGetLogoUploadUrlResponse(
    val uploadUrl: String
)

@Serializable
internal data class BasicApplicationUserResponse(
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