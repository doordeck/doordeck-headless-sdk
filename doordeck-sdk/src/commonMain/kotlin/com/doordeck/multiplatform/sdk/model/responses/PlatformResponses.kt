package com.doordeck.multiplatform.sdk.model.responses

import com.doordeck.multiplatform.sdk.model.common.GrantType
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonContentPolymorphicSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private const val RSA_KEY_TYPE = "RSA"
private const val EC_KEY_TYPE = "EC"
private const val OKP_KEY_TYPE = "OKP"
private const val AKP_KEY_TYPE = "AKP"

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

/**
 * An application auth key as a JWK, modelled after its [kty]. [BasicAuthKeyResponseSerializer] selects the model from
 * the `kty` of the JSON, so that a key type this SDK version does not model is read as a [BasicUnknownKeyResponse]
 * that keeps its real key type instead of failing the whole response. [kid] and [use] are optional in a JWK, so the
 * fallback leaves them optional too, while the known key types require both, as the backend does.
 */
@Serializable(with = BasicAuthKeyResponseSerializer::class)
internal sealed interface BasicAuthKeyResponse {
    val kty: String
    val kid: String?
    val use: String?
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
internal data class BasicRsaKeyResponse(
    override val kty: String = RSA_KEY_TYPE,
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
internal data class BasicEcKeyResponse(
    override val kty: String = EC_KEY_TYPE,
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
internal data class BasicEd25519KeyResponse(
    override val kty: String = OKP_KEY_TYPE,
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
internal data class BasicAkpKeyResponse(
    override val kty: String = AKP_KEY_TYPE,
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

/**
 * A key of a type this SDK version does not model: its real [kty] and the members common to every JWK, all of which
 * are optional in a JWK.
 */
@Serializable
internal data class BasicUnknownKeyResponse(
    override val kty: String,
    override val use: String? = null,
    override val kid: String? = null,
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

/**
 * Selects the model of a [BasicAuthKeyResponse] from the `kty` of its JSON, falling back to [BasicUnknownKeyResponse]
 * for a key type this SDK version does not model. Unlike a class discriminator, this keeps `kty` an ordinary property
 * of every model, so the real key type of an unknown key survives the round trip through JSON that the Windows
 * wrappers rely on.
 */
internal object BasicAuthKeyResponseSerializer :
    JsonContentPolymorphicSerializer<BasicAuthKeyResponse>(BasicAuthKeyResponse::class) {

    override fun selectDeserializer(element: JsonElement): DeserializationStrategy<BasicAuthKeyResponse> =
        when ((element.jsonObject["kty"] as? JsonPrimitive)?.contentOrNull) {
            RSA_KEY_TYPE -> BasicRsaKeyResponse.serializer()
            EC_KEY_TYPE -> BasicEcKeyResponse.serializer()
            OKP_KEY_TYPE -> BasicEd25519KeyResponse.serializer()
            AKP_KEY_TYPE -> BasicAkpKeyResponse.serializer()
            else -> BasicUnknownKeyResponse.serializer()
        }
}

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