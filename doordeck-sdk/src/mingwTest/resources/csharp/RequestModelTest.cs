using System.Net;
using System.Security.Cryptography.X509Certificates;
using System.Text.Json;
using Doordeck.Headless.Sdk.Model;
using Doordeck.Headless.Sdk.Utilities;
using Xunit;
using DayOfWeek = Doordeck.Headless.Sdk.Model.DayOfWeek;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The JSON the request models produce, checked against what the Kotlin side of the Windows target declares. The
/// payloads are built the way the wrapper classes build them, so that the polymorphic models are serialized through
/// their declared interface like in <see cref="Wrapper.Platform.AddAuthKey"/>.
/// </summary>
public class RequestModelTest
{
    private static readonly Guid ApplicationId = Guid.Parse("9b7c1b4e-0f9a-4c2e-9d6e-2a6c5d3e1f00");
    private static readonly Guid LockId = Guid.Parse("0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a");

    private static JsonElement AddAuthKeyPayload(IAuthKey key) =>
        TestSupport.Parse(new { applicationId = ApplicationId, key }.ToJson());

    [Fact]
    public void ShouldSerializeRsaKeyWithItsDiscriminator()
    {
        var key = AddAuthKeyPayload(new RsaKey("sig", "my-rsa-key", "AQAB", "modulus", "RS256")).GetProperty("key");

        Assert.Equal("rsa", key.GetProperty("type").GetString());
        Assert.Equal("RSA", key.GetProperty("kty").GetString());
        Assert.Equal("sig", key.GetProperty("use").GetString());
        Assert.Equal("my-rsa-key", key.GetProperty("kid").GetString());
        Assert.Equal("RS256", key.GetProperty("alg").GetString());
        Assert.Equal("AQAB", key.GetProperty("e").GetString());
        Assert.Equal("modulus", key.GetProperty("n").GetString());
    }

    [Fact]
    public void ShouldSerializeEcKeyWithItsDiscriminator()
    {
        var key = AddAuthKeyPayload(new EcKey("sig", "my-ec-key", "P-256", "x", "y")).GetProperty("key");

        Assert.Equal("ec", key.GetProperty("type").GetString());
        Assert.Equal("EC", key.GetProperty("kty").GetString());
        Assert.Equal("P-256", key.GetProperty("crv").GetString());
        Assert.Equal("x", key.GetProperty("x").GetString());
        Assert.Equal("y", key.GetProperty("y").GetString());
        Assert.Equal(JsonValueKind.Null, key.GetProperty("alg").ValueKind);
    }

    [Fact]
    public void ShouldSerializeEd25519KeyWithItsDiscriminator()
    {
        var key = AddAuthKeyPayload(new Ed25519Key("sig", "my-ed25519-key", "Ed25519", "x", "EdDSA")).GetProperty("key");

        Assert.Equal("ed25519", key.GetProperty("type").GetString());
        Assert.Equal("OKP", key.GetProperty("kty").GetString());
        Assert.Equal("Ed25519", key.GetProperty("crv").GetString());
        Assert.Equal("x", key.GetProperty("x").GetString());
        Assert.Equal("EdDSA", key.GetProperty("alg").GetString());
    }

    [Fact]
    public void ShouldSerializeAkpKeyWithItsDiscriminator()
    {
        var payload = AddAuthKeyPayload(new AkpKey("sig", "my-ml-dsa-key", "ML-DSA-44", "pub"));
        var key = payload.GetProperty("key");

        Assert.Equal(ApplicationId.ToString(), payload.GetProperty("applicationId").GetString());
        Assert.Equal("akp", key.GetProperty("type").GetString());
        Assert.Equal("AKP", key.GetProperty("kty").GetString());
        Assert.Equal("sig", key.GetProperty("use").GetString());
        Assert.Equal("my-ml-dsa-key", key.GetProperty("kid").GetString());
        Assert.Equal("ML-DSA-44", key.GetProperty("alg").GetString());
        Assert.Equal("pub", key.GetProperty("pub").GetString());
    }

