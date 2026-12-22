import { readFileSync } from 'node:fs';
import { hostname } from 'node:os';
import { ROOT_CONTEXT, SpanKind, SpanStatusCode } from '@opentelemetry/api';
import { W3CTraceContextPropagator } from '@opentelemetry/core';

const page = readFileSync(new URL('./index.html', import.meta.url));
const host = hostname();

const propagator = new W3CTraceContextPropagator();
const routes = new Set(['/', '/hello', '/fail']);

// Returns the request handler for the example routes. Each request becomes a server span and a JSON log row.
// / returns the example page. /hello and /fail return JSON with the trace ID.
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
        console.log(JSON.stringify({
          message: 'request handled', route, status, trace_id: traceId, span_id: spanId,
        }));
        if (route === '/') {
          res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' }).end(page);
          return;
        }
        res.writeHead(status, { 'Content-Type': 'application/json' }).end(JSON.stringify({
          language: 'Node.js',
          route,
          status,
          message: status >= 500 ? 'intentional error' : 'Node.js example is running',
          host,
          trace_id: traceId,
          span_id: spanId,
        }));
      } finally {
        span.end();
      }
    });
  };
}
