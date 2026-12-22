# CubeFin 애플리케이션 예제

8개 언어의 HTTP 예제를 Prism에서 소스로 빌드하고 컨테이너로 배포할 수 있다.
8개 모두 같은 경로를 가지며, 요청마다 OpenTelemetry 서버 스팬을 만들어 OTLP/HTTP로 보내고
같은 trace ID를 JSON 로그 한 줄로 남긴다.

| 경로 | 응답 |
| --- | --- |
| `GET /` | 예제 화면(HTML). 언어와 응답한 서버(Pod 이름)를 보이고, 버튼으로 `/hello`·`/fail`을 불러 상태·응답 시간·trace ID를 보인다 |
| `GET /hello` | 200, JSON `{language, route, status, message, host, trace_id, span_id}` |
| `GET /fail` | 500, 같은 형식. 오류 trace를 확인할 때 쓴다 |
| 그 밖 | 404 |

로그 한 줄의 형식은 `{"message":"request handled","route":…,"status":…,"trace_id":…,"span_id":…}`이다.
화면은 폴더마다 있는 `index.html` 한 파일이다(Java는 `src/main/resources/index.html`, C#은 `src/index.html`).
8개가 같은 파일이므로 고칠 때는 모두 함께 바꾼다.

PHP는 Apache(`php:8.4-apache`)로 돈다. 접속 로그에 요청마다 경로와 상태 코드가 남고, kubelet 상태 확인(`kube-probe`) 요청은 접속 로그에서 뺀다.
PHP는 요청이 끝날 때 스팬을 바로 보내므로 `OTEL_EXPORTER_OTLP_ENDPOINT`가 없으면 전송을 끈다(trace ID는 그대로 만든다).

각 폴더는 그 자체로 하나의 앱이다. 빌드 파일, 소스, 테스트, Dockerfile이 폴더 안에 모두 있다.
Dockerfile은 빌드 중 테스트를 실행하고, 테스트가 실패하면 이미지를 만들지 않는다.

| 예제 | 폴더 | 빌드 파일 | 테스트 | 기본 포트 |
| --- | --- | --- | --- | --- |
| Go | [go](go/) | `go.mod` | `go test ./...` | 8080 |
| Python | [python](python/) | `requirements.txt` | `python -m unittest -v` | 8081 |
| Java | [java](java/) | `pom.xml` (Maven) | `mvn verify` | 8082 |
| Node.js | [node](node/) | `package.json` | `npm test` | 8083 |
| Ruby | [ruby](ruby/) | `Gemfile` | `bundle exec ruby app_test.rb` | 8084 |
| C#/.NET | [dotnet](dotnet/) | `src/Example.csproj` | `dotnet test tests/Example.Tests.csproj` | 8085 |
| PHP | [php](php/) | `composer.json` | `composer test` | 8086 |
| Rust | [rust](rust/) | `Cargo.toml` | `cargo test --locked` | 8087 |

## Prism에서 빌드하기

Prism에서 이 저장소를 소스로 등록한다. Git 저장소 URL은 `https://github.com/cubefin/examples.git`, 브랜치는 `main`이다.
예제 하나가 Prism 앱 하나다. **앱 설정 → 빌드 설정**에 아래 값을 넣는다.

### 이미지를 Harbor에 올리기 (모든 언어)

빌드 방식은 **Dockerfile 빌드 후 Harbor 이미지 업로드**를 고른다. 빌드 폴더는 비워 두고, **고급 옵션**에 폴더 이름을 넣는다.

| 예제 | Docker 빌드 컨텍스트 | Dockerfile 경로 | 컨테이너 포트 |
| --- | --- | --- | --- |
| Go | `go` | `go/Dockerfile` | 8080 |
| Python | `python` | `python/Dockerfile` | 8081 |
| Java | `java` | `java/Dockerfile` | 8082 |
| Node.js | `node` | `node/Dockerfile` | 8083 |
| Ruby | `ruby` | `ruby/Dockerfile` | 8084 |
| C#/.NET | `dotnet` | `dotnet/Dockerfile` | 8085 |
| PHP | `php` | `php/Dockerfile` | 8086 |
| Rust | `rust` | `rust/Dockerfile` | 8087 |

Go는 **Go 빌드 후 Harbor 이미지 업로드**도 쓸 수 있다. 빌드 폴더 `go`, 빌드 컨텍스트 `go`, Dockerfile 경로 `go/Dockerfile`을 넣는다.
이 방식은 Dockerfile 전에 `go test`를 한 번 더 실행한다.

### 테스트·빌드만 하기 (이미지 미발행)

언어별 빌드 방식은 이미지를 만들지 않는다. 빌드 폴더에 예제 폴더를 넣는다.

| 예제 | 빌드 방식 | 빌드 폴더 |
| --- | --- | --- |
| Go | Go 테스트·빌드만 | `go` |
| Java | Java / Maven | `java` |
| Node.js | Node.js / npm | `node` |

## 새 앱 만들기

예제 폴더 하나를 새 저장소의 루트로 복사한다. 예를 들어 `java/` 안의 파일을 새 저장소 루트에 두면
`pom.xml`과 `Dockerfile`이 루트에 오므로, Prism에서 빌드 폴더·빌드 컨텍스트·Dockerfile 경로를 모두 기본값으로 둘 수 있다.
앱 이름(`pom.xml`의 `artifactId`, `package.json`의 `name` 등), 포트, `OTEL_SERVICE_NAME`을 새 앱에 맞게 바꾼다.

## Prism으로 배포할 때 trace 보내기

앱은 `OTEL_EXPORTER_OTLP_ENDPOINT`가 가리키는 곳으로 스팬을 보낸다. 값이 없으면 자기 자신(`localhost:4318`)으로 보내다 실패하므로
Observer에 trace가 쌓이지 않는다. Prism **배포 → 환경 변수**에 대상 클러스터마다 아래 값을 넣는다.

| 이름 | 값 |
| --- | --- |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | `http://observer-otlp.cubefin-agent:14318` (Observer가 설치된 클러스터의 앱용 OTLP/HTTP 주소) |
| `OTEL_SERVICE_NAME` | 앱 이름. 예: `test02` |

배포한 화면에서 「정상 요청 보내기」를 누르고 표에 나온 trace ID로 Observer에서 trace와 로그를 찾는다.

로컬에서 이미지를 만들어 확인할 수도 있다.

```sh
docker build -t cubefin-example-ruby ./ruby
docker run --rm -p 8084:8084 cubefin-example-ruby
```

브라우저에서 `http://localhost:8084/`를 연다. 컨테이너 밖에서 실행할 때는 디렉터리별로 아래 명령을 쓴다.

| 디렉터리 | 의존성·테스트 | 서버 실행 |
| --- | --- | --- |
| `ruby` | `bundle install && bundle exec ruby app_test.rb` | `bundle exec ruby app.rb` |
| `dotnet` | `dotnet test tests/Example.Tests.csproj` | `dotnet run --project src/Example.csproj --urls http://127.0.0.1:8085` |
| `php` | `composer install && composer test` | `php -S 127.0.0.1:8086 -t public public/index.php` |
| `rust` | `cargo test --locked` | `cargo run --locked` |

## 컨테이너 이미지

앱 소스, Dockerfile 또는 이미지 워크플로를 `main`에 푸시하면 GitHub Actions의
**Example container images**가 여덟 이미지를 빌드한다. 각 이미지에서 `/`와
`/` 화면, `/hello` 200, `/fail` 500(둘 다 trace ID 포함), 존재하지 않는 경로의 404를 검증한 뒤 Linux
amd64/arm64 이미지를 GHCR에 게시한다. `main`에서 **Run workflow**로 다시 게시할 수도 있다.

`ghcr.io/cubefin/examples/<go|java|node|python|ruby|dotnet|php|rust>:sha-<전체 커밋 SHA>`

Observer Helm 차트의 예제 배포는 Go·Python·Java·Node.js 네 앱을 쓴다.
[infra Helm 차트](https://github.com/cubefin/infra/tree/main/charts/observer)의
`examples.enabled=true`와 `examples.image.tag`로 네 텔레메트리 앱을
`cubefin-observer`에 배포한다. 기본값은 릴리스의 내부 OTLP/HTTP 서비스를 사용하며,
`examples.otlpHttpEndpoint`로 별도 수신기를 지정할 수 있다.

## 텔레메트리 예제 로컬 실행

먼저 연결할 OTel Collector의 OTLP/HTTP 주소를 확인한다.
[Observer 노드 Collector 설정](https://github.com/cubefin/observer/blob/main/collector/kubernetes/node.yaml)은 앱용 HTTP 포트로
14318을 사용한다. 로컬에서 포트 포워딩 중이라면 아래 주소를 그대로 쓸 수 있다.
클러스터 안에서는 허용된 Collector Service 주소로 바꾼다.

저장소 루트에서, 실행할 앱 하나를 선택한다. 아래는 Go·Python·Java·Node.js이며, 나머지 넷도 같은 환경 변수를 받는다(컨테이너로 실행하려면 `docker run -e OTEL_EXPORTER_OTLP_ENDPOINT=…`).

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

**Java (JDK 21 이상, Maven 3.9 이상)**

```sh
cd java
mvn -B package
OTEL_SERVICE_NAME=observer-example-java \
OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:14318 \
OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none \
java -javaagent:target/agent/opentelemetry-javaagent.jar -jar target/app.jar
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

브라우저로 `http://127.0.0.1:8080/`을 열어 버튼을 누르거나, 별도 터미널에서 두 경로를 호출한다. 기본 포트는 Go 8080, Python 8081, Java 8082, Node.js 8083이다.

```sh
curl -sS -i http://127.0.0.1:8080/hello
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
