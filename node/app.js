import { createServer } from 'node:http';
import { resourceFromAttributes } from '@opentelemetry/resources';
import { OTLPTraceExporter } from '@opentelemetry/exporter-trace-otlp-proto';
import { BatchSpanProcessor, TracerProvider } from '@opentelemetry/sdk-trace';
import { createHandler } from './server.js';

const provider = new TracerProvider({
  resource: resourceFromAttributes({ 'service.name': process.env.OTEL_SERVICE_NAME ?? 'observer-example-node' }),
  spanProcessors: [new BatchSpanProcessor({ exporter: new OTLPTraceExporter() })],
});
const server = createServer(createHandler(provider.getTracer('observer.example.node')));
server.listen(Number(process.env.APP_PORT ?? 8083), process.env.APP_HOST ?? '127.0.0.1');
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.once(signal, () => server.close(() => {
    provider.shutdown().catch(err => {
      console.error(err);
      process.exitCode = 1;
    });
  }));
}
