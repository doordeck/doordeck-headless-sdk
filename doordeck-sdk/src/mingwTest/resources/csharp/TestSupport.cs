using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text.Json;
using Doordeck.Headless.Sdk.Model;
using Doordeck.Headless.Sdk.Wrapper;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

internal static class TestSupport
{
    /// <summary>
    /// A throwaway self-signed certificate, so that no fixture has to be checked in. Valid for a year: the SDK treats
    /// a certificate that expires within its minimum lifetime of seven days as already expired.
    /// </summary>
    public static X509Certificate2 SelfSignedCertificate(string subject = "CN=Doordeck test") =>
        SelfSignedCertificate(subject, DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddDays(365));

    public static X509Certificate2 SelfSignedCertificate(string subject, DateTimeOffset notBefore, DateTimeOffset notAfter)
    {
        using var key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        var request = new CertificateRequest(subject, key, HashAlgorithmName.SHA256);
        return request.CreateSelfSigned(notBefore, notAfter);
    }

    public static JsonElement Parse(string json) => JsonDocument.Parse(json).RootElement.Clone();

    /// <summary>The epoch seconds of a UTC instant, the unit the SDK uses for most timestamps.</summary>
    public static readonly DateTime Instant = new(2024, 1, 2, 3, 4, 5, DateTimeKind.Utc);
    public const long InstantSeconds = 1704164645L;
}

/// <summary>
/// The native library the wrapper binds to. It is only present next to the test assembly when it has been built,
/// see the project file.
/// </summary>
internal static class NativeSdk
{
    public const string LibraryName = "Doordeck.Headless.Sdk.dll";

    public static bool IsAvailable { get; } = File.Exists(Path.Combine(AppContext.BaseDirectory, LibraryName));
}

/// <summary>A test that needs the native library, skipped when it has not been built.</summary>
[AttributeUsage(AttributeTargets.Method)]
public sealed class NativeFactAttribute : FactAttribute
{
    public NativeFactAttribute()
    {
        if (!NativeSdk.IsAvailable)
        {
            Skip = $"{NativeSdk.LibraryName} is not next to the test assembly, build it with ./gradlew linkReleaseSharedMingwX64";
        }
    }
}

/// <summary>
/// The SDK is a single instance per process and the wrapper keeps the host storage in a static, so every test touching
/// either runs in this collection, one at a time.
/// </summary>
[CollectionDefinition(Name, DisableParallelization = true)]
public class SdkCollection
{
    public const string Name = "SDK process state";
}

/// <summary>
/// A running SDK for the duration of a test, released when the test ends so that the next one can start its own. The
/// context the SDK keeps across releases is cleared first unless the test is about what gets restored.
/// </summary>
internal sealed class SdkSession : IDisposable
{
    public DoordeckSdk Sdk { get; }

    public SdkSession(
        string? cloudAuthToken = null,
        string? cloudRefreshToken = null,
        string? fusionHost = null,
        ISecureStorage? secureStorage = null,
        bool clearContext = true)
    {
        Sdk = new DoordeckSdk(ApiEnvironment.DEV, cloudAuthToken, cloudRefreshToken, fusionHost, secureStorage, false);
        if (clearContext)
        {
            Sdk.GetContextManager().ClearContext();
        }
    }

    public ContextManager Context => Sdk.GetContextManager();

    public void Dispose() => Sdk.Release();
}

/// <summary>An <see cref="ISecureStorage"/> that records what the wrapper hands it.</summary>
internal class InMemorySecureStorage : ISecureStorage
{
    public bool Throw { get; set; }
    public string? CloudAuthToken { get; set; }
    public string? CloudRefreshToken { get; set; }
    public string? FusionAuthToken { get; set; }
    public byte[]? PublicKey { get; set; }
    public byte[]? PrivateKey { get; set; }
    public byte[]? KeyPairVerified { get; set; }
    public int KeyPairVerifiedCalls { get; private set; }
    public Guid? UserId { get; set; }
    public string? UserEmail { get; set; }
    public List<X509Certificate>? CertificateChain { get; set; }
    public int ClearCalls { get; private set; }

    private void MaybeThrow()
    {
        if (Throw) throw new InvalidOperationException("storage unavailable");
    }

    public void AddCloudAuthToken(string? token) { MaybeThrow(); CloudAuthToken = token; }
    public string? GetCloudAuthToken() { MaybeThrow(); return CloudAuthToken; }
    public void AddCloudRefreshToken(string? token) { MaybeThrow(); CloudRefreshToken = token; }
    public string? GetCloudRefreshToken() { MaybeThrow(); return CloudRefreshToken; }
    public void AddFusionAuthToken(string token) { MaybeThrow(); FusionAuthToken = token; }
    public string? GetFusionAuthToken() { MaybeThrow(); return FusionAuthToken; }
    public void AddPublicKey(byte[] publicKey) { MaybeThrow(); PublicKey = publicKey; }
    public byte[]? GetPublicKey() { MaybeThrow(); return PublicKey; }
    public void AddPrivateKey(byte[] privateKey) { MaybeThrow(); PrivateKey = privateKey; }
    public byte[]? GetPrivateKey() { MaybeThrow(); return PrivateKey; }
    public void SetKeyPairVerified(byte[]? publicKey) { MaybeThrow(); KeyPairVerifiedCalls++; KeyPairVerified = publicKey; }
    public byte[]? GetKeyPairVerified() { MaybeThrow(); return KeyPairVerified; }
    public void AddUserId(Guid userId) { MaybeThrow(); UserId = userId; }
    public Guid? GetUserId() { MaybeThrow(); return UserId; }
    public void AddUserEmail(string email) { MaybeThrow(); UserEmail = email; }
    public string? GetUserEmail() { MaybeThrow(); return UserEmail; }
    public void AddCertificateChain(List<X509Certificate> certificateChain) { MaybeThrow(); CertificateChain = certificateChain; }
    public List<X509Certificate>? GetCertificateChain() { MaybeThrow(); return CertificateChain; }

    public void Clear()
    {
        MaybeThrow();
        ClearCalls++;
        CloudAuthToken = null;
        CloudRefreshToken = null;
        FusionAuthToken = null;
        PublicKey = null;
        PrivateKey = null;
        KeyPairVerified = null;
        UserId = null;
        UserEmail = null;
        CertificateChain = null;
    }
}
