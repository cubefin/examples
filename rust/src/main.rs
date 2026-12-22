use std::env;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::Duration;

use opentelemetry::propagation::{Extractor, TextMapPropagator};
use opentelemetry::trace::{Span, SpanKind, Status, Tracer, TracerProvider};
use opentelemetry::KeyValue;
use opentelemetry_sdk::{propagation::TraceContextPropagator, trace::SdkTracerProvider, Resource};
use serde_json::json;
use tiny_http::{Header, Method, Response, Server};

struct RequestHeaders<'a>(&'a [Header]);

impl Extractor for RequestHeaders<'_> {
    fn get(&self, key: &str) -> Option<&str> {
        self.0
            .iter()
            .find(|header| header.field.as_str().as_str().eq_ignore_ascii_case(key))
            .map(|header| header.value.as_str())
    }

    fn keys(&self) -> Vec<&str> {
        self.0.iter().map(|header| header.field.as_str().as_str()).collect()
    }
}

const PAGE: &str = include_str!("../index.html");

/// Status and message for a route. None means not found.
fn response(method: &Method, route: &str) -> Option<(u16, &'static str)> {
    if method != &Method::Get {
        return None;
    }
    match route {
        "/" | "/hello" => Some((200, "Rust example is running")),
        "/fail" => Some((500, "intentional error")),
        _ => None,
    }
}

fn main() -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
    let exporter = opentelemetry_otlp::SpanExporter::builder().with_http().build()?;
    let service = env::var("OTEL_SERVICE_NAME").unwrap_or_else(|_| "observer-example-rust".into());
    let provider = SdkTracerProvider::builder()
        .with_resource(Resource::builder().with_service_name(service).build())
        .with_batch_exporter(exporter)
        .build();
    let tracer = provider.tracer("cubefin.example.rust");
    let propagator = TraceContextPropagator::new();

    let address = env::var("APP_ADDR").unwrap_or_else(|_| "127.0.0.1:8087".into());
    let server = Server::http(address)?;
    let json_type = Header::from_bytes("Content-Type", "application/json").unwrap();
    let html_type = Header::from_bytes("Content-Type", "text/html; charset=utf-8").unwrap();
    let host = env::var("HOSTNAME").unwrap_or_else(|_| "unknown".into());
    let stopping = Arc::new(AtomicBool::new(false));
    signal_hook::flag::register(signal_hook::consts::SIGTERM, Arc::clone(&stopping))?;
    signal_hook::flag::register(signal_hook::consts::SIGINT, Arc::clone(&stopping))?;
    while !stopping.load(Ordering::Relaxed) {
        let Some(request) = server.recv_timeout(Duration::from_millis(200))? else {
            continue;
        };
        let route = request.url().split('?').next().unwrap_or("/");
        let found = response(request.method(), route);
        let status = found.map_or(404, |(status, _)| status);
        let matched_route = found.map(|_| route.to_owned());
        let method = request.method().as_str();
        let parent = propagator.extract(&RequestHeaders(request.headers()));
        let name = matched_route
            .as_ref()
            .map_or_else(|| method.to_owned(), |route| format!("{method} {route}"));
        let mut span = tracer
            .span_builder(name)
            .with_kind(SpanKind::Server)
            .start_with_context(&tracer, &parent);
        span.set_attribute(KeyValue::new("http.request.method", method.to_owned()));
        if let Some(route) = &matched_route {
            span.set_attribute(KeyValue::new("http.route", route.clone()));
        }
        span.set_attribute(KeyValue::new("http.response.status_code", i64::from(status)));
        if status >= 500 {
            span.set_status(Status::error("HTTP 5xx"));
        }
        let trace_id = span.span_context().trace_id().to_string();
        let span_id = span.span_context().span_id().to_string();
        // / returns the example page. /hello and /fail return JSON with the trace ID.
        let reply = match (&matched_route, found) {
            (Some(path), _) if path == "/" => Response::from_string(PAGE).with_header(html_type.clone()),
            (Some(path), Some((_, message))) => Response::from_string(
                json!({
                    "language": "Rust",
                    "route": path,
                    "status": status,
                    "message": message,
                    "host": host,
                    "trace_id": trace_id,
                    "span_id": span_id
                })
                .to_string(),
            )
            .with_header(json_type.clone()),
            _ => Response::from_string(r#"{"message":"not found"}"#).with_header(json_type.clone()),
        }
        .with_status_code(status);
        if let Err(error) = request.respond(reply) {
            eprintln!("response failed: {error}");
        }
        println!(
            "{}",
            json!({
                "message": "request handled",
                "route": matched_route,
                "status": status,
                "trace_id": trace_id,
                "span_id": span_id
            })
        );
        span.end();
    }
    provider.shutdown()?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn handles_success_and_failure_routes() {
        for (route, expected) in [("/", Some(200)), ("/hello", Some(200)), ("/fail", Some(500)), ("/missing", None)] {
            assert_eq!(response(&Method::Get, route).map(|(status, _)| status), expected);
        }
        assert!(response(&Method::Post, "/").is_none());
        assert!(PAGE.contains("CubeFin"));
    }
}
