using System.Reflection;
using System.Runtime.InteropServices;
using System.Text.Json;
using Doordeck.Headless.Sdk.Model;
using Doordeck.Headless.Sdk.Model.Responses;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The paths of <see cref="Dispatcher"/> the real SDK never takes: a native call that throws, replies nobody waits
/// for, and replies that are not what the SDK promises. They are reached by handing the private Invoke a fake native
/// call and driving the result callback the way the SDK would, through its function pointer. No native library is
/// involved, but the pending table is shared with the calls that do use it, hence the collection.
/// </summary>
[Collection(SdkCollection.Name)]
public class DispatcherFailureTest
{
    private static readonly MethodInfo Invoke = Method("Invoke");
    private static readonly MethodInfo Serialize = Method("Serialize");

    private static readonly System.Collections.IDictionary Pending =
        (System.Collections.IDictionary)typeof(Dispatcher)
            .GetField("Pending", BindingFlags.NonPublic | BindingFlags.Static)!.GetValue(null)!;

    private static MethodInfo Method(string name) =>
        typeof(Dispatcher).GetMethod(name, BindingFlags.NonPublic | BindingFlags.Static)
        ?? throw new InvalidOperationException($"Dispatcher.{name} not found");

    private sealed record Call<T>(Task<T> Task, long RequestId, nint Callback);

    /// <summary>Starts a call whose native side is a fake that only records what it was given.</summary>
    private static Call<T> Start<T>(Exception? nativeFailure = null)
    {
        long requestId = 0;
        nint callback = 0;
        Action<long, nint> native = (id, pointer) =>
        {
            requestId = id;
            callback = pointer;
            if (nativeFailure != null) throw nativeFailure;
        };

        var task = (Task<T>)Invoke.MakeGenericMethod(typeof(T)).Invoke(null, [native])!;
        return new Call<T>(task, requestId, callback);
    }

    /// <summary>Delivers a reply exactly like the SDK does, through the callback pointer with a borrowed string.</summary>
    private static unsafe void Reply(nint callback, long requestId, string json)
    {
        var pointer = Marshal.StringToCoTaskMemUTF8(json);
        try
        {
            ((delegate* unmanaged[Cdecl]<long, nint, void>)callback)(requestId, pointer);
        }
        finally
        {
            Marshal.FreeCoTaskMem(pointer);
        }
    }

    [Fact]
    public async Task ShouldCompleteWithTheResult()
    {
        var call = Start<TokenResponse>();
        Assert.False(call.Task.IsCompleted);
        Assert.True(Pending.Contains(call.RequestId));

        Reply(call.Callback, call.RequestId, """{"success":{"result":{"authToken":"auth","refreshToken":"refresh"}}}""");

        var result = await call.Task;
        Assert.Equal("auth", result.AuthToken);
        Assert.False(Pending.Contains(call.RequestId));
    }

    [Fact]
    public async Task ShouldCompleteWithDefaultForAnEmptyResult()
    {
        var withNull = Start<object>();
        var withoutValue = Start<bool>();

        Reply(withNull.Callback, withNull.RequestId, """{"success":{"result":null}}""");
        Reply(withoutValue.Callback, withoutValue.RequestId, """{"success":{"result":true}}""");

        Assert.Null(await withNull.Task);
        Assert.True(await withoutValue.Task);
    }

    [Fact]
    public async Task ShouldCompleteWithTheMappedFailure()
    {
        var call = Start<TokenResponse>();

        Reply(call.Callback, call.RequestId, """
            {"failure":{"exceptionType":"com.doordeck.multiplatform.sdk.exceptions.NotFoundException","exceptionMessage":"No such lock"}}
            """);

        var exception = await Assert.ThrowsAsync<NotFoundException>(() => call.Task);
        Assert.Equal("No such lock", exception.Message);
    }

    [Fact]
    public async Task ShouldFaultRatherThanCrashOnAMalformedReply()
    {
        var call = Start<TokenResponse>();

        // The callback runs on a native stack where an escaping exception would end the process
        Reply(call.Callback, call.RequestId, "this is not json");

        await Assert.ThrowsAsync<JsonException>(() => call.Task);
        Assert.False(Pending.Contains(call.RequestId));
    }

    [Fact]
    public async Task ShouldFaultOnAReplyWithNeitherSuccessNorFailure()
    {
        var call = Start<TokenResponse>();

        Reply(call.Callback, call.RequestId, "{}");

        await Assert.ThrowsAnyAsync<Exception>(() => call.Task);
        Assert.False(Pending.Contains(call.RequestId));
    }

    [Fact]
    public async Task ShouldFaultOnAResultOfTheWrongShape()
    {
        var call = Start<TokenResponse>();

        Reply(call.Callback, call.RequestId, """{"success":{"result":{"authToken":"auth"}}}""");

        await Assert.ThrowsAsync<JsonException>(() => call.Task);
    }

    [Fact]
    public async Task ShouldIgnoreRepliesForUnknownRequests()
    {
        var call = Start<string>();

        Reply(call.Callback, call.RequestId + 1_000_000, """{"success":{"result":"stray"}}""");

        Assert.False(call.Task.IsCompleted);
        Assert.True(Pending.Contains(call.RequestId));

        Reply(call.Callback, call.RequestId, """{"success":{"result":"mine"}}""");
        Assert.Equal("mine", await call.Task);
    }

    [Fact]
    public async Task ShouldDeliverEachReplyOnce()
    {
        var call = Start<string>();

        Reply(call.Callback, call.RequestId, """{"success":{"result":"first"}}""");
        // A second reply for a completed request is dropped rather than throwing on the native stack
        Reply(call.Callback, call.RequestId, """{"failure":{"exceptionType":"SdkException","exceptionMessage":"late"}}""");

        Assert.Equal("first", await call.Task);
    }

    [Fact]
    public async Task ShouldFaultWhenTheNativeCallThrows()
    {
        var call = Start<string>(new DllNotFoundException("no library"));

        var exception = await Assert.ThrowsAsync<DllNotFoundException>(() => call.Task);

        Assert.Equal("no library", exception.Message);
        // Nothing is left behind waiting for a reply that will never come
        Assert.False(Pending.Contains(call.RequestId));
    }

    [Fact]
    public async Task ShouldGiveEveryCallItsOwnRequestId()
    {
        var first = Start<string>();
        var second = Start<string>();

        Assert.NotEqual(first.RequestId, second.RequestId);
        Assert.Equal(first.Callback, second.Callback);

        Reply(second.Callback, second.RequestId, """{"success":{"result":"second"}}""");
        Reply(first.Callback, first.RequestId, """{"success":{"result":"first"}}""");

        Assert.Equal("first", await first.Task);
        Assert.Equal("second", await second.Task);
    }

    [Fact]
    public void ShouldSerializeArgumentsTheWayTheSdkReadsThem()
    {
        string? Serialized(object? args) => (string?)Serialize.Invoke(null, [args]);

        Assert.Null(Serialized(null));
        // A single value travels as is: serialized, the SDK would store the quotes as part of it
        Assert.Equal("plain token", Serialized("plain token"));
        Assert.Equal("""{"lockId":"0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a","name":null}""",
            Serialized(new { lockId = Guid.Parse("0e5f7a2c-3c4d-4b5e-8f6a-7b8c9d0e1f2a"), name = (string?)null }));
    }
}
