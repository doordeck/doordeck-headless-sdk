using System.Text.Json;
using System.Text.Json.Serialization;
using Doordeck.Headless.Sdk.Model.Responses;

namespace Doordeck.Headless.Sdk.Converter;

/// <summary>
/// Selects the model of an <see cref="AuthKeyResponse"/> from the <c>kty</c> of its JSON, falling back to the base
/// type for a key type this wrapper does not model, so that such a key never fails reading the whole application and
/// keeps its real key type. A <see cref="JsonPolymorphicAttribute"/> cannot do this: it fails on an unrecognised
/// discriminator unless told to ignore it, and it rejects <see cref="AuthKeyResponse.Kty"/> as a property because the
/// discriminator reserves its name.
/// </summary>
public class AuthKeyResponseJsonConverter : JsonConverter<AuthKeyResponse>
{
    private JsonSerializerOptions? _baseOptions;

    public override AuthKeyResponse? Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options)
    {
        using var document = JsonDocument.ParseValue(ref reader);
        var root = document.RootElement;
        var kty = root.TryGetProperty("kty", out var value) && value.ValueKind == JsonValueKind.String
            ? value.GetString()
            : null;
        // The derived types are not handled by this converter, the base type is read without it
        return kty switch
        {
            "RSA" => root.Deserialize<RsaKeyResponse>(options),
            "EC" => root.Deserialize<EcKeyResponse>(options),
            "OKP" => root.Deserialize<Ed25519KeyResponse>(options),
            "AKP" => root.Deserialize<AkpKeyResponse>(options),
            _ => root.Deserialize<AuthKeyResponse>(BaseOptions(options))
        };
    }

    public override void Write(Utf8JsonWriter writer, AuthKeyResponse value, JsonSerializerOptions options)
    {
        if (value.GetType() == typeof(AuthKeyResponse))
        {
            JsonSerializer.Serialize(writer, value, BaseOptions(options));
        }
        else
        {
            JsonSerializer.Serialize(writer, value, value.GetType(), options);
        }
    }

    /// <summary>
    /// The given options without this converter, so that the base type is handled by the default object contract.
    /// Cached, since System.Text.Json caches its contracts per options instance.
    /// </summary>
    private JsonSerializerOptions BaseOptions(JsonSerializerOptions options)
    {
        if (_baseOptions == null)
        {
            var baseOptions = new JsonSerializerOptions(options);
            baseOptions.Converters.Remove(this);
            _baseOptions = baseOptions;
        }
        return _baseOptions;
    }
}
