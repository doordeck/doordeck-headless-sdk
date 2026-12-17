using Doordeck.Headless.Sdk.Model;
using Xunit;

namespace Doordeck.Headless.Sdk.Tests;

/// <summary>
/// The failure reported across the boundary only carries the Kotlin exception's class name and message, and has to
/// come back as the matching exception of this wrapper.
/// </summary>
public class ExceptionsTest
{
    private const string KotlinPackage = "com.doordeck.multiplatform.sdk.exceptions.";

    private static Exception Map(string exceptionType, string message = "message") =>
        new FailedResultData { ExceptionType = exceptionType, ExceptionMessage = message }.ToException();

    public static TheoryData<string, Type> ApiExceptions => new()
    {
        { "MissingContextFieldException", typeof(MissingContextFieldException) },
        { "BatchShareFailedException", typeof(BatchShareFailedException) },
        { "BadRequestException", typeof(BadRequestException) },
        { "UnauthorizedException", typeof(UnauthorizedException) },
        { "PaymentRequiredException", typeof(PaymentRequiredException) },
        { "ForbiddenException", typeof(ForbiddenException) },
        { "NotFoundException", typeof(NotFoundException) },
        { "MethodNotAllowedException", typeof(MethodNotAllowedException) },
        { "NotAcceptableException", typeof(NotAcceptableException) },
        { "ConflictException", typeof(ConflictException) },
        { "GoneException", typeof(GoneException) },
        { "UnprocessableEntityException", typeof(UnprocessableEntityException) },
        { "LockedException", typeof(LockedException) },
        { "TooEarlyException", typeof(TooEarlyException) },
        { "TooManyRequestsException", typeof(TooManyRequestsException) },
        { "InternalServerErrorException", typeof(InternalServerErrorException) },
        { "ServiceUnavailableException", typeof(ServiceUnavailableException) },
        { "GatewayTimeoutException", typeof(GatewayTimeoutException) },
        { "SdkException", typeof(SdkException) }
    };

    [Theory]
    [MemberData(nameof(ApiExceptions))]
    public void ShouldMapEveryKotlinExceptionByItsQualifiedName(string kotlinName, Type expected)
    {
        var exception = Map(KotlinPackage + kotlinName, "what went wrong");

        Assert.IsType(expected, exception);
        Assert.Equal("what went wrong", exception.Message);
        Assert.IsAssignableFrom<SdkException>(exception);
    }

    [Fact]
    public void ShouldMapBatchShareFailureWithoutUserIds()
    {
        // The boundary carries no payload, so the failed user ids cannot travel
        var exception = Assert.IsType<BatchShareFailedException>(Map(KotlinPackage + "BatchShareFailedException"));

        Assert.Empty(exception.UserIds);
    }

    [Fact]
    public void ShouldFallBackToSdkExceptionForUnknownTypes()
    {
        var exception = Map("kotlin.IllegalStateException", "boom");

        Assert.Equal(typeof(SdkException), exception.GetType());
        Assert.Equal("Unhandled exception type: kotlin.IllegalStateException", exception.Message);
    }

    [Fact]
    public void ShouldEveryWrapperExceptionBeMappable()
    {
        // A new exception added to Exceptions.cs must also be added to the mapping, or the SDK's failure comes back
        // as the generic fallback
        var declared = typeof(SdkException).Assembly.GetTypes()
            .Where(type => type != typeof(SdkException) && type.IsAssignableTo(typeof(SdkException)))
            .ToList();

        Assert.NotEmpty(declared);
        Assert.All(declared, type => Assert.IsType(type, Map(KotlinPackage + type.Name)));
    }
}
