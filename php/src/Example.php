<?php
declare(strict_types=1);

namespace CubeFin;

final class Example
{
    public static function handle(string $method, string $route): array
    {
        if ($method !== 'GET' || !in_array($route, ['/', '/hello', '/fail'], true)) {
            return [404, ['message' => 'not found']];
        }

        $status = $route === '/fail' ? 500 : 200;
        return [$status, [
            'language' => 'PHP',
            'route' => $route,
            'status' => $status,
            'message' => $status === 200 ? 'PHP example is running' : 'intentional error',
        ]];
    }
}
