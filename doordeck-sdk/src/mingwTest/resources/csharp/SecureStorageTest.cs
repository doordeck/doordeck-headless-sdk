using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using Doordeck.Headless.Sdk.Utilities;
using Doordeck.Headless.Sdk.Wrapper;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The three callbacks the SDK calls into a host provided <see cref="ISecureStorage"/>. They are invoked directly with
/// the pointers the SDK would pass, so this covers the marshalling and the length protocol without the native library.
/// The callbacks are private, as nothing managed is meant to call them, so they are reached through reflection.
/// </summary>
[Collection(SdkCollection.Name)]
public class SecureStorageTest : IDisposable
{
    private static readonly MethodInfo SetEntry = Method("SetEntry");
    private static readonly MethodInfo GetEntry = Method("GetEntry");
    private static readonly MethodInfo ClearEntries = Method("ClearEntries");

    private static MethodInfo Method(string name) =>
        typeof(SecureStorage).GetMethod(name, BindingFlags.NonPublic | BindingFlags.Static)
        ?? throw new InvalidOperationException($"SecureStorage.{name} not found");

    private readonly InMemorySecureStorage _storage = new();

    public SecureStorageTest()
    {
        SecureStorage.Implementation = _storage;
    }

    public void Dispose()
    {
        SecureStorage.Implementation = null;
    }

    private static void Set(string key, string? value)
    {
        var keyPtr = Marshal.StringToCoTaskMemUTF8(key);
        var valuePtr = value == null ? IntPtr.Zero : Marshal.StringToCoTaskMemUTF8(value);
        try
        {
            SetEntry.Invoke(null, [keyPtr, valuePtr]);
        }
        finally
        {
            Marshal.FreeCoTaskMem(keyPtr);
            if (valuePtr != IntPtr.Zero) Marshal.FreeCoTaskMem(valuePtr);
        }
    }

    private static int Get(string key, IntPtr buffer, int capacity)
    {
        var keyPtr = Marshal.StringToCoTaskMemUTF8(key);
        try
        {
            return (int)GetEntry.Invoke(null, [keyPtr, buffer, capacity])!;
        }
        finally
        {
            Marshal.FreeCoTaskMem(keyPtr);
        }
    }

    /// <summary>Reads an entry the way the SDK does: ask for the length, then read into a buffer of that size.</summary>
    private static string? Read(string key)
    {
        var length = Get(key, IntPtr.Zero, 0);
        if (length < 0) return null;
        if (length == 0) return "";

        var buffer = Marshal.AllocHGlobal(length + 1);
        try
        {
            var written = Get(key, buffer, length + 1);
            Assert.Equal(length, written);
            return Marshal.PtrToStringUTF8(buffer);
        }
        finally
        {
            Marshal.FreeHGlobal(buffer);
        }
    }

    [Fact]
    public void ShouldStoreTokensAndClearThemOnNull()
    {
        Set("cloudAuthToken", "auth");
        Set("cloudRefreshToken", "refresh");
        Set("fusionAuthToken", "fusion");

        Assert.Equal("auth", _storage.CloudAuthToken);
        Assert.Equal("refresh", _storage.CloudRefreshToken);
        Assert.Equal("fusion", _storage.FusionAuthToken);

        // Logout stores a null for the cloud tokens, which must reach the implementation
        Set("cloudAuthToken", null);
        Set("cloudRefreshToken", null);
        Set("fusionAuthToken", null);

        Assert.Null(_storage.CloudAuthToken);
        Assert.Null(_storage.CloudRefreshToken);
        Assert.Equal("fusion", _storage.FusionAuthToken);
    }

    [Fact]
    public void ShouldDecodeBinaryEntries()
    {
        Set("publicKey", "AQID");
        Set("privateKey", "BAUG");
        Set("keyPairVerified", "AQID");

        Assert.Equal(new byte[] { 1, 2, 3 }, _storage.PublicKey);
        Assert.Equal(new byte[] { 4, 5, 6 }, _storage.PrivateKey);
        Assert.Equal(new byte[] { 1, 2, 3 }, _storage.KeyPairVerified);

        Set("keyPairVerified", null);

        Assert.Null(_storage.KeyPairVerified);
        Assert.True(_storage.KeyPairVerifiedCalls > 1);
    }

