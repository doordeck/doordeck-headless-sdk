using System.Net;
using System.Security.Cryptography.X509Certificates;
using System.Text.Json;
using Doordeck.Headless.Sdk.Utilities;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The converters registered in <see cref="Utils"/>, exercised through the shared serializer options, so that what
/// is tested is what the wrapper actually writes to, and reads from, the SDK.
/// </summary>
public class ConverterTest
{
    private class Holder<T>
    {
        public required T Value { get; set; }
    }

    private static string Write<T>(T value) => new Holder<T> { Value = value }.ToJson();

    private static T Read<T>(string valueJson) => Utils.FromJson<Holder<T>>($$"""{"value":{{valueJson}}}""").Value;

    [Fact]
    public void ShouldWriteDateOnlyAsIsoDate()
    {
        Assert.Equal("""{"value":"2025-03-09"}""", Write(new DateOnly(2025, 3, 9)));
    }

    [Fact]
    public void ShouldReadDateOnlyFromIsoDate()
    {
        Assert.Equal(new DateOnly(2025, 3, 9), Read<DateOnly>("\"2025-03-09\""));
    }

    [Theory]
    [InlineData("\"09/03/2025\"")]
    [InlineData("\"\"")]
    public void ShouldRejectInvalidDateOnly(string json)
    {
        Assert.Throws<JsonException>(() => Read<DateOnly>(json));
    }

    [Fact]
    public void ShouldWriteDateTimeAsEpochSeconds()
    {
        Assert.Equal($$"""{"value":{{TestSupport.InstantSeconds}}}""", Write(TestSupport.Instant));
    }

    [Fact]
    public void ShouldWriteLocalDateTimeAsUtcEpochSeconds()
    {
        var local = TestSupport.Instant.ToLocalTime();

        Assert.Equal($$"""{"value":{{TestSupport.InstantSeconds}}}""", Write(local));
    }

    [Theory]
    [InlineData("1704164645")]
    [InlineData("\"1704164645\"")]
    [InlineData("1.704164645E9")]
    public void ShouldReadDateTimeFromEpochSecondsAsNumberOrString(string json)
    {
        var value = Read<DateTime>(json);

        Assert.Equal(TestSupport.Instant, value);
        Assert.Equal(DateTimeKind.Utc, value.Kind);
    }

    [Fact]
    public void ShouldReadDateTimeFromFractionalEpochSeconds()
    {
        Assert.Equal(TestSupport.Instant.AddMilliseconds(500), Read<DateTime>("1704164645.5"));
    }

    [Theory]
    [InlineData("\"not a number\"")]
    [InlineData("\"\"")]
    [InlineData("true")]
    [InlineData("1e300")]
    public void ShouldRejectInvalidDateTime(string json)
    {
        Assert.Throws<JsonException>(() => Read<DateTime>(json));
    }

    private class MillisecondsHolder
    {
        [System.Text.Json.Serialization.JsonConverter(typeof(Converter.DateTimeMillisecondsJsonConverter))]
        public required DateTime Value { get; set; }
    }

    [Fact]
    public void ShouldRoundTripDateTimeInMillisecondsWhereDeclared()
    {
        var millis = TestSupport.InstantSeconds * 1000 + 250;

        var json = new MillisecondsHolder { Value = TestSupport.Instant.AddMilliseconds(250) }.ToJson();
        var fromNumber = Utils.FromJson<MillisecondsHolder>($$"""{"value":{{millis}}}""").Value;
        var fromString = Utils.FromJson<MillisecondsHolder>($$"""{"value":"{{millis}}"}""").Value;

        Assert.Equal($$"""{"value":{{millis}}}""", json);
        Assert.Equal(TestSupport.Instant.AddMilliseconds(250), fromNumber);
        Assert.Equal(TestSupport.Instant.AddMilliseconds(250), fromString);
        Assert.Equal(DateTimeKind.Utc, fromNumber.Kind);
    }

    [Fact]
    public void ShouldRoundTripNullableDateTime()
    {
        Assert.Equal("""{"value":null}""", Write<DateTime?>(null));
        Assert.Null(Read<DateTime?>("null"));
        Assert.Equal(TestSupport.Instant, Read<DateTime?>(TestSupport.InstantSeconds.ToString()));
    }

