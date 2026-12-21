using System.IO;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text.Json;
using Doordeck.Headless.Sdk.Wrapper;

namespace WpfSample.Storage;

/// <summary>
///     The SDK's session (tokens, key pair, certificate chain, user) kept in a single file so that it survives
///     restarts: with it, a user who signed in once stays signed in. Passed to the SDK through
///     <see cref="ISecureStorage" />, which replaces the in-memory storage the SDK uses by default.
/// </summary>
/// <remarks>
///     <para>
///         The file is encrypted with the Windows Data Protection API for the current user, so another account
///         on the same machine cannot read it and copying it to another machine makes it unreadable. It is
///         written as a whole on every change, through a temporary file, so a crash mid-write leaves the previous
///         contents rather than a truncated file.
///     </para>
///     <para>
///         The SDK calls these methods from its own native threads, hence the lock. They must not throw: the SDK
///         swallows exceptions from a storage implementation, but a failure to persist would go unnoticed, so the
///         ones that matter are reported on the console instead.
///     </para>
/// </remarks>
public sealed class FileSecureStorage : ISecureStorage
{
    private static readonly JsonSerializerOptions JsonOptions = new() { WriteIndented = true };

    // Ties the protected blob to this application: another DPAPI user of the same Windows account cannot
    // decrypt it without the same entropy.
    private static readonly byte[] Entropy = "WpfSample.Doordeck.Session"u8.ToArray();

    private readonly string _path;
    private readonly Lock _lock = new();
    private Session _session;

    /// <param name="path">Where the session is kept; its directory is created on the first write.</param>
    public FileSecureStorage(string path)
    {
        _path = path;
        _session = Load(path);
    }

    /// <summary>The default location: the current user's local application data, outside any roaming profile.</summary>
    public static string DefaultPath => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "WpfSample",
        "doordeck-session.bin");

    public void AddCloudAuthToken(string? token) => Update(s => s.CloudAuthToken = token);

    public string? GetCloudAuthToken() => Read(s => s.CloudAuthToken);

    public void AddCloudRefreshToken(string? token) => Update(s => s.CloudRefreshToken = token);

    public string? GetCloudRefreshToken() => Read(s => s.CloudRefreshToken);

    public void AddFusionAuthToken(string token) => Update(s => s.FusionAuthToken = token);

    public string? GetFusionAuthToken() => Read(s => s.FusionAuthToken);

    public void AddPublicKey(byte[] publicKey) => Update(s => s.PublicKey = publicKey);

    public byte[]? GetPublicKey() => Read(s => s.PublicKey);

    public void AddPrivateKey(byte[] privateKey) => Update(s => s.PrivateKey = privateKey);

    public byte[]? GetPrivateKey() => Read(s => s.PrivateKey);

    public void SetKeyPairVerified(byte[]? publicKey) => Update(s => s.KeyPairVerified = publicKey);

    public byte[]? GetKeyPairVerified() => Read(s => s.KeyPairVerified);

    public void AddUserId(Guid userId) => Update(s => s.UserId = userId);

    public Guid? GetUserId() => Read(s => s.UserId);

    public void AddUserEmail(string email) => Update(s => s.UserEmail = email);

    public string? GetUserEmail() => Read(s => s.UserEmail);

    // Stored DER-encoded: the certificates come from the SDK already parsed, and the DER form is what loads back
    // without any further conversion.
    public void AddCertificateChain(List<X509Certificate> certificateChain) =>
        Update(s => s.CertificateChain = certificateChain
            .Select(certificate => certificate.Export(X509ContentType.Cert))
            .ToList());

    public List<X509Certificate>? GetCertificateChain() =>
        Read(s => s.CertificateChain?
            .Select(der => (X509Certificate)X509CertificateLoader.LoadCertificate(der))
            .ToList());

    /// <summary>Called by the SDK on logout and account deletion. The file is removed rather than emptied.</summary>
    public void Clear()
    {
        lock (_lock)
        {
            _session = new Session();
            try
            {
                File.Delete(_path);
            }
            catch (Exception exception)
            {
                Console.Error.WriteLine("Failed to delete the stored session: {0}", exception.Message);
            }
        }
    }

    private T Read<T>(Func<Session, T> read)
    {
        lock (_lock)
        {
            return read(_session);
        }
    }

    private void Update(Action<Session> change)
    {
        lock (_lock)
        {
            change(_session);
            Save();
        }
    }

    // The caller holds the lock.
    private void Save()
    {
        try
        {
            var json = JsonSerializer.SerializeToUtf8Bytes(_session, JsonOptions);
            var protectedBytes = ProtectedData.Protect(json, Entropy, DataProtectionScope.CurrentUser);

            Directory.CreateDirectory(Path.GetDirectoryName(_path)!);
            var temporaryPath = _path + ".tmp";
            File.WriteAllBytes(temporaryPath, protectedBytes);
            File.Move(temporaryPath, _path, overwrite: true);
        }
        catch (Exception exception)
        {
            Console.Error.WriteLine("Failed to store the session: {0}", exception.Message);
        }
    }

    // A file that is missing starts an empty session. One that cannot be read (corrupt, or protected by another
    // user) is replaced by an empty session on the next write: there is nothing to recover from it.
    private static Session Load(string path)
    {
        if (!File.Exists(path)) return new Session();

        try
        {
            var protectedBytes = File.ReadAllBytes(path);
            var json = ProtectedData.Unprotect(protectedBytes, Entropy, DataProtectionScope.CurrentUser);
            return JsonSerializer.Deserialize<Session>(json, JsonOptions) ?? new Session();
        }
        catch (Exception exception)
        {
            Console.Error.WriteLine("Discarding the stored session, it could not be read: {0}", exception.Message);
            return new Session();
        }
    }

    /// <summary>
    ///     One property per <see cref="ISecureStorage" /> entry. Byte arrays serialise as Base64, so the plain
    ///     JSON (before protection) stays readable when debugging.
    /// </summary>
    private sealed class Session
    {
        public string? CloudAuthToken { get; set; }
        public string? CloudRefreshToken { get; set; }
        public string? FusionAuthToken { get; set; }
        public byte[]? PublicKey { get; set; }
        public byte[]? PrivateKey { get; set; }
        public byte[]? KeyPairVerified { get; set; }
        public Guid? UserId { get; set; }
        public string? UserEmail { get; set; }
        public List<byte[]>? CertificateChain { get; set; }
    }
}
