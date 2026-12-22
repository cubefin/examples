FROM composer:2 AS composer

FROM php:8.4-cli AS build
RUN apt-get update && apt-get install -y --no-install-recommends unzip && rm -rf /var/lib/apt/lists/*
COPY --from=composer /usr/bin/composer /usr/local/bin/composer
WORKDIR /app
COPY composer.json composer.lock ./
COPY src/ src/
COPY public/ public/
COPY tests/ tests/
RUN export COMPOSER_ALLOW_SUPERUSER=1; \
    composer install --no-interaction --no-progress && composer test && \
    composer install --no-interaction --no-progress --no-dev --optimize-autoloader

# 운영용 웹서버(Apache)로 돌린다. PHP 개발 서버(php -S)는 요청마다 1초씩 늦고 앱 로그를 내보내지 않는다.
FROM php:8.4-apache
WORKDIR /app
COPY --from=build /app/vendor/ vendor/
COPY --from=build /app/src/ src/
COPY public/ public/
COPY index.html ./
RUN sed -i 's/^Listen 80$/Listen 8086/' /etc/apache2/ports.conf && \
    printf '%s\n' \
      '<VirtualHost *:8086>' \
      '  DocumentRoot /app/public' \
      '  <Directory /app/public>' \
      '    Require all granted' \
      '    FallbackResource /index.php' \
      '  </Directory>' \
      '  # kubelet 상태 확인(readiness probe)은 접속 로그에 남기지 않는다.' \
      '  SetEnvIf User-Agent "^kube-probe/" probe' \
      '  CustomLog /proc/self/fd/1 combined env=!probe' \
      '  ErrorLog /proc/self/fd/2' \
      '</VirtualHost>' > /etc/apache2/sites-available/000-default.conf && \
    echo 'ServerName localhost' > /etc/apache2/conf-available/servername.conf && a2enconf servername && \
    chown -R 1000:1000 /var/run/apache2 /var/lock/apache2 /var/log/apache2
ENV OTEL_PHP_AUTOLOAD_ENABLED=true OTEL_SERVICE_NAME=observer-example-php OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf \
    APACHE_RUN_USER=#1000 APACHE_RUN_GROUP=#1000
USER 1000:1000
EXPOSE 8086
# PHP는 요청이 끝날 때 스팬을 바로 보낸다. 보낼 곳이 없으면 요청마다 늦어지므로 전송을 끈다(trace ID는 그대로 만든다).
ENTRYPOINT ["sh", "-c", "[ -n \"$OTEL_EXPORTER_OTLP_ENDPOINT\" ] || export OTEL_TRACES_EXPORTER=none; exec apache2-foreground"]