    [Theory]
    [InlineData("192.168.0.1")]
    [InlineData("::1")]
    public void ShouldRoundTripIpAddress(string address)
    {
        var json = Write(IPAddress.Parse(address));

        Assert.Equal($$"""{"value":"{{address}}"}""", json);
        Assert.Equal(IPAddress.Parse(address), Utils.FromJson<Holder<IPAddress>>(json).Value);
    }

    [Theory]
    [InlineData("\"\"")]
    [InlineData("\"not an address\"")]
    public void ShouldRejectInvalidIpAddress(string json)
    {
        Assert.ThrowsAny<Exception>(() => Read<IPAddress>(json));
    }

    [Fact]
    public void ShouldWriteTimeOnlyAsHoursAndMinutes()
    {
        // Seconds are dropped, the SDK only works with whole minutes
        Assert.Equal("""{"value":"08:05"}""", Write(new TimeOnly(8, 5, 30)));
    }

    [Fact]
    public void ShouldReadTimeOnlyFromHoursAndMinutes()
    {
        Assert.Equal(new TimeOnly(17, 45), Read<TimeOnly>("\"17:45\""));
    }

    [Theory]
    [InlineData("\"\"")]
    [InlineData("\"5:45 PM\"")]
    public void ShouldRejectInvalidTimeOnly(string json)
    {
        Assert.ThrowsAny<Exception>(() => Read<TimeOnly>(json));
    }

    [Fact]
    public void ShouldWriteTimeSpanAsWholeSeconds()
    {
        Assert.Equal("""{"value":90}""", Write(TimeSpan.FromSeconds(90)));
        Assert.Equal("""{"value":1}""", Write(TimeSpan.FromMilliseconds(1999)));
    }

    [Fact]
    public void ShouldReadTimeSpanFromSeconds()
    {
        Assert.Equal(TimeSpan.FromSeconds(90), Read<TimeSpan>("90"));
        Assert.Equal(TimeSpan.FromSeconds(2.5), Read<TimeSpan>("2.5"));
    }

    [Fact]
    public void ShouldRejectTimeSpanThatIsNotANumber()
    {
        Assert.Throws<JsonException>(() => Read<TimeSpan>("\"90\""));
    }

    [Fact]
    public void ShouldRoundTripTimeZoneById()
    {
        var json = Write(TimeZoneInfo.Utc);

        Assert.Equal("""{"value":"UTC"}""", json);
        Assert.Equal("UTC", Utils.FromJson<Holder<TimeZoneInfo>>(json).Value.Id);
    }

    [Theory]
    [InlineData("\"\"")]
    [InlineData("\"Nowhere/Invalid\"")]
    public void ShouldRejectInvalidTimeZone(string json)
    {
        Assert.ThrowsAny<Exception>(() => Read<TimeZoneInfo>(json));
    }

    [Fact]
    public void ShouldRoundTripCertificateAsBase64Der()
    {
        var certificate = TestSupport.SelfSignedCertificate();

        var json = Write<X509Certificate>(certificate);
        var read = Utils.FromJson<Holder<X509Certificate>>(json).Value;

        // Compared as a parsed value: the serializer escapes the '+' of base64 as +, which any reader decodes
        var expected = Convert.ToBase64String(certificate.Export(X509ContentType.Cert));
        Assert.Equal(expected, TestSupport.Parse(json).GetProperty("value").GetString());
        Assert.Equal(certificate.GetRawCertData(), read.GetRawCertData());
    }

    [Theory]
    [InlineData("\"\"")]
    [InlineData("\"not base64\"")]
    [InlineData("\"AQAB\"")]
    public void ShouldRejectInvalidCertificate(string json)
    {
        Assert.Throws<JsonException>(() => Read<X509Certificate>(json));
    }

    [Fact]
    public void ShouldWriteEnumsByName()
    {
        Assert.Equal("""{"value":"ADMIN"}""", Write(Model.UserRole.ADMIN));
        Assert.Equal("""{"value":"KMP_SDK_WINDOWS"}""", Write(Model.AuditUserAgentType.KMP_SDK_WINDOWS));
        Assert.Equal(Model.ContextState.READY, Read<Model.ContextState>("\"READY\""));
    }
}
