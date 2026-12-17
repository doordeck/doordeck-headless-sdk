using System.Net;
using System.Text.Json;
using Doordeck.Headless.Sdk.Model;
using Doordeck.Headless.Sdk.Model.Responses;
using Doordeck.Headless.Sdk.Utilities;
using Xunit;
using DayOfWeek = Doordeck.Headless.Sdk.Model.DayOfWeek;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// Reading responses shaped like the ones the Kotlin side of the Windows target emits: timestamps come as epoch
/// seconds, either as a number or as a string depending on the model, durations as seconds, and binary values as
/// base64.
/// </summary>
public class ResponseModelTest
{
    [Fact]
    public void ShouldReadLockResponse()
    {
        const string json = """
            {
              "id": "0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a",
              "name": "Front door",
              "start": "1704164645",
              "end": null,
              "role": "ADMIN",
              "settings": {
                "unlockTime": 5.0,
                "permittedAddresses": ["10.0.0.1", "::1"],
                "defaultName": "Front door",
                "usageRequirements": {
                  "time": [{ "start": "08:00", "end": "18:00", "timezone": "UTC", "days": ["MONDAY", "SUNDAY"] }],
                  "location": { "latitude": 51.5, "longitude": -0.12, "enabled": true, "radius": 50, "accuracy": 100 }
                },
                "unlockBetweenWindow": { "start": "09:00", "end": "17:00", "timezone": "UTC", "days": ["TUESDAY"], "exceptions": ["2025-12-25"] },
                "tiles": ["9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00"],
                "hidden": false,
                "directAccessEndpoints": ["https://lock.local/unlock"],
                "capabilities": { "OPEN_HOURS": "SUPPORTED", "BATCH_SHARING_25": "UNSUPPORTED" }
              },
              "state": { "connected": true },
              "favourite": true
            }
            """;

        var lockResponse = Utils.FromJson<LockResponse>(json);

        Assert.Equal("Front door", lockResponse.Name);
        Assert.Equal(TestSupport.Instant, lockResponse.Start);
        Assert.Null(lockResponse.End);
        Assert.Equal(UserRole.ADMIN, lockResponse.Role);
        Assert.True(lockResponse.Favourite);
        Assert.True(lockResponse.State.Connected);
        var settings = lockResponse.Settings;
        Assert.Equal(TimeSpan.FromSeconds(5), settings.UnlockTime);
        Assert.Equal([IPAddress.Parse("10.0.0.1"), IPAddress.IPv6Loopback], settings.PermittedAddresses);
        Assert.Single(settings.Tiles);
        Assert.Equal(new Uri("https://lock.local/unlock"), settings.DirectAccessEndpoints[0]);
        Assert.Equal(CapabilityStatus.SUPPORTED, settings.Capabilities[CapabilityType.OPEN_HOURS]);
        Assert.Equal(CapabilityStatus.UNSUPPORTED, settings.Capabilities[CapabilityType.BATCH_SHARING_25]);
        var time = Assert.Single(settings.UsageRequirements!.Time!);
        Assert.Equal(new TimeOnly(8, 0), time.Start);
        Assert.Equal(new TimeOnly(18, 0), time.End);
        Assert.Equal("UTC", time.Timezone.Id);
        Assert.Equal([DayOfWeek.MONDAY, DayOfWeek.SUNDAY], time.Days);
        Assert.True(settings.UsageRequirements.Location!.Enabled);
        Assert.Equal(50, settings.UsageRequirements.Location.Radius);
        var window = settings.UnlockBetweenWindow!;
        Assert.Equal(new TimeOnly(17, 0), window.End);
        Assert.Equal([new DateOnly(2025, 12, 25)], window.Exceptions);
    }

    [Fact]
    public void ShouldReadAuditResponse()
    {
        const string json = """
            [{
              "deviceId": "0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a",
              "timestamp": "1704164645.5",
              "type": "DOOR_UNLOCK",
              "issuer": { "userId": "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00", "email": "user@doordeck.com", "ip": "10.0.0.1" },
              "subject": null,
              "rejected": false,
              "userAgent": { "type": "KMP_SDK_WINDOWS", "version": "1.2.3" }
            }]
            """;

        var audit = Assert.Single(Utils.FromJson<List<AuditResponse>>(json));

        Assert.Equal(TestSupport.Instant.AddMilliseconds(500), audit.Timestamp);
        Assert.Equal(AuditEvent.DOOR_UNLOCK, audit.Type);
        Assert.Equal("user@doordeck.com", audit.Issuer.Email);
        Assert.Equal(IPAddress.Parse("10.0.0.1"), audit.Issuer.Ip);
        Assert.Null(audit.Subject);
        Assert.False(audit.Rejected);
        Assert.Equal(AuditUserAgentType.KMP_SDK_WINDOWS, audit.UserAgent!.Type);
        Assert.Equal("1.2.3", audit.UserAgent.Version);
    }

