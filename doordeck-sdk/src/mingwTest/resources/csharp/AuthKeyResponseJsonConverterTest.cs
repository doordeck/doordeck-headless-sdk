using System.Text.Json;
using Doordeck.Headless.Sdk.Model.Responses;
using Doordeck.Headless.Sdk.Utilities;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// Reading the auth keys of an application. The keys are selected by their JWK key type, and a key type this wrapper
/// does not model must neither fail the whole application nor lose its real type.
/// </summary>
public class AuthKeyResponseJsonConverterTest
{
    private const string Application = """
        {
          "applicationId": "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00",
          "name": "Test application",
          "emailPreferences": { "primaryColour": "#000000", "secondaryColour": "#FFFFFF", "callToAction": null },
          "authKeys": {
            "my-rsa-key": { "kty": "RSA", "use": "sig", "kid": "my-rsa-key", "alg": "RS256", "e": "AQAB", "n": "AQAB" },
            "my-ec-key": { "kty": "EC", "use": "sig", "kid": "my-ec-key", "crv": "P-256", "x": "AQAB", "y": "AQAB" },
            "my-ed25519-key": { "kty": "OKP", "use": "sig", "kid": "my-ed25519-key", "alg": "EdDSA", "crv": "Ed25519", "x": "AQAB" },
            "my-ml-dsa-key": { "kty": "AKP", "use": "sig", "kid": "my-ml-dsa-key", "alg": "ML-DSA-44", "pub": "AQAB" },
            "my-slh-dsa-key": { "kty": "AKP", "use": "sig", "kid": "my-slh-dsa-key", "alg": "SLH-DSA-SHA2-128s" },
            "my-future-key": { "use": "sig", "key_ops": ["verify"], "kid": "my-future-key", "alg": "FUTURE-1", "kty": "FUTURE", "x5t#S256": "thumb", "exp": 1735689600, "material": "AQAB" },
            "my-bare-key": { "kty": "FUTURE", "material": "AQAB" }
          }
        }
        """;

    private static readonly ApplicationResponse Response = Utils.FromJson<ApplicationResponse>(Application);

    [Fact]
    public void ShouldReadEveryKey()
    {
        Assert.Equal(7, Response.AuthKeys.Count);
    }

    [Fact]
    public void ShouldReadKnownKeyTypesAsTheirModel()
    {
        var rsa = Assert.IsType<RsaKeyResponse>(Response.AuthKeys["my-rsa-key"]);
        Assert.Equal("RSA", rsa.Kty);
        Assert.Equal("RS256", rsa.Alg);
        Assert.Equal("AQAB", rsa.E);
        Assert.Equal("AQAB", rsa.N);

        var ec = Assert.IsType<EcKeyResponse>(Response.AuthKeys["my-ec-key"]);
        Assert.Equal("EC", ec.Kty);
        Assert.Equal("P-256", ec.Crv);
        Assert.Null(ec.Alg);

        var ed25519 = Assert.IsType<Ed25519KeyResponse>(Response.AuthKeys["my-ed25519-key"]);
        Assert.Equal("OKP", ed25519.Kty);
        Assert.Equal("Ed25519", ed25519.Crv);
        Assert.Equal("EdDSA", ed25519.Alg);
    }

    [Fact]
    public void ShouldReadAkpKeysWhateverTheirAlgorithm()
    {
        var mlDsa = Assert.IsType<AkpKeyResponse>(Response.AuthKeys["my-ml-dsa-key"]);
        Assert.Equal("AKP", mlDsa.Kty);
        Assert.Equal("ML-DSA-44", mlDsa.Alg);
        Assert.Equal("AQAB", mlDsa.Pub);

        // A malformed key, or one of another post-quantum algorithm, is still read
        var slhDsa = Assert.IsType<AkpKeyResponse>(Response.AuthKeys["my-slh-dsa-key"]);
        Assert.Equal("SLH-DSA-SHA2-128s", slhDsa.Alg);
        Assert.Null(slhDsa.Pub);
    }

