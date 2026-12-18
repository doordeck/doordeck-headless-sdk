using System.Text;
using Doordeck.Headless.Sdk.Model;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The context and crypto operations through the real native library. All of them complete inside the SDK, so this
/// covers Native, Dispatcher and the two wrappers without reaching the server.
/// </summary>
[Collection(SdkCollection.Name)]
public class ContextManagerTest
{
    /// <summary>An unsigned JWT with the given expiry; the SDK only decodes the claims when checking locally.</summary>
    private static string Jwt(DateTimeOffset expiry)
    {
        static string Encode(string value) =>
            Convert.ToBase64String(Encoding.UTF8.GetBytes(value)).TrimEnd('=').Replace('+', '-').Replace('/', '_');

        var header = Encode("""{"alg":"HS256","typ":"JWT"}""");
        var payload = Encode($$"""{"sub":"9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00","exp":{{expiry.ToUnixTimeSeconds()}}}""");
        return $"{header}.{payload}.signature";
    }

    [NativeFact]
    public void ShouldStoreTokensAndHosts()
    {
        using var session = new SdkSession();

        Assert.Null(session.Context.GetCloudAuthToken());
        Assert.Null(session.Context.GetCloudRefreshToken());
        Assert.Null(session.Context.GetFusionAuthToken());

        session.Context.SetCloudAuthToken("auth");
        session.Context.SetCloudRefreshToken("refresh");
        session.Context.SetFusionAuthToken("fusion");
        session.Context.SetFusionHost("https://fusion.local");

        Assert.Equal("auth", session.Context.GetCloudAuthToken());
        Assert.Equal("refresh", session.Context.GetCloudRefreshToken());
        Assert.Equal("fusion", session.Context.GetFusionAuthToken());
        Assert.Equal("https://fusion.local", session.Context.GetFusionHost());
    }

    [NativeFact]
    public void ShouldSwitchApiEnvironment()
    {
        using var session = new SdkSession();

        session.Context.SetApiEnvironment(ApiEnvironment.STAGING);
        Assert.Equal(ApiEnvironment.STAGING, session.Context.GetApiEnvironment());

        session.Context.SetApiEnvironment(ApiEnvironment.DEV);
        Assert.Equal(ApiEnvironment.DEV, session.Context.GetApiEnvironment());
    }

    [NativeFact]
    public void ShouldStoreUserIdAndEmail()
    {
        using var session = new SdkSession();
        var userId = Guid.NewGuid();

        Assert.Null(session.Context.GetUserId());
        Assert.Null(session.Context.GetUserEmail());

        session.Context.SetUserId(userId);
        session.Context.SetUserEmail("user@doordeck.com");

        Assert.Equal(userId, session.Context.GetUserId());
        Assert.Equal("user@doordeck.com", session.Context.GetUserEmail());
    }

    [NativeFact]
    public void ShouldGenerateAndStoreKeyPairs()
    {
        using var session = new SdkSession();
        var crypto = session.Sdk.GetCryptoManager();

        var keyPair = crypto.GenerateKeyPair();

        // Ed25519: 32 byte public key, 64 byte private key
        Assert.Equal(32, keyPair.PublicKey.Length);
        Assert.Equal(64, keyPair.PrivateKey.Length);
        Assert.NotEqual(keyPair.PublicKey, crypto.GenerateKeyPair().PublicKey);

        var rebuilt = crypto.GenerateKeyPairFromEncodedBytes(keyPair.PublicKey, keyPair.PrivateKey);
        Assert.Equal(keyPair.PublicKey, rebuilt.PublicKey);
        Assert.Equal(keyPair.PrivateKey, rebuilt.PrivateKey);

        Assert.Null(session.Context.GetKeyPair());
        Assert.False(session.Context.IsKeyPairValid());

        session.Context.SetKeyPair(keyPair.PublicKey, keyPair.PrivateKey);

        var stored = session.Context.GetKeyPair()!;
        Assert.Equal(keyPair.PublicKey, stored.PublicKey);
        Assert.Equal(keyPair.PrivateKey, stored.PrivateKey);
        Assert.True(session.Context.IsKeyPairValid());
    }

    [NativeFact]
    public void ShouldTrackKeyPairVerification()
    {
        using var session = new SdkSession();
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();
        session.Context.SetKeyPair(keyPair.PublicKey, keyPair.PrivateKey);

        Assert.False(session.Context.IsKeyPairVerified());

        session.Context.SetKeyPairVerified(keyPair.PublicKey);
        Assert.True(session.Context.IsKeyPairVerified());

        // Verifying another key does not verify the stored one
        session.Context.SetKeyPairVerified(session.Sdk.GetCryptoManager().GenerateKeyPair().PublicKey);
        Assert.False(session.Context.IsKeyPairVerified());

        session.Context.SetKeyPairVerified(keyPair.PublicKey);
        session.Context.SetKeyPairVerified(null);
        Assert.False(session.Context.IsKeyPairVerified());
    }

