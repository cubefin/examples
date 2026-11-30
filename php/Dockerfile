FROM composer:2 AS composer

FROM php:8.4-cli
COPY --from=composer /usr/bin/composer /usr/local/bin/composer
WORKDIR /app
COPY composer.json composer.lock ./
COPY src/ src/
COPY public/ public/
COPY tests/ tests/
RUN export COMPOSER_ALLOW_SUPERUSER=1; \
    composer install --no-interaction --no-progress && composer test
USER 1000:1000
EXPOSE 8086
ENTRYPOINT ["php", "-S", "0.0.0.0:8086", "-t", "public", "public/index.php"]
