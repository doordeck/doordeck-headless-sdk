package com.doordeck.multiplatform.sdk.model.common

import com.nimbusds.jose.Algorithm
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.Requirement
import com.nimbusds.jose.jwk.JWK
import com.nimbusds.jose.jwk.KeyOperation
import com.nimbusds.jose.jwk.KeyRevocation
import com.nimbusds.jose.jwk.KeyType
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.util.Base64
import com.nimbusds.jose.util.Base64URL
import com.nimbusds.jose.util.JSONObjectUtils
import com.nimbusds.jose.util.X509CertChainUtils
import java.net.URI
import java.security.KeyStore
import java.text.ParseException
import java.util.Date

/**
 * An ML-DSA (FIPS 204) public key as a JSON Web Key, as defined by RFC 9964.
 *
 * nimbus-jose-jwt does not know the `AKP` key type yet, so the SDK carries these keys with its own [JWK] subclass.
 * The key type is always [KEY_TYPE] (`AKP`), the algorithm is required and names the variant ([ML_DSA_44],
 * [ML_DSA_65] or [ML_DSA_87]) and [pub] holds the whole public key. The SDK never handles the private seed (`priv`),
 * so instances are always public keys. No ML-DSA cryptography is performed; the key is only carried as JSON.
 *
 * Use the [Builder] to create a key, or [parse] to read one from JSON.
 */
