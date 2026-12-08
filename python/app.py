"""Small HTTP app sending server spans via OTLP/HTTP."""
import json
import os
import signal
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from opentelemetry.exporter.otlp.proto.http.trace_exporter import OTLPSpanExporter
from opentelemetry.sdk.resources import Resource
from opentelemetry.sdk.trace import TracerProvider
from opentelemetry.sdk.trace.export import BatchSpanProcessor
from opentelemetry.trace import SpanKind, Status, StatusCode
from opentelemetry.propagate import extract


def make_handler(tracer):
    """Return the request handler. Each request becomes a server span and a JSON log row."""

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
                row = json.dumps({
                    "message": "request handled", "route": route, "status": code,
                    "trace_id": f"{context.trace_id:032x}",
                    "span_id": f"{context.span_id:016x}",
                })
                print(row, flush=True)
                self.send_response(code)
                self.send_header("Content-Type", "application/json")
                self.end_headers()
                self.wfile.write(row.encode())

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
