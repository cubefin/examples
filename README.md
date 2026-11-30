# CubeFin 애플리케이션 예제

8개 언어의 HTTP 예제를 Prism에서 소스로 빌드하고 컨테이너로 배포할 수 있다.
배포 주소를 브라우저에서 열면 `/`에서 JSON 응답을 확인할 수 있다.
`/hello`는 같은 성공 동작을 제공하고 `/fail`은 의도적으로 HTTP 500을 반환한다.

| 예제 | 빌드 경로 | 기본 포트 |
| --- | --- | --- |
| Go | [go](go/) | 8080 |
| Python | [python](python/) | 8081 |
| Java | [java](java/) | 8082 |
| Node.js | [node](node/) | 8083 |
| Ruby | [ruby](ruby/) | 8084 |
| C#/.NET | [dotnet](dotnet/) | 8085 |
| PHP | [php](php/) | 8086 |
| Rust | [rust](rust/) | 8087 |

## Prism CI/CD

저장소를 체크아웃한 뒤 언어별 디렉터리를 Docker 빌드 컨텍스트로 사용한다.
예를 들어 Ruby 예제는 아래 명령으로 빌드하고 로컬에서 접속할 수 있다.

```sh
docker build -t cubefin-example-ruby ./ruby
docker run --rm -p 8084:8084 cubefin-example-ruby
```

브라우저에서 `http://localhost:8084/`를 연다. Ruby, .NET, PHP, Rust의 Dockerfile은
빌드 중 해당 예제의 테스트도 실행한다. 컨테이너 밖에서 실행할 때는 디렉터리별로 아래 명령을 쓴다.

| 디렉터리 | 의존성·테스트 | 서버 실행 |
| --- | --- | --- |
| `ruby` | `bundle install && bundle exec ruby app_test.rb` | `bundle exec ruby app.rb` |
| `dotnet` | `dotnet test tests/Example.Tests.csproj` | `dotnet run --project src/Example.csproj --urls http://127.0.0.1:8085` |
| `php` | `composer install && composer test` | `php -S 127.0.0.1:8086 -t public public/index.php` |
| `rust` | `cargo test --locked` | `cargo run --locked` |

## 컨테이너 이미지

앱 소스, Dockerfile 또는 이미지 워크플로를 `main`에 푸시하면 GitHub Actions의
**Example container images**가 여덟 이미지를 빌드한다. 각 이미지에서 `/`와
`/hello` 200, `/fail` 500, 존재하지 않는 경로의 404를 검증한 뒤 Linux
amd64/arm64 이미지를 GHCR에 게시한다. `main`에서 **Run workflow**로 다시 게시할 수도 있다.

`ghcr.io/cubefin/examples/<go|java|node|python|ruby|dotnet|php|rust>:sha-<전체 커밋 SHA>`

Observer의 기본 텔레메트리 예제인 Go·Python·Java·Node.js는 HTTP 서버 스팬을
OTLP로 보내고 trace ID와 span ID를 JSON 로그로 출력한다.
[infra Helm 차트](https://github.com/cubefin/infra/tree/main/charts/observer)의
`examples.enabled=true`와 `examples.image.tag`로 네 텔레메트리 앱을
`cubefin-observer`에 배포한다. 기본값은 릴리스의 내부 OTLP/HTTP 서비스를 사용하며,
`examples.otlpHttpEndpoint`로 별도 수신기를 지정할 수 있다.

## 텔레메트리 예제 로컬 실행

먼저 연결할 OTel Collector의 OTLP/HTTP 주소를 확인한다.
[Observer 노드 Collector 설정](https://github.com/cubefin/observer/blob/main/collector/kubernetes/node.yaml)은 앱용 HTTP 포트로
14318을 사용한다. 로컬에서 포트 포워딩 중이라면 아래 주소를 그대로 쓸 수 있다.
클러스터 안에서는 허용된 Collector Service 주소로 바꾼다.

저장소 루트에서, 실행할 앱 하나를 선택한다.

**Go (Go 1.25 이상)**

```sh
cd go
OTEL_SERVICE_NAME=observer-example-go \
OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:14318 go run .
```

**Python (Python 3.10 이상)**

```sh
cd python
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
OTEL_SERVICE_NAME=observer-example-python \
OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:14318 .venv/bin/python app.py
```

**Java (JDK 21 이상, curl)**

```sh
OTEL_SERVICE_NAME=observer-example-java \
OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:14318 sh java/run.sh
```

Java Agent가 HTTP 서버를 자동 계측한다. 최초 실행 시 Maven Central에서
버전을 고정한 Agent와 API 라이브러리를 내려받는다.

**Node.js (22.15 이상, npm)**

```sh
cd node
npm ci
OTEL_SERVICE_NAME=observer-example-node \
OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:14318 npm start
```

## 데이터 확인

별도 터미널에서 두 경로를 호출한다. 기본 포트는 Go 8080, Python 8081, Java 8082, Node.js 8083이다.

```sh
curl -sS -i http://127.0.0.1:8080/
curl -sS -i http://127.0.0.1:8080/fail
```

1. 응답과 stdout에 찍힌 `trace_id`를 확인한다.
2. 배치 전송 후 Collector에서 서비스 이름과 같은 trace ID의 SERVER 스팬을 찾는다.
   `/fail`은 의도적으로 500을 반환하고 스팬을 오류로 표시한다.
3. Kubernetes에서는 stdout을 CRI 로그 수집기가 읽는다. 로컬에서 실행하면 stdout은
   화면에만 나오며 자동으로 OTLP 로그로 보내지 않는다.
4. Observer의 spanmetrics가 활성화되어 있으면 수신한 스팬에서 요청 수·오류 상태·
   지연시간 분포를 집계한다. 앱이 별도 메트릭을 직접 보내는 예제는 아니다.
5. Ingestor에서 OTLP 보관을 켰다면 MinIO의 `otlp/traces/`와 `otlp/logs/`를
   대조할 수 있다. 로그의 trace ID는 JSON 본문에 있으므로 조회 시 본문을 파싱한다.

다른 앱에 적용할 때는 서비스마다 `OTEL_SERVICE_NAME`을 고유하게 정하고,
운영 환경에서는 인증된 TLS 수신기를 사용한다. [Go exporter 가이드](https://opentelemetry.io/docs/languages/go/exporters/) ·
[Python exporter 가이드](https://opentelemetry.io/docs/languages/python/exporters/)

## mgmt 배포 검증

`mgmt-worker-01`에서 네 앱과 임시 OTel Collector를 실행했다. 각 앱의 정상·오류
요청 8건 모두에서 CRI 로그 본문과 OTLP 스팬의 trace ID·span ID가 일치했고,
spanmetrics의 호출 수 및 지연시간 메트릭 출력도 확인했다. 검증 후 임시 리소스를
정리했다. 이 실행에서는 MinIO 저장을 검증하지 않았다.

후속 검증에서는 같은 mgmt 테스트 Pod에 Ingestor와 격리된 MinIO를 연결했다.
MinIO 객체를 재조회해 정상·오류 요청 8건 모두의 로그와 스팬 ID를 대조했고,
스팬 기반 호출 수·지연시간 메트릭도 함께 저장된 것을 확인했다.
이 결과는 임시 배포 검증이며 상시 수집을 의미하지 않는다.
