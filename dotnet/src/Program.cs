var builder = WebApplication.CreateBuilder(args);
var app = builder.Build();

foreach (var path in new[] { "/", "/hello", "/fail" })
{
    app.MapGet(path, (HttpContext context) =>
    {
        var response = Example.Handle(context.Request.Path.Value!);
        return Results.Json(response, statusCode: response.Status);
    });
}

app.Run();

public record ExampleResponse(string Language, string Route, int Status, string Message);

public static class Example
{
    public static ExampleResponse Handle(string path) => path switch
    {
        "/" or "/hello" => new("C#", path, 200, "C# example is running"),
        "/fail" => new("C#", path, 500, "intentional error"),
        _ => new("C#", path, 404, "not found"),
    };
}