    [Fact]
    public void ShouldReadUserLockResponseWithNumericTimestamps()
    {
        const string json = """
            {
              "userId": "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00",
              "email": "user@doordeck.com",
              "publicKey": "AQID",
              "displayName": null,
              "orphan": false,
              "foreign": true,
              "role": "USER",
              "start": 1704164645.0,
              "end": null
            }
            """;

        var user = Utils.FromJson<UserLockResponse>(json);

        Assert.Equal(new byte[] { 1, 2, 3 }, user.PublicKey);
        Assert.Equal(UserRole.USER, user.Role);
        Assert.Equal(TestSupport.Instant, user.Start);
        Assert.Null(user.End);
        Assert.True(user.Foreign);
    }

    [Fact]
    public void ShouldReadAccountResponses()
    {
        var certificate = TestSupport.SelfSignedCertificate();
        var encoded = Convert.ToBase64String(certificate.Export(
            System.Security.Cryptography.X509Certificates.X509ContentType.Cert));

        var token = Utils.FromJson<TokenResponse>("""{"authToken":"auth","refreshToken":"refresh"}""");
        var details = Utils.FromJson<UserDetailsResponse>(
            """{"email":"user@doordeck.com","displayName":null,"emailVerified":true,"publicKey":"AQID"}""");
        var registered = Utils.FromJson<RegisterEphemeralKeyResponse>(
            $$"""{"certificateChain":["{{encoded}}","{{encoded}}"],"userId":"9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00"}""");
        var secondFactor = Utils.FromJson<RegisterEphemeralKeyWithSecondaryAuthenticationResponse>("""{"method":"EMAIL"}""");

        Assert.Equal("auth", token.AuthToken);
        Assert.Equal("refresh", token.RefreshToken);
        Assert.True(details.EmailVerified);
        Assert.Equal(new byte[] { 1, 2, 3 }, details.PublicKey);
        Assert.Equal(2, registered.CertificateChain.Count);
        Assert.Equal(certificate.GetRawCertData(), registered.CertificateChain[0].GetRawCertData());
        Assert.Equal(TwoFactorMethod.EMAIL, secondFactor.Method);
    }

    [Fact]
    public void ShouldReadApplicationUserAndOwnerResponses()
    {
        var user = Utils.FromJson<ApplicationUserResponse>($$"""
            {
              "userId": "9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00",
              "foreignKey": null, "displayName": "Ada", "email": "user@doordeck.com",
              "emailVerified": true, "telephone": null, "telephoneVerified": false,
              "emailIndexed": true, "telephoneIndexed": false, "foreignKeyIndexed": false,
              "lastUpdated": {{TestSupport.InstantSeconds}}
            }
            """);
        var owner = Utils.FromJson<ApplicationOwnerDetailsResponse>("""
            {"userId":"9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00","email":"owner@doordeck.com","displayName":null,"orphan":false,"foreign":false}
            """);

        Assert.Equal(TestSupport.Instant, user.LastUpdated);
        Assert.Equal("Ada", user.DisplayName);
        Assert.Equal("owner@doordeck.com", owner.Email);
    }

    [Fact]
    public void ShouldReadFusionResponsesWithTheirController()
    {
        var configuration = Utils.FromJson<IntegrationConfigurationResponse>("""
            {
              "doordeck": { "id": "0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a", "name": "Front door", "role": "ADMIN" },
              "service": { "state": "RUNNING" },
              "integration": { "key": { "type": "demo", "port": 8080 }, "metadata": { "serial": "123" } }
            }
            """);
        var state = Utils.FromJson<DoorStateResponse>("""{"state":"STOPPED"}""");

        Assert.Equal(UserRole.ADMIN, configuration.Doordeck!.Role);
        Assert.Equal(ServiceStateType.RUNNING, configuration.Service!.State);
        var demo = Assert.IsType<DemoController>(configuration.Integration!.Key);
        Assert.Equal(8080, demo.Port);
        Assert.Equal("123", configuration.Integration.Metadata["serial"]);
        Assert.Equal(ServiceStateType.STOPPED, state.State);
    }

