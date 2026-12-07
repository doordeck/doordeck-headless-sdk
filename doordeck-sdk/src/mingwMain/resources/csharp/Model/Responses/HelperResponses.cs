using System.Text.Json.Serialization;
using Doordeck.Headless.Sdk.Converter;

namespace Doordeck.Headless.Sdk.Model.Responses;

public class AssistedLoginResponse
{
    public required bool RequiresVerification { get; set; }
    public required bool RequiresRetry { get; set; }
}

public class AssistedRegisterEphemeralKeyResponse
{
    public required bool RequiresVerification { get; set; }
    public required bool RequiresRetry { get; set; }
}

public class ServerTimeResponse
{
    [JsonConverter(typeof(DateTimeMillisecondsJsonConverter))]
    public required DateTime Now { get; set; }
}