    [Fact]
    public void ShouldStoreUserAndCertificateChain()
    {
        var first = TestSupport.SelfSignedCertificate("CN=first");
        var second = TestSupport.SelfSignedCertificate("CN=second");
        var chain = new List<X509Certificate> { first, second }.CertificateChainToString();

        Set("userId", "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00");
        Set("userEmail", "user@doordeck.com");
        Set("certificateChain", chain);

        Assert.Equal(Guid.Parse("9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00"), _storage.UserId);
        Assert.Equal("user@doordeck.com", _storage.UserEmail);
        Assert.Equal(2, _storage.CertificateChain!.Count);
        Assert.Equal(second.GetRawCertData(), _storage.CertificateChain[1].GetRawCertData());
    }

    [Fact]
    public void ShouldIgnoreUnknownEntriesAndFailingImplementations()
    {
        Set("somethingNew", "value");
        Assert.Null(_storage.CloudAuthToken);

        Set("publicKey", "not base64");
        Assert.Null(_storage.PublicKey);

        _storage.Throw = true;
        Set("cloudAuthToken", "auth");
        Assert.Equal(-1, Get("cloudAuthToken", IntPtr.Zero, 0));
        ClearEntries.Invoke(null, null);

        SecureStorage.Implementation = null;
        Set("cloudAuthToken", "auth");
        Assert.Equal(-1, Get("cloudAuthToken", IntPtr.Zero, 0));
        ClearEntries.Invoke(null, null);
    }

    [Fact]
    public void ShouldReportMissingEntries()
    {
        Assert.Equal(-1, Get("cloudAuthToken", IntPtr.Zero, 0));
        Assert.Equal(-1, Get("somethingNew", IntPtr.Zero, 0));
        Assert.Null(Read("userId"));
    }

    [Fact]
    public void ShouldReturnUtf8LengthAndWriteNulTerminatedValue()
    {
        _storage.CloudAuthToken = "tökén";
        var bytes = Encoding.UTF8.GetBytes("tökén");

        Assert.Equal(bytes.Length, Get("cloudAuthToken", IntPtr.Zero, 0));
        Assert.Equal("tökén", Read("cloudAuthToken"));

        var buffer = Marshal.AllocHGlobal(bytes.Length + 1);
        try
        {
            Marshal.WriteByte(buffer, bytes.Length, 0xFF);
            Get("cloudAuthToken", buffer, bytes.Length + 1);
            Assert.Equal(0, Marshal.ReadByte(buffer, bytes.Length));
        }
        finally
        {
            Marshal.FreeHGlobal(buffer);
        }
    }

    [Fact]
    public void ShouldNotWriteIntoABufferThatIsTooSmall()
    {
        _storage.CloudAuthToken = "token";
        var buffer = Marshal.AllocHGlobal(5);
        try
        {
            for (var i = 0; i < 5; i++) Marshal.WriteByte(buffer, i, 0xFF);

            // Room for the bytes but not for the terminating NUL
            Assert.Equal(5, Get("cloudAuthToken", buffer, 5));

            for (var i = 0; i < 5; i++) Assert.Equal(0xFF, Marshal.ReadByte(buffer, i));
        }
        finally
        {
            Marshal.FreeHGlobal(buffer);
        }
    }

    [Fact]
    public void ShouldEncodeEntriesTheWayTheSdkReadsThem()
    {
        var certificate = TestSupport.SelfSignedCertificate();
        _storage.PublicKey = [1, 2, 3];
        _storage.PrivateKey = [4, 5, 6];
        _storage.KeyPairVerified = [1, 2, 3];
        _storage.UserId = Guid.Parse("9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00");
        _storage.UserEmail = "user@doordeck.com";
        _storage.CertificateChain = [certificate];
        _storage.FusionAuthToken = "";

        Assert.Equal("AQID", Read("publicKey"));
        Assert.Equal("BAUG", Read("privateKey"));
        Assert.Equal("AQID", Read("keyPairVerified"));
        Assert.Equal("9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00", Read("userId"));
        Assert.Equal("user@doordeck.com", Read("userEmail"));
        Assert.Equal(Convert.ToBase64String(certificate.Export(X509ContentType.Cert)), Read("certificateChain"));
        Assert.Equal("", Read("fusionAuthToken"));
    }

    [Fact]
    public void ShouldClearTheImplementation()
    {
        _storage.CloudAuthToken = "auth";

        ClearEntries.Invoke(null, null);

        Assert.Equal(1, _storage.ClearCalls);
        Assert.Null(_storage.CloudAuthToken);
    }
}
