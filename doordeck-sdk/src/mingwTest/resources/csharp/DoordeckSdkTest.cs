using Doordeck.Headless.Sdk.Model;
using Doordeck.Headless.Sdk.Wrapper;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The SDK lifecycle through the real native library: initialisation, the single instance rule, release, and the
/// host secure storage handed over at construction.
/// </summary>
[Collection(SdkCollection.Name)]
public class DoordeckSdkTest
{
    [NativeFact]
    public void ShouldInitialiseWithTheGivenConfiguration()
    {
        using var session = new SdkSession("auth", "refresh", "https://fusion.local", clearContext: false);

        Assert.Equal(ApiEnvironment.DEV, session.Context.GetApiEnvironment());
        Assert.Equal("auth", session.Context.GetCloudAuthToken());
        Assert.Equal("refresh", session.Context.GetCloudRefreshToken());
        Assert.Equal("https://fusion.local", session.Context.GetFusionHost());

        session.Context.ClearContext();
    }

    [NativeFact]
    public void ShouldRejectASecondInstance()
    {
        using var session = new SdkSession();

        var exception = Assert.Throws<SdkException>(() => new DoordeckSdk(ApiEnvironment.DEV));

        Assert.Contains("already been initialized", exception.Message);
        // The running instance is unaffected
        Assert.Equal(ApiEnvironment.DEV, session.Context.GetApiEnvironment());
    }

    [NativeFact]
    public void ShouldAllowANewInstanceAfterRelease()
    {
        var sdk = new DoordeckSdk(ApiEnvironment.DEV);
        sdk.Release();
        // Releasing again is a no-op
        sdk.Release();

        using var session = new SdkSession();

        Assert.Equal(ApiEnvironment.DEV, session.Context.GetApiEnvironment());
    }

    [NativeFact]
    public void ShouldKeepTheStorageOfTheRunningInstanceWhenASecondOneFails()
    {
        var running = new InMemorySecureStorage();
        using var session = new SdkSession(secureStorage: running);
        var rejected = new InMemorySecureStorage();

        Assert.Throws<SdkException>(() => new DoordeckSdk(ApiEnvironment.DEV, secureStorageImpl: rejected));
        session.Context.SetCloudAuthToken("auth");

        Assert.Same(running, SecureStorage.Implementation);
        Assert.Equal("auth", running.CloudAuthToken);
        Assert.Null(rejected.CloudAuthToken);
    }

    [NativeFact]
    public void ShouldWriteContextChangesToTheHostStorage()
    {
        var storage = new InMemorySecureStorage();
        using var session = new SdkSession(secureStorage: storage);
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();
        var certificate = TestSupport.SelfSignedCertificate();
        var userId = Guid.NewGuid();

        session.Context.SetCloudAuthToken("auth");
        session.Context.SetCloudRefreshToken("refresh");
        session.Context.SetFusionAuthToken("fusion");
        session.Context.SetUserId(userId);
        session.Context.SetUserEmail("user@doordeck.com");
        session.Context.SetKeyPair(keyPair.PublicKey, keyPair.PrivateKey);
        session.Context.SetKeyPairVerified(keyPair.PublicKey);
        session.Context.SetCertificateChain([certificate]);

        Assert.Equal("auth", storage.CloudAuthToken);
        Assert.Equal("refresh", storage.CloudRefreshToken);
        Assert.Equal("fusion", storage.FusionAuthToken);
        Assert.Equal(userId, storage.UserId);
        Assert.Equal("user@doordeck.com", storage.UserEmail);
        Assert.Equal(keyPair.PublicKey, storage.PublicKey);
        Assert.Equal(keyPair.PrivateKey, storage.PrivateKey);
        Assert.Equal(keyPair.PublicKey, storage.KeyPairVerified);
        Assert.Equal(certificate.GetRawCertData(), Assert.Single(storage.CertificateChain!).GetRawCertData());

        session.Context.ClearContext();

        Assert.True(storage.ClearCalls >= 1);
        Assert.Null(storage.CloudAuthToken);
        Assert.Null(storage.PublicKey);
    }

    [NativeFact]
    public void ShouldRestoreTheContextFromTheHostStorage()
    {
        KeyPair keyPair;
        using (var first = new SdkSession())
        {
            keyPair = first.Sdk.GetCryptoManager().GenerateKeyPair();
        }
        var certificate = TestSupport.SelfSignedCertificate();
        var userId = Guid.NewGuid();
        var storage = new InMemorySecureStorage
        {
            CloudAuthToken = "stored-auth",
            CloudRefreshToken = "stored-refresh",
            UserId = userId,
            UserEmail = "stored@doordeck.com",
            PublicKey = keyPair.PublicKey,
            PrivateKey = keyPair.PrivateKey,
            KeyPairVerified = keyPair.PublicKey,
            CertificateChain = [certificate]
        };

        using var session = new SdkSession(secureStorage: storage, clearContext: false);

        Assert.Equal("stored-auth", session.Context.GetCloudAuthToken());
        Assert.Equal("stored-refresh", session.Context.GetCloudRefreshToken());
        Assert.Equal(userId, session.Context.GetUserId());
        Assert.Equal("stored@doordeck.com", session.Context.GetUserEmail());
        var restoredKeyPair = session.Context.GetKeyPair()!;
        Assert.Equal(keyPair.PublicKey, restoredKeyPair.PublicKey);
        Assert.Equal(keyPair.PrivateKey, restoredKeyPair.PrivateKey);
        Assert.True(session.Context.IsKeyPairVerified());
        Assert.Equal(certificate.GetRawCertData(), Assert.Single(session.Context.GetCertificateChain()!).GetRawCertData());

        session.Context.ClearContext();
    }

    [NativeFact]
    public void ShouldNotTakeAStorageRegisteredForAFailedInitialisation()
    {
        var rejected = new InMemorySecureStorage { CloudAuthToken = "rejected" };
        using (var running = new SdkSession())
        {
            Assert.Throws<SdkException>(() => new DoordeckSdk(ApiEnvironment.DEV, secureStorageImpl: rejected));
        }

        // The next instance, created without a storage, must not pick up the one the failed attempt registered
        using var session = new SdkSession(clearContext: false);

        Assert.Null(session.Context.GetCloudAuthToken());
        session.Context.SetCloudAuthToken("auth");
        Assert.Equal("rejected", rejected.CloudAuthToken);
        session.Context.ClearContext();
    }
}
