<?php
declare(strict_types=1);

use OpenTelemetry\API\Globals;
use OpenTelemetry\API\Trace\Propagation\TraceContextPropagator;
use OpenTelemetry\API\Trace\SpanKind;
use OpenTelemetry\API\Trace\StatusCode;

require dirname(__DIR__) . '/vendor/autoload.php';

$method = $_SERVER['REQUEST_METHOD'];
$route = parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH) ?: '/';
[$status, $body] = \CubeFin\Example::handle($method, $route);
$matchedRoute = $status === 404 ? null : $route;
$parent = TraceContextPropagator::getInstance()->extract(array_change_key_case(getallheaders()));
$span = Globals::tracerProvider()->getTracer('cubefin.example.php')
    ->spanBuilder($matchedRoute === null ? $method : "$method $matchedRoute")
    ->setSpanKind(SpanKind::KIND_SERVER)
    ->setParent($parent)
    ->startSpan();
try {
    $span->setAttribute('http.request.method', $method);
    if ($matchedRoute !== null) {
        $span->setAttribute('http.route', $matchedRoute);
    }
    $span->setAttribute('http.response.status_code', $status);
    if ($status >= 500) {
        $span->setStatus(StatusCode::STATUS_ERROR);
    }
    $context = $span->getContext();
    $ids = ['trace_id' => $context->getTraceId(), 'span_id' => $context->getSpanId()];
    file_put_contents('php://stderr', json_encode(
        ['message' => 'request handled', 'route' => $matchedRoute, 'status' => $status] + $ids,
        JSON_THROW_ON_ERROR,
    ) . PHP_EOL);
    http_response_code($status);
    // / returns the example page. /hello and /fail return JSON with the trace ID.
    if ($route === '/' && $status === 200) {
        header('Content-Type: text/html; charset=utf-8');
        readfile(dirname(__DIR__) . '/index.html');
    } else {
        header('Content-Type: application/json');
        $extra = $status === 404 ? [] : ['host' => gethostname()] + $ids;
        echo json_encode($body + $extra, JSON_THROW_ON_ERROR), PHP_EOL;
    }
} finally {
    $span->end();
}
