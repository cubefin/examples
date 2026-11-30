use std::env;
use tiny_http::{Header, Method, Response, Server};

fn response(method: &Method, route: &str) -> (u16, &'static str) {
    if method != &Method::Get {
        return (404, r#"{"message":"not found"}"#);
    }
    match route {
        "/" => (
            200,
            r#"{"language":"Rust","route":"/","status":200,"message":"Rust example is running"}"#,
        ),
        "/hello" => (
            200,
            r#"{"language":"Rust","route":"/hello","status":200,"message":"Rust example is running"}"#,
        ),
        "/fail" => (
            500,
            r#"{"language":"Rust","route":"/fail","status":500,"message":"intentional error"}"#,
        ),
        _ => (404, r#"{"message":"not found"}"#),
    }
}

fn main() -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
    let address = env::var("APP_ADDR").unwrap_or_else(|_| "127.0.0.1:8087".into());
    let server = Server::http(address)?;
    let content_type = Header::from_bytes("Content-Type", "application/json").unwrap();
    for request in server.incoming_requests() {
        let route = request.url().split('?').next().unwrap_or("/");
        let (status, body) = response(request.method(), route);
        let reply = Response::from_string(body)
            .with_status_code(status)
            .with_header(content_type.clone());
        if let Err(error) = request.respond(reply) {
            eprintln!("response failed: {error}");
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn handles_success_and_failure_routes() {
        for (route, expected) in [("/", 200), ("/hello", 200), ("/fail", 500), ("/missing", 404)] {
            assert_eq!(response(&Method::Get, route).0, expected);
        }
        assert_eq!(response(&Method::Post, "/").0, 404);
    }
}