    [Fact]
    public void ShouldSerializeCreateApplicationWithUrisAsStrings()
    {
        var data = new CreateApplication(
            "Test application",
            "Doordeck",
            "1 Main Street",
            privacyPolicy: new Uri("https://doordeck.com/privacy"),
            emailPreferences: new EmailPreferences(
                senderName: "Doordeck",
                callToAction: new EmailCallToAction(new Uri("https://doordeck.com/app"), "Headline", "Open")));

        var json = TestSupport.Parse(data.ToJson());

        Assert.Equal("Test application", json.GetProperty("name").GetString());
        Assert.Equal("Doordeck", json.GetProperty("companyName").GetString());
        Assert.Equal("1 Main Street", json.GetProperty("mailingAddress").GetString());
        Assert.Equal("https://doordeck.com/privacy", json.GetProperty("privacyPolicy").GetString());
        Assert.Equal(JsonValueKind.Null, json.GetProperty("supportContact").ValueKind);
        Assert.Equal(JsonValueKind.Null, json.GetProperty("logoUrl").ValueKind);
        var preferences = json.GetProperty("emailPreferences");
        Assert.Equal("Doordeck", preferences.GetProperty("senderName").GetString());
        Assert.Equal(JsonValueKind.Null, preferences.GetProperty("senderEmail").ValueKind);
        var callToAction = preferences.GetProperty("callToAction");
        Assert.Equal("https://doordeck.com/app", callToAction.GetProperty("actionTarget").GetString());
        Assert.Equal("Headline", callToAction.GetProperty("headline").GetString());
        Assert.Equal("Open", callToAction.GetProperty("actionText").GetString());
    }

    [Fact]
    public void ShouldSerializeBaseOperationTimesAsEpochMilliseconds()
    {
        var certificate = TestSupport.SelfSignedCertificate();
        byte[] privateKey = [1, 2, 3, 4];
        var userId = Guid.NewGuid();
        var jti = Guid.NewGuid();
        var operation = new BaseOperation(userId, [certificate], privateKey, LockId, TestSupport.Instant,
            TestSupport.Instant.AddSeconds(1), TestSupport.Instant.AddSeconds(61), jti);

        var json = TestSupport.Parse(new UnlockOperation(operation).ToJson()).GetProperty("baseOperation");

        Assert.Equal(userId.ToString(), json.GetProperty("userId").GetString());
        Assert.Equal(LockId.ToString(), json.GetProperty("lockId").GetString());
        Assert.Equal(jti.ToString(), json.GetProperty("jti").GetString());
        Assert.Equal(TestSupport.InstantSeconds * 1000, json.GetProperty("notBefore").GetInt64());
        Assert.Equal((TestSupport.InstantSeconds + 1) * 1000, json.GetProperty("issuedAt").GetInt64());
        Assert.Equal((TestSupport.InstantSeconds + 61) * 1000, json.GetProperty("expiresAt").GetInt64());
        Assert.Equal(Convert.ToBase64String(privateKey), json.GetProperty("userPrivateKey").GetString());
        var chain = json.GetProperty("userCertificateChain");
        Assert.Equal(1, chain.GetArrayLength());
        Assert.Equal(Convert.ToBase64String(certificate.Export(X509ContentType.Cert)), chain[0].GetString());
    }

    [Fact]
    public void ShouldDefaultBaseOperationToTheNextMinute()
    {
        var before = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

        var json = TestSupport.Parse(new UnlockOperation(new BaseOperation(LockId)).ToJson());
        var operation = json.GetProperty("baseOperation");

        var after = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        var notBefore = operation.GetProperty("notBefore").GetInt64();
        var issuedAt = operation.GetProperty("issuedAt").GetInt64();
        var expiresAt = operation.GetProperty("expiresAt").GetInt64();
        Assert.InRange(notBefore, before, after);
        Assert.InRange(issuedAt, before, after);
        Assert.InRange(expiresAt - issuedAt, 60_000 - 1_000, 60_000 + 1_000);
        Assert.NotEqual(Guid.Empty, Guid.Parse(operation.GetProperty("jti").GetString()!));
        // The context supplies these when they are not given
        Assert.Equal(JsonValueKind.Null, operation.GetProperty("userId").ValueKind);
        Assert.Equal(JsonValueKind.Null, operation.GetProperty("userCertificateChain").ValueKind);
        Assert.Equal(JsonValueKind.Null, operation.GetProperty("userPrivateKey").ValueKind);
        Assert.Equal(JsonValueKind.Null, json.GetProperty("directAccessEndpoints").ValueKind);
    }

