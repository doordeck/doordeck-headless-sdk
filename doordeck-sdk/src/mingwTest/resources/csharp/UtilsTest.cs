using Doordeck.Headless.Sdk.Utilities;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

public class UtilsTest
{
    private class Sample
    {
        public required string FirstName { get; set; }
        public int? Age { get; set; }
        public List<Uri> Links { get; set; } = [];
    }

    [Fact]
    public void ShouldWriteCamelCaseNamesAndKeepNulls()
    {
        var json = new Sample { FirstName = "Ada", Links = [new Uri("https://doordeck.com/a?b=c")] }.ToJson();

        // The SDK models declare optional fields as nullable with a null default, so an explicit null is accepted
        Assert.Equal("""{"firstName":"Ada","age":null,"links":["https://doordeck.com/a?b=c"]}""", json);
    }

    [Fact]
    public void ShouldReadCamelCaseNamesCaseSensitively()
    {
        var sample = Utils.FromJson<Sample>("""{"firstName":"Ada","age":36,"links":[]}""");

        Assert.Equal("Ada", sample.FirstName);
        Assert.Equal(36, sample.Age);
        Assert.Empty(sample.Links);
    }

    [Fact]
    public void ShouldRoundTripBase64()
    {
        byte[] bytes = [0, 1, 2, 250, 251, 252];

        var encoded = bytes.EncodeByteArrayToBase64();

        Assert.Equal("AAEC+vv8", encoded);
        Assert.Equal(bytes, encoded.DecodeBase64ToByteArray());
    }

    [Fact]
    public void ShouldJoinCertificateChainWithPipes()
    {
        var first = TestSupport.SelfSignedCertificate("CN=first");
        var second = TestSupport.SelfSignedCertificate("CN=second");

        var chain = new List<System.Security.Cryptography.X509Certificates.X509Certificate> { first, second }
            .CertificateChainToString();

        var parts = chain.Split("|");
        Assert.Equal(2, parts.Length);
        Assert.Equal(first.GetRawCertData(), parts[0].DecodeBase64ToByteArray());
        Assert.Equal(second.GetRawCertData(), parts[1].DecodeBase64ToByteArray());
    }

    [Fact]
    public void ShouldRoundTripCertificateChain()
    {
        var first = TestSupport.SelfSignedCertificate("CN=first");
        var second = TestSupport.SelfSignedCertificate("CN=second");
        var chain = new List<System.Security.Cryptography.X509Certificates.X509Certificate> { first, second };

        var restored = chain.CertificateChainToString().StringToCertificateChain();

        Assert.Equal(2, restored.Count);
        Assert.Equal(first.GetRawCertData(), restored[0].GetRawCertData());
        Assert.Equal(second.GetRawCertData(), restored[1].GetRawCertData());
        // Only the public certificate crosses the boundary
        Assert.All(restored, certificate =>
            Assert.False(((System.Security.Cryptography.X509Certificates.X509Certificate2)certificate).HasPrivateKey));
    }
}
