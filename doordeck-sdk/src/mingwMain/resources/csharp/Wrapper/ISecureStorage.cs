using System.Security.Cryptography.X509Certificates;
using Doordeck.Headless.Sdk.Model;

namespace Doordeck.Headless.Sdk.Wrapper;

public interface ISecureStorage
{
    /// <summary>Stores the cloud auth token. A null token removes the stored one, e.g. on logout.</summary>
    public void AddCloudAuthToken(string? token);

    public string? GetCloudAuthToken();

    /// <summary>Stores the cloud refresh token. A null token removes the stored one, e.g. on logout.</summary>
    public void AddCloudRefreshToken(string? token);

    public string? GetCloudRefreshToken();

    public void AddFusionAuthToken(string token);

    public string? GetFusionAuthToken();

    public void AddPublicKey(byte[] publicKey);

    public byte[]? GetPublicKey();

    public void AddPrivateKey(byte[] privateKey);

    public byte[]? GetPrivateKey();

    public void SetKeyPairVerified(byte[]? publicKey);

    public byte[]? GetKeyPairVerified();

    public void AddUserId(Guid userId);

    public Guid? GetUserId();

    public void AddUserEmail(string email);

    public string? GetUserEmail();

    public void AddCertificateChain(List<X509Certificate> certificateChain);

    public List<X509Certificate>? GetCertificateChain();

    public void Clear();
}