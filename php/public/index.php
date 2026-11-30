<?php
declare(strict_types=1);

require dirname(__DIR__) . '/vendor/autoload.php';

$route = parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH) ?: '/';
[$status, $body] = \CubeFin\Example::handle($_SERVER['REQUEST_METHOD'], $route);
http_response_code($status);
header('Content-Type: application/json');
echo json_encode($body, JSON_THROW_ON_ERROR), PHP_EOL;