    [Fact]
    public void ShouldSerializeShareLockTimesAsEpochSeconds()
    {
        var targetUserId = Guid.NewGuid();
        byte[] publicKey = [9, 8, 7];
        var share = new ShareLock(targetUserId, UserRole.ADMIN, publicKey, TestSupport.Instant, null);

        var json = TestSupport.Parse(new ShareLockOperation(new BaseOperation(LockId), share).ToJson())
            .GetProperty("shareLock");

        Assert.Equal(targetUserId.ToString(), json.GetProperty("targetUserId").GetString());
        Assert.Equal("ADMIN", json.GetProperty("targetUserRole").GetString());
        Assert.Equal(Convert.ToBase64String(publicKey), json.GetProperty("targetUserPublicKey").GetString());
        Assert.Equal(TestSupport.InstantSeconds, json.GetProperty("start").GetInt64());
        Assert.Equal(JsonValueKind.Null, json.GetProperty("end").ValueKind);
    }

    [Fact]
    public void ShouldSerializeBatchShareAndRevokeUsers()
    {
        var first = Guid.NewGuid();
        var second = Guid.NewGuid();

        var batch = TestSupport.Parse(new BatchShareLockOperation(new BaseOperation(LockId),
        [
            new ShareLock(first, UserRole.USER, [1]),
            new ShareLock(second, UserRole.ADMIN, [2])
        ]).ToJson());
        var revoke = TestSupport.Parse(new RevokeAccessToLockOperation(new BaseOperation(LockId), [first, second]).ToJson());

        Assert.Equal(2, batch.GetProperty("users").GetArrayLength());
        Assert.Equal("USER", batch.GetProperty("users")[0].GetProperty("targetUserRole").GetString());
        Assert.Equal([first.ToString(), second.ToString()],
            revoke.GetProperty("users").EnumerateArray().Select(user => user.GetString()).ToList());
    }

    [Fact]
    public void ShouldSerializeUnlockDurationAsSeconds()
    {
        var operation = new UpdateSecureSettingUnlockDuration(new BaseOperation(LockId), TimeSpan.FromSeconds(30));

        var json = TestSupport.Parse(operation.ToJson());

        Assert.Equal(30, json.GetProperty("unlockDuration").GetInt32());
    }

    [Fact]
    public void ShouldSerializeUnlockBetweenAsTheSdkExpects()
    {
        var unlockBetween = new UnlockBetween(new TimeOnly(8, 0), new TimeOnly(17, 30), TimeZoneInfo.Utc,
            [DayOfWeek.MONDAY, DayOfWeek.FRIDAY], [new DateOnly(2025, 12, 25)]);

        var json = TestSupport.Parse(new UpdateSecureSettingUnlockBetween(new BaseOperation(LockId), unlockBetween).ToJson())
            .GetProperty("unlockBetween");

        Assert.Equal("08:00", json.GetProperty("start").GetString());
        Assert.Equal("17:30", json.GetProperty("end").GetString());
        Assert.Equal("UTC", json.GetProperty("timezone").GetString());
        Assert.Equal(["MONDAY", "FRIDAY"], json.GetProperty("days").EnumerateArray().Select(day => day.GetString()).ToList());
        Assert.Equal("2025-12-25", json.GetProperty("exceptions")[0].GetString());
    }

    [Fact]
    public void ShouldSerializeClearingUnlockBetweenAsNull()
    {
        var json = TestSupport.Parse(new UpdateSecureSettingUnlockBetween(new BaseOperation(LockId)).ToJson());

        Assert.Equal(JsonValueKind.Null, json.GetProperty("unlockBetween").ValueKind);
    }