class MlDsaKey(
    alg: JWSAlgorithm,
    /**
     * The whole public key, base64url encoded without padding.
     */
    val pub: Base64URL,
    use: KeyUse?,
    ops: Set<KeyOperation>?,
    kid: String?,
    x5u: URI?,
    x5t: Base64URL?,
    x5t256: Base64URL?,
    x5c: List<Base64>?,
    exp: Date?,
    nbf: Date?,
    iat: Date?,
    revocation: KeyRevocation?,
    ks: KeyStore?
) : JWK(KEY_TYPE, use, ops, alg, kid, x5u, x5t, x5t256, x5c, exp, nbf, iat, revocation, ks) {

    init {
        require(alg.name in SUPPORTED_ALGORITHM_NAMES) {
            "Unsupported ML-DSA algorithm ${alg.name}, expected one of $SUPPORTED_ALGORITHM_NAMES"
        }
    }

    /**
     * The decoded public key bytes.
     */
    val decodedPub: ByteArray
        get() = pub.decode()

    /**
     * The members used for the JWK thumbprint (RFC 7638), in lexicographic order as RFC 9964 requires.
     */
    override fun getRequiredParams(): LinkedHashMap<String, *> = linkedMapOf(
        ALG_MEMBER to algorithm.name,
        KTY_MEMBER to keyType.value,
        PUB_MEMBER to pub.toString()
    )

    override fun isPrivate(): Boolean = false

    override fun toPublicJWK(): MlDsaKey = this

    override fun toRevokedJWK(keyRevocation: KeyRevocation): MlDsaKey {
        check(this.keyRevocation == null) { "Already revoked" }
        return MlDsaKey(
            alg = algorithm as JWSAlgorithm,
            pub = pub,
            use = keyUse,
            ops = keyOperations,
            kid = keyID,
            x5u = x509CertURL,
            x5t = x509CertThumbprint,
            x5t256 = x509CertSHA256Thumbprint,
            x5c = x509CertChain,
            exp = expirationTime,
            nbf = notBeforeTime,
            iat = issueTime,
            revocation = keyRevocation,
            ks = keyStore
        )
    }

    /**
     * The public key size in bits.
     */
    override fun size(): Int = decodedPub.size * 8

    override fun toJSONObject(): MutableMap<String, Any> {
        val json = super.toJSONObject()
        json[PUB_MEMBER] = pub.toString()
        return json
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MlDsaKey) return false
        if (!super.equals(other)) return false
        return pub == other.pub
    }

    override fun hashCode(): Int = 31 * super.hashCode() + pub.hashCode()

    /**
     * Builds an [MlDsaKey]. The algorithm and public key are required, everything else is optional.
     */
    class Builder(private val alg: JWSAlgorithm, private val pub: Base64URL) {
        private var use: KeyUse? = null
        private var ops: Set<KeyOperation>? = null
        private var kid: String? = null
        private var x5u: URI? = null
        private var x5t: Base64URL? = null
        private var x5t256: Base64URL? = null
        private var x5c: List<Base64>? = null
        private var exp: Date? = null
        private var nbf: Date? = null
        private var iat: Date? = null
        private var revocation: KeyRevocation? = null
        private var ks: KeyStore? = null

        /**
         * Starts from the raw public key bytes.
         */
        constructor(alg: JWSAlgorithm, pub: ByteArray) : this(alg, Base64URL.encode(pub))

        fun keyUse(use: KeyUse?) = apply { this.use = use }
        fun keyOperations(ops: Set<KeyOperation>?) = apply { this.ops = ops }
        fun keyID(kid: String?) = apply { this.kid = kid }

        /**
         * Sets the key ID to the RFC 7638 thumbprint of the key, as RFC 9964 recommends.
         */
        fun keyIDFromThumbprint() = apply { this.kid = build().computeThumbprint().toString() }

        fun x509CertURL(x5u: URI?) = apply { this.x5u = x5u }
        fun x509CertThumbprint(x5t: Base64URL?) = apply { this.x5t = x5t }
        fun x509CertSHA256Thumbprint(x5t256: Base64URL?) = apply { this.x5t256 = x5t256 }
        fun x509CertChain(x5c: List<Base64>?) = apply { this.x5c = x5c }
        fun expirationTime(exp: Date?) = apply { this.exp = exp }
        fun notBeforeTime(nbf: Date?) = apply { this.nbf = nbf }
        fun issueTime(iat: Date?) = apply { this.iat = iat }
        fun keyRevocation(revocation: KeyRevocation?) = apply { this.revocation = revocation }
        fun keyStore(ks: KeyStore?) = apply { this.ks = ks }

        fun build(): MlDsaKey = MlDsaKey(
            alg = alg,
            pub = pub,
            use = use,
            ops = ops,
            kid = kid,
            x5u = x5u,
            x5t = x5t,
            x5t256 = x5t256,
            x5c = x5c,
            exp = exp,
            nbf = nbf,
            iat = iat,
            revocation = revocation,
            ks = ks
        )
    }

    companion object {
        private const val KTY_MEMBER = "kty"
        private const val ALG_MEMBER = "alg"
        private const val PUB_MEMBER = "pub"
        private const val PRIV_MEMBER = "priv"

        /**
         * The `AKP` (algorithm key pair) key type of RFC 9964.
         */
        @JvmField
        val KEY_TYPE: KeyType = KeyType("AKP", Requirement.OPTIONAL)

        @JvmField
        val ML_DSA_44: JWSAlgorithm = JWSAlgorithm("ML-DSA-44", Requirement.OPTIONAL)

        @JvmField
        val ML_DSA_65: JWSAlgorithm = JWSAlgorithm("ML-DSA-65", Requirement.OPTIONAL)

        @JvmField
        val ML_DSA_87: JWSAlgorithm = JWSAlgorithm("ML-DSA-87", Requirement.OPTIONAL)

        /**
         * The three ML-DSA variants of RFC 9964.
         */
        @JvmField
        val SUPPORTED_ALGORITHMS: Set<JWSAlgorithm> = setOf(ML_DSA_44, ML_DSA_65, ML_DSA_87)

        /**
         * The names of [SUPPORTED_ALGORITHMS], as they appear in the `alg` member of a key.
         */
        @JvmField
        val SUPPORTED_ALGORITHM_NAMES: Set<String> = SUPPORTED_ALGORITHMS.map { it.name }.toSet()

        /**
         * Whether [algorithm] is one of the ML-DSA variants.
         */
        @JvmStatic
        fun isMlDsaAlgorithm(algorithm: Algorithm?): Boolean = algorithm?.name in SUPPORTED_ALGORITHM_NAMES

        /**
         * Parses an ML-DSA key from its JSON representation.
         *
         * @throws ParseException if the JSON is not a valid `AKP` key with an ML-DSA algorithm.
         */
        @JvmStatic
        @Throws(ParseException::class)
        fun parse(json: String): MlDsaKey = parse(JSONObjectUtils.parse(json))

        /**
         * Parses an ML-DSA key from its JSON object representation.
         *
         * @throws ParseException if the JSON object is not a valid `AKP` key with an ML-DSA algorithm.
         */
        @JvmStatic
        @Throws(ParseException::class)
        fun parse(jsonObject: Map<String, Any?>): MlDsaKey {
            val kty = JSONObjectUtils.getString(jsonObject, KTY_MEMBER)?.let { KeyType.parse(it) }
            if (kty != KEY_TYPE) {
                throw ParseException("The key type \"$KTY_MEMBER\" must be ${KEY_TYPE.value}", 0)
            }
            val algName = JSONObjectUtils.getString(jsonObject, ALG_MEMBER)
                ?: throw ParseException("The algorithm \"$ALG_MEMBER\" is required for ${KEY_TYPE.value} keys", 0)
            val alg = SUPPORTED_ALGORITHMS.firstOrNull { it.name == algName }
                ?: throw ParseException("Unsupported ${KEY_TYPE.value} algorithm \"$algName\"", 0)
            val pub = JSONObjectUtils.getBase64URL(jsonObject, PUB_MEMBER)
                ?: throw ParseException("The public key \"$PUB_MEMBER\" is required for ${KEY_TYPE.value} keys", 0)
            if (jsonObject.containsKey(PRIV_MEMBER)) {
                throw ParseException("Private ${KEY_TYPE.value} keys are not supported", 0)
            }
            return try {
                MlDsaKey(
                    alg = alg,
                    pub = pub,
                    use = JSONObjectUtils.getString(jsonObject, "use")?.let { KeyUse.parse(it) },
                    ops = JSONObjectUtils.getStringList(jsonObject, "key_ops")?.let { KeyOperation.parse(it) },
                    kid = JSONObjectUtils.getString(jsonObject, "kid"),
                    x5u = JSONObjectUtils.getURI(jsonObject, "x5u"),
                    x5t = JSONObjectUtils.getBase64URL(jsonObject, "x5t"),
                    x5t256 = JSONObjectUtils.getBase64URL(jsonObject, "x5t#S256"),
                    x5c = JSONObjectUtils.getJSONArray(jsonObject, "x5c")?.let { X509CertChainUtils.toBase64List(it) },
                    exp = JSONObjectUtils.getEpochSecondAsDate(jsonObject, "exp"),
                    nbf = JSONObjectUtils.getEpochSecondAsDate(jsonObject, "nbf"),
                    iat = JSONObjectUtils.getEpochSecondAsDate(jsonObject, "iat"),
                    revocation = JSONObjectUtils.getJSONObject(jsonObject, "revoked")?.let { KeyRevocation.parse(it) },
                    ks = null
                )
            } catch (exception: IllegalArgumentException) {
                throw ParseException(exception.message, 0)
            }
        }
    }
}
