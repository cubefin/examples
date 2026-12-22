"""Small HTTP app sending server spans via OTLP/HTTP."""
import json
import os
import signal
import socket
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from opentelemetry.exporter.otlp.proto.http.trace_exporter import OTLPSpanExporter
from opentelemetry.sdk.resources import Resource
from opentelemetry.sdk.trace import TracerProvider
from opentelemetry.sdk.trace.export import BatchSpanProcessor
from opentelemetry.trace import SpanKind, Status, StatusCode
from opentelemetry.propagate import extract


PAGE = (Path(__file__).parent / "index.html").read_bytes()
HOST = socket.gethostname()


def make_handler(tracer):
    """Return the request handler. Each request becomes a server span and a JSON log row.
    / returns the example page. /hello and /fail return JSON with the trace ID."""

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            route = self.path.split("?", 1)[0]
            if route not in ("/", "/hello", "/fail"):
                self.send_error(404)
                return
            code = 500 if route == "/fail" else 200
            parent = extract({k.lower(): v for k, v in self.headers.items()})
            with tracer.start_as_current_span(
                f"GET {route}", context=parent, kind=SpanKind.SERVER,
                attributes={"http.request.method": "GET", "http.route": route,
                            "http.response.status_code": code},
            ) as span:
                if code >= 500:
                    span.set_status(Status(StatusCode.ERROR))
                context = span.get_span_context()
                ids = {"trace_id": f"{context.trace_id:032x}", "span_id": f"{context.span_id:016x}"}
                print(json.dumps({"message": "request handled", "route": route, "status": code, **ids}), flush=True)
                if route == "/":
                    body, content_type = PAGE, "text/html; charset=utf-8"
                else:
                    body = json.dumps({
                        "language": "Python", "route": route, "status": code,
                        "message": "intentional error" if code >= 500 else "Python example is running",
                        "host": HOST, **ids,
                    }).encode()
                    content_type = "application/json"
                self.send_response(code)
                self.send_header("Content-Type", content_type)
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)

        def log_message(self, *_):
            pass

    return Handler


def main():
    provider = TracerProvider(resource=Resource.create())
    provider.add_span_processor(BatchSpanProcessor(OTLPSpanExporter()))
    tracer = provider.get_tracer("observer.example.python")

    handler = make_handler(tracer)

    def stop(_signum, _frame):
        raise SystemExit(0)

    signal.signal(signal.SIGTERM, stop)
    try:
        with ThreadingHTTPServer(
            (os.getenv("APP_HOST", "127.0.0.1"), int(os.getenv("APP_PORT", "8081"))),
            handler,
        ) as server:
            server.serve_forever()
    finally:
        provider.shutdown()


if __name__ == "__main__":
    main()
