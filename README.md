# CubeFin 애플리케이션 예제

8개 언어(Go·Python·Java·Node.js·Ruby·C#·PHP·Rust)로 만든 작은 HTTP 앱이다.
Prism으로 빌드·배포하고 Observer로 요청을 추적해 보는 데 쓴다.
8개 모두 경로와 동작이 같고, 요청마다 OpenTelemetry 서버 스팬을 만들어 OTLP/HTTP로 보내며
같은 trace ID를 JSON 로그 한 줄로 남긴다.

## 경로

| 경로 | 응답 |
| --- | --- |
| `GET /` | 예제 화면(HTML). 언어와 응답한 서버(Pod 이름)를 보이고, 버튼으로 `/hello`·`/fail`을 불러 상태·응답 시간·trace ID를 보인다 |
| `GET /hello` | 200, JSON `{language, route, status, message, host, trace_id, span_id}` |
| `GET /fail` | 500, 같은 형식. 오류 trace를 확인할 때 쓴다 |
| 그 밖 | 404 |

요청마다 표준 출력에 남기는 로그 한 줄:

```json
{"message":"request handled","route":"/hello","status":200,"trace_id":"…","span_id":"…"}
```

## 예제 목록

각 폴더는 그 자체로 하나의 앱이다. 빌드 파일, 소스, 테스트, Dockerfile이 폴더 안에 모두 있고,
Dockerfile은 빌드 중 테스트를 돌려 실패하면 이미지를 만들지 않는다.

| 예제 | 폴더 | 빌드 파일 | 테스트 | 포트 |
| --- | --- | --- | --- | --- |
| Go | [go](go/) | `go.mod` | `go test ./...` | 8080 |
| Python | [python](python/) | `requirements.txt` | `python -m unittest -v` | 8081 |
| Java | [java](java/) | `pom.xml` (Maven) | `mvn verify` | 8082 |
| Node.js | [node](node/) | `package.json` | `npm test` | 8083 |
| Ruby | [ruby](ruby/) | `Gemfile` | `bundle exec ruby app_test.rb` | 8084 |
| C# | [dotnet](dotnet/) | `src/Example.csproj` | `dotnet test tests/Example.Tests.csproj` | 8085 |
| PHP | [php](php/) | `composer.json` | `composer test` | 8086 |
| Rust | [rust](rust/) | `Cargo.toml` | `cargo test --locked` | 8087 |

- 화면은 폴더마다 있는 `index.html` 한 파일이다(Java는 `src/main/resources/index.html`, C#은 `src/index.html`). 8개가 같은 파일이므로 고칠 때는 모두 함께 바꾼다.
- Java는 OpenTelemetry Java Agent가 스팬을 만들고, 나머지는 코드에서 직접 만든다.
- PHP 이미지는 Apache로 돈다. 접속 로그에 요청마다 경로와 상태 코드가 남고, kubelet 상태 확인(`kube-probe`) 요청은 접속 로그에서 뺀다. PHP는 요청이 끝날 때 스팬을 바로 보내므로 `OTEL_EXPORTER_OTLP_ENDPOINT`가 없으면 전송을 끈다(trace ID는 그대로 만든다).

## Prism에서 빌드하기

Prism에서 이 저장소를 소스로 등록한다. Git 저장소 URL은 `https://github.com/cubefin/examples.git`, 브랜치는 `main`이다.
예제 하나가 Prism 앱 하나다. **앱 설정 → 빌드 설정**에서 빌드 방식 **Dockerfile 빌드 후 Harbor 이미지 업로드**를 고르고,
빌드 폴더는 비워 둔 채 **고급 옵션**에 아래 값을 넣는다.

| 예제 | Docker 빌드 컨텍스트 | Dockerfile 경로 | 컨테이너 포트 |
| --- | --- | --- | --- |
| Go | `go` | `go/Dockerfile` | 8080 |
| Python | `python` | `python/Dockerfile` | 8081 |
| Java | `java` | `java/Dockerfile` | 8082 |
| Node.js | `node` | `node/Dockerfile` | 8083 |
| Ruby | `ruby` | `ruby/Dockerfile` | 8084 |
| C# | `dotnet` | `dotnet/Dockerfile` | 8085 |
| PHP | `php` | `php/Dockerfile` | 8086 |
| Rust | `rust` | `rust/Dockerfile` | 8087 |

Go는 **Go 빌드 후 Harbor 이미지 업로드**도 쓸 수 있다(빌드 폴더 `go`, 빌드 컨텍스트 `go`, Dockerfile 경로 `go/Dockerfile`).
이 방식은 Dockerfile 전에 `go test`를 한 번 더 돌린다.

이미지 없이 테스트·빌드만 하려면 언어별 빌드 방식을 고르고 빌드 폴더에 예제 폴더를 넣는다.
Go(**Go 테스트·빌드만**), Java(**Java / Maven**), Node.js(**Node.js / npm**)가 있다.

## Prism으로 배포할 때 trace 보내기

앱은 `OTEL_EXPORTER_OTLP_ENDPOINT`가 가리키는 곳으로 스팬을 보낸다. 값이 없으면 자기 자신(`localhost:4318`)으로 보내다 실패해
Observer에 trace가 쌓이지 않는다. Prism **배포 → 환경 변수**에 대상 클러스터마다 아래 값을 넣는다.

| 이름 | 값 |
| --- | --- |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | `http://observer-otlp.cubefin-agent:14318` (그 클러스터에 설치된 Observer의 앱용 OTLP/HTTP 주소) |
| `OTEL_SERVICE_NAME` | 앱 이름. 예: `test02` |

배포한 주소를 열어 「정상 요청 보내기」를 누르고, 표에 나온 trace ID로 Observer에서 trace와 로그를 찾는다.

## 로컬에서 실행하기

이미지로 실행하는 것이 가장 간단하다. 예제 폴더와 포트만 바꾸면 8개 모두 같다.

```sh
docker build -t cubefin-example-go ./go
docker run --rm -p 8080:8080 \
  -e OTEL_SERVICE_NAME=example-go \
  -e OTEL_EXPORTER_OTLP_ENDPOINT=http://host.docker.internal:14318 \
  cubefin-example-go
```

브라우저에서 `http://localhost:8080/`을 연다. trace를 받을 Collector가 없으면 `OTEL_EXPORTER_OTLP_ENDPOINT` 줄을 빼도 된다.
Observer Collector의 앱용 OTLP/HTTP 포트는 14318이므로, 클러스터의 Collector를 포트 포워딩해 쓰면 위 주소 그대로 보낼 수 있다.

컨테이너 없이 돌릴 때는 폴더 안에서 아래 명령을 쓴다. 환경 변수는 위와 같다(`OTEL_EXPORTER_OTLP_ENDPOINT=http://127.0.0.1:14318`).

| 폴더 | 준비·테스트 | 서버 실행 |
| --- | --- | --- |
| `go` | `go test ./...` | `go run .` |
| `python` | `python3 -m venv .venv && .venv/bin/pip install -r requirements.txt` | `.venv/bin/python app.py` |
| `java` | `mvn -B package` | `OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none java -javaagent:target/agent/opentelemetry-javaagent.jar -jar target/app.jar` |
| `node` | `npm ci && npm test` | `npm start` |
| `ruby` | `bundle install && bundle exec ruby app_test.rb` | `bundle exec ruby app.rb` |
| `dotnet` | `dotnet test tests/Example.Tests.csproj` | `dotnet run --project src/Example.csproj --urls http://127.0.0.1:8085` |
| `php` | `composer install && composer test` | `OTEL_PHP_AUTOLOAD_ENABLED=true php -S 127.0.0.1:8086 -t public public/index.php` |
| `rust` | `cargo test --locked` | `cargo run --locked` |

## trace 확인하기

1. 화면의 버튼을 누르거나 `curl -i http://127.0.0.1:8080/hello`, `curl -i http://127.0.0.1:8080/fail`을 부른다.
2. 응답과 표준 출력 로그의 `trace_id`가 같은지 본다.
3. Collector(Observer)에서 `OTEL_SERVICE_NAME`과 trace ID로 SERVER 스팬을 찾는다. `/fail`은 500을 돌려주고 스팬을 오류로 표시한다.
4. Kubernetes에서는 표준 출력을 Observer의 로그 수집기가 읽으므로, 같은 trace ID로 로그도 함께 찾을 수 있다. 로컬에서는 화면에만 나온다.
5. Observer의 spanmetrics가 켜져 있으면 스팬에서 요청 수·오류·지연 시간 분포를 집계한다. 앱이 메트릭을 따로 보내지는 않는다.

## 새 앱 만들기

예제 폴더 하나를 새 저장소의 루트로 복사한다. 예를 들어 `java/` 안의 파일을 새 저장소 루트에 두면
`pom.xml`과 `Dockerfile`이 루트에 오므로, Prism에서 빌드 폴더·빌드 컨텍스트·Dockerfile 경로를 모두 기본값으로 둘 수 있다.
앱 이름(`pom.xml`의 `artifactId`, `package.json`의 `name` 등), 포트, `OTEL_SERVICE_NAME`을 새 앱에 맞게 바꾼다.
서비스마다 `OTEL_SERVICE_NAME`을 다르게 정해야 Observer에서 구분된다.

## 컨테이너 이미지

앱 소스, Dockerfile 또는 이미지 워크플로를 `main`에 올리면 GitHub Actions **Example container images**가 8개 이미지를 만든다.
각 이미지에서 `/` 화면, `/hello` 200, `/fail` 500(둘 다 trace ID 포함), 없는 경로 404를 확인한 뒤
Linux amd64/arm64 이미지를 GHCR에 올린다. `main`에서 **Run workflow**로 다시 올릴 수도 있다.

`ghcr.io/cubefin/examples/<go|java|node|python|ruby|dotnet|php|rust>:sha-<전체 커밋 SHA>`

[Observer 차트](https://github.com/cubefin/observer/tree/main/charts)는 `examples.enabled=true`이면 이 이미지들을 함께 배포하고
1분마다 `/`와 `/fail`을 불러 예제 데이터를 만든다. 쓸 이미지는 `examples.image.tag`로 정하고, 스팬을 보낼 곳은
기본으로 그 릴리스의 OTLP/HTTP 서비스이며 `examples.otlpHttpEndpoint`로 바꿀 수 있다.
