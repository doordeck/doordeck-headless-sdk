using System.Windows;
using Doordeck.Headless.Sdk;
using Doordeck.Headless.Sdk.Model;
using WpfSample.Login;
using WpfSample.Storage;

namespace WpfSample;

/// <summary>
///     Interaction logic for App.xaml
/// </summary>
public partial class App
{
    /// <summary>
    ///     Where the SDK keeps the session between runs. Created before the SDK, which reads it during
    ///     initialisation to restore the previous session.
    /// </summary>
    public static readonly FileSecureStorage Storage = new(FileSecureStorage.DefaultPath);

    public static readonly DoordeckSdk Sdk = new(ApiEnvironment.DEV, secureStorageImpl: Storage);

    protected override async void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);

        ShutdownMode = ShutdownMode.OnLastWindowClose;

        // A session restored from the storage goes straight to the dashboard. Anything short of READY (no
        // session, an expired token, a key pair that was never verified or a certificate about to expire) goes
        // through the login, which registers and verifies a fresh key pair.
        Window firstWindow;
        try
        {
            var state = await Sdk.GetContextManager().GetContextState(checkServerInvalidation: false);
            firstWindow = state == ContextState.READY ? new Dashboard.Dashboard() : new LoginWindow();
        }
        catch (Exception exception)
        {
            Console.Error.WriteLine("Failed to read the session state: {0}", exception.Message);
            firstWindow = new LoginWindow();
        }

        firstWindow.Show();
    }

    protected override void OnExit(ExitEventArgs e)
    {
        Sdk.Release();
    }
}
