using System.Runtime.InteropServices;
using System.Text;
using Doordeck.Headless.Sdk.Utilities;

namespace Doordeck.Headless.Sdk.Wrapper;

/// <summary>
/// Adapts a host <see cref="ISecureStorage"/> to the three entry callbacks the SDK expects. The SDK addresses entries
/// by name and stores opaque strings; the typing happens here.
/// </summary>
internal static class SecureStorage
{
    public static ISecureStorage? Implementation { get; set; }

    // Entry names agreed with SecureStorageKeys on the Kotlin side.
    private const string CloudAuthTokenKey = "cloudAuthToken";
    private const string CloudRefreshTokenKey = "cloudRefreshToken";
    private const string FusionAuthTokenKey = "fusionAuthToken";
    private const string PublicKeyKey = "publicKey";
    private const string PrivateKeyKey = "privateKey";
    private const string KeyPairVerifiedKey = "keyPairVerified";
    private const string UserIdKey = "userId";
    private const string UserEmailKey = "userEmail";
    private const string CertificateChainKey = "certificateChain";

    public static class Delegates
    {
        [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
        public delegate void SetEntryDelegate(IntPtr key, IntPtr value);

        [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
        public delegate int GetEntryDelegate(IntPtr key, IntPtr buffer, int capacity);

        [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
        public delegate void ClearEntriesDelegate();
    }

    // Held in static fields for the lifetime of the process: the SDK keeps these pointers, so the delegates they
    // came from must stay reachable.
    private static readonly Delegates.SetEntryDelegate SetEntryDelegate = SetEntry;
    private static readonly Delegates.GetEntryDelegate GetEntryDelegate = GetEntry;
    private static readonly Delegates.ClearEntriesDelegate ClearEntriesDelegate = ClearEntries;

    internal static void Register() =>
        Native.SetSecureStorage(
            Marshal.GetFunctionPointerForDelegate(SetEntryDelegate),
            Marshal.GetFunctionPointerForDelegate(GetEntryDelegate),
            Marshal.GetFunctionPointerForDelegate(ClearEntriesDelegate));

    // Must never throw: these run on a native stack, where an escaping exception would terminate the process.
    private static void SetEntry(IntPtr key, IntPtr value)
    {
        try
        {
            if (Implementation is not { } implementation) return;

            var name = Marshal.PtrToStringUTF8(key);
            if (name == null) return;

            var entry = value == IntPtr.Zero ? null : Marshal.PtrToStringUTF8(value);

            switch (name)
            {
                // The SDK clears these two tokens by storing a null value (logout, account deletion), so the null
                // has to reach the implementation rather than being dropped here.
                case CloudAuthTokenKey:
                    implementation.AddCloudAuthToken(entry);
                    break;
                case CloudRefreshTokenKey:
                    implementation.AddCloudRefreshToken(entry);
                    break;
                case FusionAuthTokenKey when entry != null:
                    implementation.AddFusionAuthToken(entry);
                    break;
                case PublicKeyKey when entry != null:
                    implementation.AddPublicKey(entry.DecodeBase64ToByteArray());
                    break;
                case PrivateKeyKey when entry != null:
                    implementation.AddPrivateKey(entry.DecodeBase64ToByteArray());
                    break;
                case KeyPairVerifiedKey:
                    implementation.SetKeyPairVerified(entry?.DecodeBase64ToByteArray());
                    break;
                case UserIdKey when entry != null:
                    implementation.AddUserId(new Guid(entry));
                    break;
                case UserEmailKey when entry != null:
                    implementation.AddUserEmail(entry);
                    break;
                case CertificateChainKey when entry != null:
                    implementation.AddCertificateChain(entry.StringToCertificateChain());
                    break;
            }
        }
        catch
        {
            // A failing host storage must not take the process down; the SDK keeps working from memory.
        }
    }

    private static int GetEntry(IntPtr key, IntPtr buffer, int capacity)
    {
        try
        {
            if (Implementation is not { } implementation) return -1;

            var name = Marshal.PtrToStringUTF8(key);
            if (name == null) return -1;

            var entry = name switch
            {
                CloudAuthTokenKey => implementation.GetCloudAuthToken(),
                CloudRefreshTokenKey => implementation.GetCloudRefreshToken(),
                FusionAuthTokenKey => implementation.GetFusionAuthToken(),
                PublicKeyKey => implementation.GetPublicKey()?.EncodeByteArrayToBase64(),
                PrivateKeyKey => implementation.GetPrivateKey()?.EncodeByteArrayToBase64(),
                KeyPairVerifiedKey => implementation.GetKeyPairVerified()?.EncodeByteArrayToBase64(),
                UserIdKey => implementation.GetUserId()?.ToString(),
                UserEmailKey => implementation.GetUserEmail(),
                CertificateChainKey => implementation.GetCertificateChain()?.CertificateChainToString(),
                _ => null
            };

            if (entry == null) return -1;

            // UTF-8 to match Kotlin/Native's toKString on the other side.
            var bytes = Encoding.UTF8.GetBytes(entry);

            // A null buffer, or one too small, is how the SDK asks for the length before allocating.
            if (buffer != IntPtr.Zero && capacity > bytes.Length)
            {
                Marshal.Copy(bytes, 0, buffer, bytes.Length);
                Marshal.WriteByte(buffer, bytes.Length, 0);
            }

            return bytes.Length;
        }
        catch
        {
            return -1;
        }
    }

    private static void ClearEntries()
    {
        try
        {
            Implementation?.Clear();
        }
        catch
        {
            // See SetEntry.
        }
    }
}
