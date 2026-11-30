import { createServer } from 'node:http';
import { ROOT_CONTEXT, SpanKind, SpanStatusCode } from '@opentelemetry/api';
import { W3CTraceContextPropagator } from '@opentelemetry/core';
import { resourceFromAttributes } from '@opentelemetry/resources';
import { OTLPTraceExporter } from '@opentelemetry/exporter-trace-otlp-proto';
import { BatchSpanProcessor, TracerProvider } from '@opentelemetry/sdk-trace';

const propagator = new W3CTraceContextPropagator();
const provider = new TracerProvider({
  resource: resourceFromAttributes({ 'service.name': process.env.OTEL_SERVICE_NAME ?? 'observer-example-node' }),
  spanProcessors: [new BatchSpanProcessor({ exporter: new OTLPTraceExporter() })],
});
const tracer = provider.getTracer('observer.example.node');

const server = createServer((req, res) => {
  const route = req.url.split('?', 1)[0];
  if (req.method !== 'GET' || !['/', '/hello', '/fail'].includes(route)) {
    res.writeHead(404).end();
    return;
  }
  const status = route === '/fail' ? 500 : 200;
  const parent = propagator.extract(ROOT_CONTEXT, req.headers, { get: (obj, key) => obj[key], keys: Object.keys });
  tracer.startActiveSpan(`GET ${route}`, {
    kind: SpanKind.SERVER,
    attributes: {
      'http.request.method': 'GET',
      'http.route': route,
      'http.response.status_code': status,
    },
  }, parent, span => {
    try {
      if (status >= 500) span.setStatus({ code: SpanStatusCode.ERROR });
      const { traceId, spanId } = span.spanContext();
      const row = JSON.stringify({
        message: 'request handled', route, status, trace_id: traceId, span_id: spanId,
      });
      console.log(row);
      res.writeHead(status, { 'Content-Type': 'application/json' }).end(row);
    } finally {
      span.end();
    }
  });
});
server.listen(Number(process.env.APP_PORT ?? 8083), process.env.APP_HOST ?? '127.0.0.1');
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.once(signal, () => server.close(() => {
    provider.shutdown().catch(err => {
      console.error(err);
      process.exitCode = 1;
    });
  }));
}
