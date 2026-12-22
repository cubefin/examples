import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { after, before, test } from 'node:test';
import { TracerProvider } from '@opentelemetry/sdk-trace';
import { createHandler } from '../server.js';

let server;
let baseUrl;

before(async () => {
  server = createServer(createHandler(new TracerProvider().getTracer('test')));
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  baseUrl = `http://127.0.0.1:${server.address().port}`;
});

after(() => new Promise(resolve => server.close(resolve)));

test('GET / returns the example page', async () => {
  const res = await fetch(baseUrl + '/');
  assert.equal(res.status, 200);
  assert.match(res.headers.get('content-type'), /^text\/html/);
  assert.match(await res.text(), /CubeFin/);
});

for (const [path, status] of [['/hello', 200], ['/fail', 500]]) {
  test(`GET ${path} returns ${status} with a trace id`, async () => {
    const res = await fetch(baseUrl + path);
    assert.equal(res.status, status);
    const body = await res.json();
    assert.equal(body.language, 'Node.js');
    assert.equal(body.route, path);
    assert.equal(body.status, status);
    assert.match(body.trace_id, /^[0-9a-f]{32}$/);
    assert.notEqual(body.trace_id, '0'.repeat(32));
  });
}

test('unknown path returns 404', async () => {
  const res = await fetch(`${baseUrl}/not-found`);
  assert.equal(res.status, 404);
});
