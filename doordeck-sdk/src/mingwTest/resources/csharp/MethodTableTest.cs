using System.Runtime.CompilerServices;
using System.Text.RegularExpressions;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// Every operation the wrapper calls is addressed by name and resolved by the Kotlin dispatch in Platform.mingw.kt.
/// A name that one side has and the other does not would only show up as an "Unknown method" failure at runtime, so
/// the two tables are compared from the sources.
/// </summary>
public partial class MethodTableTest
{
    [GeneratedRegex(@"Dispatcher\.Call(?:Sync)?<(?:[^<>]|<[^<>]*>)*>\(\s*""([A-Za-z]+\.[A-Za-z]+)""")]
    private static partial Regex WrapperCall();

    [GeneratedRegex(@"""([A-Za-z]+\.[A-Za-z]+)""\s*->")]
    private static partial Regex KotlinDispatchCase();

    private static string SourceRoot([CallerFilePath] string testFile = "") =>
        Path.GetFullPath(Path.Combine(Path.GetDirectoryName(testFile)!, "..", "..", "..", "mingwMain"));

    private static readonly string WrapperDirectory = Path.Combine(SourceRoot(), "resources", "csharp", "Wrapper");

    private static readonly string KotlinDispatch = Path.Combine(SourceRoot(), "kotlin", "com", "doordeck",
        "multiplatform", "sdk", "Platform.mingw.kt");

    private static Dictionary<string, HashSet<string>> WrapperMethodsByFile() =>
        Directory.GetFiles(WrapperDirectory, "*.cs").ToDictionary(
            file => Path.GetFileNameWithoutExtension(file.AsSpan()).ToString(),
            file => WrapperCall().Matches(File.ReadAllText(file)).Select(match => match.Groups[1].Value).ToHashSet());

    private static HashSet<string> KotlinMethods() =>
        KotlinDispatchCase().Matches(File.ReadAllText(KotlinDispatch)).Select(match => match.Groups[1].Value).ToHashSet();

    [Fact]
    public void ShouldFindBothTables()
    {
        Assert.True(Directory.Exists(WrapperDirectory), $"Wrapper sources not found at {WrapperDirectory}");
        Assert.True(File.Exists(KotlinDispatch), $"Kotlin dispatch not found at {KotlinDispatch}");

        var wrapper = WrapperMethodsByFile().Values.SelectMany(methods => methods).ToHashSet();
        var kotlin = KotlinMethods();

        // Guards the regular expressions: a silent parsing failure would make the comparisons below pass trivially
        Assert.InRange(wrapper.Count, 100, 1000);
        Assert.InRange(kotlin.Count, 100, 1000);
    }

    [Fact]
    public void ShouldOnlyCallMethodsTheSdkDispatches()
    {
        var kotlin = KotlinMethods();

        foreach (var (file, methods) in WrapperMethodsByFile())
        {
            var unknown = methods.Except(kotlin).Order().ToList();
            Assert.True(unknown.Count == 0, $"{file}.cs calls methods the SDK does not dispatch: {string.Join(", ", unknown)}");
        }
    }

    [Fact]
    public void ShouldExposeEveryMethodTheSdkDispatches()
    {
        var wrapper = WrapperMethodsByFile().Values.SelectMany(methods => methods).ToHashSet();

        var missing = KotlinMethods().Except(wrapper).Order().ToList();

        Assert.True(missing.Count == 0, $"The SDK dispatches methods the wrapper does not expose: {string.Join(", ", missing)}");
    }

    [Fact]
    public void ShouldKeepEachAreaInItsOwnWrapper()
    {
        // The area before the dot names the wrapper class, e.g. lockOperations.* lives in LockOperations.cs
        foreach (var (file, methods) in WrapperMethodsByFile())
        {
            // The secure storage files call nothing by name
            if (methods.Count == 0) continue;

            var areas = methods.Select(method => method[..method.IndexOf('.')]).Distinct().ToList();
            var expected = char.ToLowerInvariant(file[0]) + file[1..];
            if (file == "ContextManager") expected = "context";
            if (file == "CryptoManager") expected = "crypto";

            Assert.Equal([expected], areas);
        }
    }
}
