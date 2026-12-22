using System.Diagnostics;
using System.Text.Json;
using OpenTelemetry.Resources;
using OpenTelemetry.Trace;

var builder = WebApplication.CreateBuilder(args);
builder.Services.AddOpenTelemetry()
    .ConfigureResource(resource => resource.AddService(
        builder.Configuration["OTEL_SERVICE_NAME"] ?? "observer-example-dotnet"))
    .WithTracing(tracing => tracing.AddAspNetCoreInstrumentation().AddOtlpExporter());
var app = builder.Build();
var page = File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "index.html"));
var host = Environment.MachineName;

static void Log(string route, int status)
{
    var activity = Activity.Current;
    Console.WriteLine(JsonSerializer.Serialize(new
    {
        message = "request handled",
        route,
        status,
        trace_id = activity?.TraceId.ToHexString(),
        span_id = activity?.SpanId.ToHexString()
    }));
}

// / returns the example page. /hello and /fail return JSON with the trace ID.
app.MapGet("/", () =>
{
    Log("/", 200);
    return Results.Content(page, "text/html; charset=utf-8");
});

foreach (var path in new[] { "/hello", "/fail" })
{
    app.MapGet(path, (HttpContext context) =>
    {
        var response = Example.Handle(context.Request.Path.Value!);
        var activity = Activity.Current;
        Log(response.Route, response.Status);
        return Results.Json(new
        {
            language = response.Language,
            route = response.Route,
            status = response.Status,
            message = response.Message,
            host,
            trace_id = activity?.TraceId.ToHexString(),
            span_id = activity?.SpanId.ToHexString()
        }, statusCode: response.Status);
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