    [Fact]
    public void ShouldSerializeLockSettingPayloads()
    {
        var times = new List<TimeRequirement>
        {
            new(new TimeOnly(9, 0), new TimeOnly(18, 0), TimeZoneInfo.Utc, [DayOfWeek.TUESDAY])
        };
        var addresses = new List<IPAddress> { IPAddress.Parse("10.0.0.1"), IPAddress.Parse("::1") };

        var timesJson = TestSupport.Parse(new { lockId = LockId, times }.ToJson());
        var addressesJson = TestSupport.Parse(new { lockId = LockId, permittedAddresses = addresses }.ToJson());
        var locationJson = TestSupport.Parse(new { lockId = LockId, location = new LocationRequirement(51.5, -0.12) }.ToJson());

        var time = timesJson.GetProperty("times")[0];
        Assert.Equal("09:00", time.GetProperty("start").GetString());
        Assert.Equal("18:00", time.GetProperty("end").GetString());
        Assert.Equal("UTC", time.GetProperty("timezone").GetString());
        Assert.Equal("TUESDAY", time.GetProperty("days")[0].GetString());
        Assert.Equal(["10.0.0.1", "::1"],
            addressesJson.GetProperty("permittedAddresses").EnumerateArray().Select(address => address.GetString()).ToList());
        var location = locationJson.GetProperty("location");
        Assert.Equal(51.5, location.GetProperty("latitude").GetDouble());
        Assert.Equal(-0.12, location.GetProperty("longitude").GetDouble());
        Assert.False(location.GetProperty("enabled").GetBoolean());
        Assert.Equal(100, location.GetProperty("radius").GetInt32());
        Assert.Equal(200, location.GetProperty("accuracy").GetInt32());
    }

    [Fact]
    public void ShouldSerializeLockControllersWithTheirDiscriminator()
    {
        var certificate = TestSupport.SelfSignedCertificate();
        LockController demo = new DemoController { Port = 8080 };
        LockController azure = new AzureController
        {
            Host = IPAddress.Parse("10.0.0.2"),
            Port = 443,
            AccessPointId = 7,
            TlsConfig = new AzureTlsConfig
            {
                Certificate = certificate,
                TrustedCertificate = certificate,
                PrivateKey = [1, 2, 3],
                PrivateKeyPassword = "secret"
            }
        };

        var demoJson = TestSupport.Parse(new { controller = demo }.ToJson()).GetProperty("controller");
        var azureJson = TestSupport.Parse(new { controller = azure }.ToJson()).GetProperty("controller");

        Assert.Equal("demo", demoJson.GetProperty("type").GetString());
        Assert.Equal(8080, demoJson.GetProperty("port").GetInt32());
        Assert.Equal("azure", azureJson.GetProperty("type").GetString());
        Assert.Equal("10.0.0.2", azureJson.GetProperty("host").GetString());
        Assert.Equal(443, azureJson.GetProperty("port").GetInt32());
        var tls = azureJson.GetProperty("tlsConfig");
        Assert.Equal(Convert.ToBase64String(certificate.Export(X509ContentType.Cert)), tls.GetProperty("certificate").GetString());
        Assert.Equal("AQID", tls.GetProperty("privateKey").GetString());
        Assert.Equal("secret", tls.GetProperty("privateKeyPassword").GetString());
    }

    [Fact]
    public void ShouldUseTheDiscriminatorsTheSdkDeclares()
    {
        // The names the Kotlin side registers for each controller, a mismatch fails every fusion call for that type
        var expected = new Dictionary<Type, string>
        {
            [typeof(AlpetaController)] = "alpeta",
            [typeof(AmagController)] = "amag",
            [typeof(AssaAbloyController)] = "assa-abloy",
            [typeof(AvigilonController)] = "avigilon",
            [typeof(AxisController)] = "axis",
            [typeof(AzureController)] = "azure",
            [typeof(CCureController)] = "ccure",
            [typeof(CCureVirtualCardController)] = "ccure-virtual-card",
            [typeof(DemoController)] = "demo",
            [typeof(GallagherController)] = "gallagher",
            [typeof(GenetecController)] = "genetec",
            [typeof(LenelController)] = "lenel",
            [typeof(MitrefinchController)] = "mitrefinch",
            [typeof(PaxtonNet2Controller)] = "net2",
            [typeof(Paxton10Controller)] = "paxton10",
            [typeof(IntegraV1Controller)] = "integra",
            [typeof(IntegraV2Controller)] = "integra-v2",
            [typeof(PacController)] = "pac512",
            [typeof(TdsiExgardeController)] = "tdsi-exgarde",
            [typeof(TdsiGardisController)] = "tdsi-gardis",
            [typeof(ZktecoController)] = "zkteco-zkbio-cvsecurity"
        };

        var declared = typeof(LockController)
            .GetCustomAttributes(typeof(System.Text.Json.Serialization.JsonDerivedTypeAttribute), false)
            .Cast<System.Text.Json.Serialization.JsonDerivedTypeAttribute>()
            .ToDictionary(attribute => attribute.DerivedType, attribute => (string)attribute.TypeDiscriminator!);

        Assert.Equal(expected, declared);
    }
}