    [Fact]
    public void ShouldReadUnknownKeyTypeAsBaseTypeWithItsRealKty()
    {
        // kty is deliberately not the first member, the converter must not depend on its position
        var key = Response.AuthKeys["my-future-key"];

        Assert.Equal(typeof(AuthKeyResponse), key.GetType());
        Assert.Equal("FUTURE", key.Kty);
        Assert.Equal("my-future-key", key.Kid);
        Assert.Equal("sig", key.Use);
        Assert.Equal("FUTURE-1", key.Alg);
        Assert.Equal(["verify"], key.Ops);
        Assert.Equal("thumb", key.X5T256);
        Assert.Equal(1735689600, key.Exp);
    }

    [Fact]
    public void ShouldReadUnknownKeyTypeWithoutOptionalJwkMembers()
    {
        var key = Response.AuthKeys["my-bare-key"];

        Assert.Equal(typeof(AuthKeyResponse), key.GetType());
        Assert.Equal("FUTURE", key.Kty);
        Assert.Null(key.Kid);
        Assert.Null(key.Use);
        Assert.Null(key.Alg);
    }

    [Fact]
    public void ShouldReadKeyTypeCaseSensitively()
    {
        var key = Utils.FromJson<AuthKeyResponse>("""{ "kty": "rsa", "e": "AQAB", "n": "AQAB" }""");

        Assert.Equal(typeof(AuthKeyResponse), key.GetType());
        Assert.Equal("rsa", key.Kty);
    }

    [Fact]
    public void ShouldFailOnKeyWithoutKeyType()
    {
        Assert.Throws<JsonException>(() => Utils.FromJson<AuthKeyResponse>("""{ "use": "sig", "kid": "no-kty" }"""));
    }

    [Fact]
    public void ShouldFailOnMalformedKnownKey()
    {
        // The leniency is for key types this wrapper does not know, a broken RSA key is still an error
        Assert.Throws<JsonException>(() => Utils.FromJson<AuthKeyResponse>("""{ "kty": "RSA", "use": "sig", "kid": "k" }"""));
    }

    [Fact]
    public void ShouldWriteEveryKeyWithItsKeyTypeOnce()
    {
        var json = Response.ToJson();
        var keys = TestSupport.Parse(json).GetProperty("authKeys");

        Assert.Equal(7, keys.EnumerateObject().Count());
        Assert.Equal(7, json.Split("\"kty\"").Length - 1);
        Assert.Equal("FUTURE", keys.GetProperty("my-future-key").GetProperty("kty").GetString());
        Assert.Equal("AQAB", keys.GetProperty("my-rsa-key").GetProperty("e").GetString());
        Assert.Equal("AQAB", keys.GetProperty("my-ml-dsa-key").GetProperty("pub").GetString());
        // The non-standard member names survive a round trip
        Assert.Equal("thumb", keys.GetProperty("my-future-key").GetProperty("x5t#S256").GetString());
        Assert.Equal("verify", keys.GetProperty("my-future-key").GetProperty("key_ops")[0].GetString());
    }

    [Fact]
    public void ShouldRoundTripKeepingTheModels()
    {
        var again = Utils.FromJson<ApplicationResponse>(Response.ToJson());

        Assert.IsType<RsaKeyResponse>(again.AuthKeys["my-rsa-key"]);
        Assert.IsType<EcKeyResponse>(again.AuthKeys["my-ec-key"]);
        Assert.IsType<Ed25519KeyResponse>(again.AuthKeys["my-ed25519-key"]);
        Assert.IsType<AkpKeyResponse>(again.AuthKeys["my-ml-dsa-key"]);
        Assert.Equal(typeof(AuthKeyResponse), again.AuthKeys["my-future-key"].GetType());
        Assert.Equal("FUTURE", again.AuthKeys["my-future-key"].Kty);
    }

    [Fact]
    public void ShouldReadApplicationListWithUnknownKeys()
    {
        var applications = Utils.FromJson<List<ApplicationResponse>>($"[{Application},{Application}]");

        Assert.Equal(2, applications.Count);
        Assert.All(applications, application => Assert.Equal(7, application.AuthKeys.Count));
    }
}