    [NativeFact]
    public void ShouldStoreAndValidateCertificateChains()
    {
        using var session = new SdkSession();
        var leaf = TestSupport.SelfSignedCertificate("CN=leaf");
        var issuer = TestSupport.SelfSignedCertificate("CN=issuer");

        Assert.Null(session.Context.GetCertificateChain());
        Assert.True(session.Context.IsCertificateChainInvalidOrExpired());

        session.Context.SetCertificateChain([leaf, issuer]);

        var chain = session.Context.GetCertificateChain()!;
        Assert.Equal(2, chain.Count);
        Assert.Equal(leaf.GetRawCertData(), chain[0].GetRawCertData());
        Assert.Equal(issuer.GetRawCertData(), chain[1].GetRawCertData());
        Assert.False(session.Context.IsCertificateChainInvalidOrExpired());
    }

    [NativeFact]
    public void ShouldDetectAnExpiredCertificateChain()
    {
        using var session = new SdkSession();
        var expired = TestSupport.SelfSignedCertificate("CN=expired",
            DateTimeOffset.UtcNow.AddDays(-10), DateTimeOffset.UtcNow.AddDays(-1));
        // Still valid, but for less than the seven days the SDK requires
        var expiring = TestSupport.SelfSignedCertificate("CN=expiring",
            DateTimeOffset.UtcNow.AddDays(-10), DateTimeOffset.UtcNow.AddDays(3));

        session.Context.SetCertificateChain([expired]);
        Assert.True(session.Context.IsCertificateChainInvalidOrExpired());

        session.Context.SetCertificateChain([expiring]);
        Assert.True(session.Context.IsCertificateChainInvalidOrExpired());

        // Only the first certificate of the chain, the user's, is checked
        session.Context.SetCertificateChain([TestSupport.SelfSignedCertificate(), expired]);
        Assert.False(session.Context.IsCertificateChainInvalidOrExpired());
    }

    [NativeFact]
    public void ShouldSetTheWholeOperationContextAtOnce()
    {
        using var session = new SdkSession();
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();
        var certificate = TestSupport.SelfSignedCertificate();
        var userId = Guid.NewGuid();

        session.Context.SetOperationContext(userId, [certificate], keyPair.PublicKey, keyPair.PrivateKey, true);

        Assert.Equal(userId, session.Context.GetUserId());
        Assert.Equal(certificate.GetRawCertData(), Assert.Single(session.Context.GetCertificateChain()!).GetRawCertData());
        Assert.Equal(keyPair.PublicKey, session.Context.GetKeyPair()!.PublicKey);
        Assert.True(session.Context.IsKeyPairValid());
        Assert.True(session.Context.IsKeyPairVerified());
    }

    [NativeFact]
    public void ShouldClearTheContext()
    {
        using var session = new SdkSession();
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();
        session.Context.SetCloudAuthToken("auth");
        session.Context.SetCloudRefreshToken("refresh");
        session.Context.SetFusionAuthToken("fusion");
        session.Context.SetUserId(Guid.NewGuid());
        session.Context.SetUserEmail("user@doordeck.com");
        session.Context.SetKeyPair(keyPair.PublicKey, keyPair.PrivateKey);
        session.Context.SetKeyPairVerified(keyPair.PublicKey);
        session.Context.SetCertificateChain([TestSupport.SelfSignedCertificate()]);

        session.Context.ClearContext();

        Assert.Null(session.Context.GetCloudAuthToken());
        Assert.Null(session.Context.GetCloudRefreshToken());
        Assert.Null(session.Context.GetFusionAuthToken());
        Assert.Null(session.Context.GetUserId());
        Assert.Null(session.Context.GetUserEmail());
        Assert.Null(session.Context.GetKeyPair());
        Assert.Null(session.Context.GetCertificateChain());
        Assert.False(session.Context.IsKeyPairVerified());
        Assert.False(session.Context.IsKeyPairValid());
    }

    [NativeFact]
    public async Task ShouldCheckTheCloudTokenExpiryLocally()
    {
        using var session = new SdkSession();

        Assert.True(await session.Context.IsCloudAuthTokenInvalidOrExpired(false));

        session.Context.SetCloudAuthToken(Jwt(DateTimeOffset.UtcNow.AddHours(-1)));
        Assert.True(await session.Context.IsCloudAuthTokenInvalidOrExpired(false));

        session.Context.SetCloudAuthToken(Jwt(DateTimeOffset.UtcNow.AddHours(1)));
        Assert.False(await session.Context.IsCloudAuthTokenInvalidOrExpired(false));
    }

    [NativeFact]
    public async Task ShouldReportTheContextState()
    {
        using var session = new SdkSession();
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();

        Assert.Equal(ContextState.CLOUD_TOKEN_IS_INVALID_OR_EXPIRED, await session.Context.GetContextState(false));

        session.Context.SetCloudAuthToken(Jwt(DateTimeOffset.UtcNow.AddHours(1)));
        Assert.Equal(ContextState.KEY_PAIR_IS_INVALID, await session.Context.GetContextState(false));

        session.Context.SetKeyPair(keyPair.PublicKey, keyPair.PrivateKey);
        Assert.Equal(ContextState.KEY_PAIR_IS_NOT_VERIFIED, await session.Context.GetContextState(false));

        session.Context.SetKeyPairVerified(keyPair.PublicKey);
        Assert.Equal(ContextState.CERTIFICATE_CHAIN_IS_INVALID_OR_EXPIRED, await session.Context.GetContextState(false));

        session.Context.SetCertificateChain([TestSupport.SelfSignedCertificate()]);
        Assert.Equal(ContextState.READY, await session.Context.GetContextState(false));
    }
}
