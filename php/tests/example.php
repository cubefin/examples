<?php
declare(strict_types=1);

require dirname(__DIR__) . '/vendor/autoload.php';

foreach (['/' => 200, '/hello' => 200, '/fail' => 500, '/missing' => 404] as $route => $expected) {
    [$status, $body] = \CubeFin\Example::handle('GET', $route);
    if ($status !== $expected || ($expected !== 404 && $body['language'] !== 'PHP')) {
        throw new RuntimeException("Unexpected response for $route");
    }
}
if (\CubeFin\Example::handle('POST', '/')[0] !== 404) {
    throw new RuntimeException('Unexpected POST response');
}
echo "PHP example tests passed
";
