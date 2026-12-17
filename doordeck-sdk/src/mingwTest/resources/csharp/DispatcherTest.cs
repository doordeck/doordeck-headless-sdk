using Doordeck.Headless.Sdk.Model;
using Doordeck.Headless.Sdk.Utilities;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The call boundary against the real native library: the method dispatch, argument passing, request correlation
/// and the failure envelope, using only operations the SDK completes locally.
/// </summary>
[Collection(SdkCollection.Name)]
public class DispatcherTest
{
    [NativeFact]
    public void ShouldCompleteSynchronousCallsBeforeReturning()
    {
        using var session = new SdkSession();

        var task = Dispatcher.Call<string?>("context.getUserEmail");

        // The SDK invokes the callback before sdk_call returns for operations it completes locally, which is what
        // lets CallSync block without a thread switch
        Assert.True(task.IsCompletedSuccessfully);
        Assert.Null(task.Result);
        Assert.False(Dispatcher.CallSync<bool>("context.isKeyPairVerified"));
    }

    [NativeFact]
    public async Task ShouldFailUnknownMethods()
    {
        using var session = new SdkSession();

        var unknownArea = await Assert.ThrowsAsync<SdkException>(() => Dispatcher.Call<object>("nothing.here"));
        var unknownMethod = await Assert.ThrowsAsync<SdkException>(() => Dispatcher.Call<object>("context.nothing"));

        Assert.Equal("Unknown method: nothing.here", unknownArea.Message);
        Assert.Equal("Unknown method: context.nothing", unknownMethod.Message);
    }

    [NativeFact]
    public async Task ShouldFailMissingArguments()
    {
        using var session = new SdkSession();

        var exception = await Assert.ThrowsAsync<SdkException>(() => Dispatcher.Call<object>("context.setUserId"));

        Assert.Equal("Missing arguments for context.setUserId", exception.Message);
    }

    [NativeFact]
    public void ShouldPassBareStringsVerbatim()
    {
        using var session = new SdkSession();
        const string email = "a \"quoted\" tökén@doordeck.com";

        // A string argument must not go through the serializer, or the SDK would store the quotes and escapes
        Dispatcher.CallSync<object>("context.setUserEmail", email);

        Assert.Equal(email, Dispatcher.CallSync<string?>("context.getUserEmail"));
        Assert.Equal(email, session.Context.GetUserEmail());
    }

    [NativeFact]
    public void ShouldSerializeObjectArgumentsAsJson()
    {
        using var session = new SdkSession();
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();

        Dispatcher.CallSync<object>("context.setKeyPair", new
        {
            publicKey = Convert.ToBase64String(keyPair.PublicKey),
            privateKey = Convert.ToBase64String(keyPair.PrivateKey)
        });

        var stored = Utils.FromJson<KeyPair>(Dispatcher.CallSync<string>("context.getKeyPair"));
        Assert.Equal(keyPair.PublicKey, stored.PublicKey);
        Assert.Equal(keyPair.PrivateKey, stored.PrivateKey);
    }

    [NativeFact]
    public async Task ShouldCorrelateConcurrentCalls()
    {
        using var session = new SdkSession();

        var calls = Enumerable.Range(0, 32)
            .Select(_ => Task.Run(() => Dispatcher.Call<string>("crypto.generateEncodedKeyPair")))
            .ToList();
        var results = await Task.WhenAll(calls);

        var publicKeys = results.Select(result => Convert.ToBase64String(Utils.FromJson<KeyPair>(result).PublicKey));
        Assert.Equal(32, publicKeys.Distinct().Count());
    }

    [NativeFact]
    public async Task ShouldMapUnknownKotlinExceptionsToTheGenericSdkException()
    {
        using var session = new SdkSession();

        var exception = await Assert.ThrowsAsync<SdkException>(() =>
            Dispatcher.Call<object>("context.setApiEnvironment", "NOWHERE"));

        Assert.Equal(typeof(SdkException), exception.GetType());
        Assert.StartsWith("Unhandled exception type: ", exception.Message);
        // The failed call left the context untouched
        Assert.Equal(ApiEnvironment.DEV, session.Context.GetApiEnvironment());
    }

    [NativeFact]
    public async Task ShouldMapSdkExceptionsToTheirType()
    {
        using var session = new SdkSession();

        // No user, key pair or certificate chain in the context, which the SDK checks before doing anything else
        var exception = await Assert.ThrowsAsync<MissingContextFieldException>(() =>
            session.Sdk.GetLockOperations().Unlock(new UnlockOperation(new BaseOperation(Guid.NewGuid()))));

        Assert.NotEmpty(exception.Message);
    }

    [NativeFact]
    public void ShouldAcceptNullArguments()
    {
        using var session = new SdkSession();
        var keyPair = session.Sdk.GetCryptoManager().GenerateKeyPair();
        session.Context.SetKeyPair(keyPair.PublicKey, keyPair.PrivateKey);

        session.Context.SetKeyPairVerified(keyPair.PublicKey);
        Assert.True(session.Context.IsKeyPairVerified());

        // A null argument is passed as a null string, which this operation accepts
        Dispatcher.CallSync<object>("context.setKeyPairVerified", null);
        Assert.False(session.Context.IsKeyPairVerified());
    }
}
