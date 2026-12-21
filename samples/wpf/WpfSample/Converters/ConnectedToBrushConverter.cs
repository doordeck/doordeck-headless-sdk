using System.Globalization;
using System.Windows.Data;
using System.Windows.Media;

namespace WpfSample.Converters;

/// <summary>
///     Maps the lock's connection state to the colour of the indicator shown next to its name. A lock with no
///     connection information is drawn as disconnected.
/// </summary>
public class ConnectedToBrushConverter : IValueConverter
{
    public object Convert(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        return value is true ? Brushes.LimeGreen : Brushes.Red;
    }

    public object ConvertBack(object? value, Type targetType, object? parameter, CultureInfo culture)
    {
        throw new NotImplementedException();
    }
}
