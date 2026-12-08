import { ROOT_CONTEXT, SpanKind, SpanStatusCode } from '@opentelemetry/api';
import { W3CTraceContextPropagator } from '@opentelemetry/core';

const propagator = new W3CTraceContextPropagator();
const routes = new Set(['/', '/hello', '/fail']);

// Returns the request handler for the example routes. Each request becomes a server span and a JSON log row.
export function createHandler(tracer) {
  return (req, res) => {
    const route = req.url.split('?', 1)[0];
    if (req.method !== 'GET' || !routes.has(route)) {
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
  };
}
