using Xunit;

public class ExampleTests
{
    [Theory]
    [InlineData("/", 200)]
    [InlineData("/hello", 200)]
    [InlineData("/fail", 500)]
    [InlineData("/missing", 404)]
    public void BuildsResponse(string route, int status)
    {
        var response = Example.Handle(route);
        Assert.Equal("C#", response.Language);
        Assert.Equal(route, response.Route);
        Assert.Equal(status, response.Status);
    }
}