    [Fact]
    public void ShouldReadSiteResponses()
    {
        var site = Utils.FromJson<SiteResponse>($$"""
            {
              "id": "0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a", "name": "Head office", "colour": "#00283C",
              "longitude": -0.12, "latitude": 51.5, "radius": 100,
              "created": {{TestSupport.InstantSeconds}}, "updated": "{{TestSupport.InstantSeconds + 60}}"
            }
            """);
        var user = Utils.FromJson<UserForSiteResponse>("""
            {"userId":"9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00","email":"user@doordeck.com","displayName":null,"orphan":false,"foreign":true}
            """);

        Assert.Equal("Head office", site.Name);
        Assert.Equal("#00283C", site.Colour);
        Assert.Equal(100, site.Radius);
        Assert.Equal(TestSupport.Instant, site.Created);
        Assert.Equal(TestSupport.Instant.AddMinutes(1), site.Updated);
        Assert.Equal("user@doordeck.com", user.Email);
        Assert.True(user.Foreign);
    }

    [Fact]
    public void ShouldReadTileResponse()
    {
        var tile = Utils.FromJson<TileLocksResponse>("""
            {"siteId":"0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a","tileId":"9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00","deviceIds":["0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2b"]}
            """);

        Assert.Equal(Guid.Parse("9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00"), tile.TileId);
        Assert.Equal([Guid.Parse("0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2b")], tile.DeviceIds);
    }

    [Fact]
    public void ShouldReadHelperResponses()
    {
        var login = Utils.FromJson<AssistedLoginResponse>("""{"requiresVerification":true,"requiresRetry":false}""");
        var registered = Utils.FromJson<AssistedRegisterEphemeralKeyResponse>("""{"requiresVerification":false,"requiresRetry":true}""");
        // Server time is the one response in milliseconds
        var serverTime = Utils.FromJson<ServerTimeResponse>($$"""{"now":{{TestSupport.InstantSeconds * 1000 + 250}}}""");

        Assert.True(login.RequiresVerification);
        Assert.False(login.RequiresRetry);
        Assert.True(registered.RequiresRetry);
        Assert.Equal(TestSupport.Instant.AddMilliseconds(250), serverTime.Now);
    }

    [Fact]
    public void ShouldReadKeyPairAndContextState()
    {
        var keyPair = Utils.FromJson<KeyPair>("""{"publicKey":"AQID","privateKey":"BAUG"}""");

        Assert.Equal(new byte[] { 1, 2, 3 }, keyPair.PublicKey);
        Assert.Equal(new byte[] { 4, 5, 6 }, keyPair.PrivateKey);
        Assert.Equal(ContextState.KEY_PAIR_IS_NOT_VERIFIED, Utils.FromJson<ContextState>("\"KEY_PAIR_IS_NOT_VERIFIED\""));
    }

    [Fact]
    public void ShouldIgnoreUnknownMembers()
    {
        var token = Utils.FromJson<TokenResponse>("""{"authToken":"auth","refreshToken":"refresh","future":{"nested":true}}""");

        Assert.Equal("auth", token.AuthToken);
    }

    [Fact]
    public void ShouldReadSuccessfulResult()
    {
        var result = Utils.FromJson<ResultData<TokenResponse>>(
            """{"success":{"result":{"authToken":"auth","refreshToken":"refresh"}},"failure":null}""");

        Assert.True(result.IsSuccess);
        Assert.False(result.IsFailure);
        Assert.Equal("auth", result.Success!.Result!.AuthToken);
    }

    [Theory]
    [InlineData("""{"success":{"result":null}}""")]
    [InlineData("""{"success":{}}""")]
    public void ShouldReadSuccessfulResultWithoutValue(string json)
    {
        var result = Utils.FromJson<ResultData<object>>(json);

        Assert.True(result.IsSuccess);
        Assert.Null(result.Success!.Result);
    }

    [Fact]
    public void ShouldReadFailedResult()
    {
        var result = Utils.FromJson<ResultData<TokenResponse>>("""
            {"success":null,"failure":{"exceptionType":"com.doordeck.multiplatform.sdk.exceptions.UnauthorizedException","exceptionMessage":"Token expired"}}
            """);

        Assert.True(result.IsFailure);
        Assert.False(result.IsSuccess);
        var exception = Assert.IsType<UnauthorizedException>(result.Failure!.ToException());
        Assert.Equal("Token expired", exception.Message);
    }

    [Fact]
    public void ShouldFailOnMissingRequiredMember()
    {
        Assert.Throws<JsonException>(() => Utils.FromJson<TokenResponse>("""{"authToken":"auth"}"""));
    }
}
