using System.Globalization;
using System.Text.Json;
using System.Text.Json.Serialization;

namespace Doordeck.Headless.Sdk.Converter;

public abstract class EpochDateTimeConverterBase : JsonConverter<DateTime>
{
    public override DateTime Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options)
    {
        var value = reader.TokenType == JsonTokenType.String ?
            reader.GetString() :
            reader.TokenType == JsonTokenType.Number ?
            reader.GetDouble().ToString("R", CultureInfo.InvariantCulture) :
            throw new JsonException($"Invalid date time: {reader.TokenType}");

        if (string.IsNullOrWhiteSpace(value) ||
            !double.TryParse(value, NumberStyles.Float | NumberStyles.AllowLeadingSign, CultureInfo.InvariantCulture,
                out var epochValue))
        {
            throw new JsonException($"Invalid epoch format: {value}");
        }

        try
        {
            return FromEpoch(epochValue);
        }
        catch (ArgumentOutOfRangeException ex)
        {
            throw new JsonException("Resulting DateTime is out of range.", ex);
        }
    }

    /// <summary>Turns the number found in the JSON into a point in time; the unit is the subclass's.</summary>
    protected abstract DateTime FromEpoch(double value);

    public abstract override void Write(Utf8JsonWriter writer, DateTime value, JsonSerializerOptions options);
}

public sealed class DateTimeJsonConverter : EpochDateTimeConverterBase
{
    protected override DateTime FromEpoch(double value) => DateTime.UnixEpoch.AddSeconds(value);

    public override void Write(Utf8JsonWriter writer, DateTime value, JsonSerializerOptions options)
    {
        writer.WriteNumberValue((long)(value.ToUniversalTime() - DateTime.UnixEpoch).TotalSeconds);
    }
}

public sealed class DateTimeMillisecondsJsonConverter : EpochDateTimeConverterBase
{
    protected override DateTime FromEpoch(double value) => DateTime.UnixEpoch.AddMilliseconds(value);

    public override void Write(Utf8JsonWriter writer, DateTime value, JsonSerializerOptions options)
    {
        writer.WriteNumberValue((long)(value.ToUniversalTime() - DateTime.UnixEpoch).TotalMilliseconds);
    }
}