# CubeFin 애플리케이션 예제

[Go](go/main.go), [Python](python/app.py), [Java](java/App.java), [Node.js](node/app.js) 모두 `/hello`(200)와 `/fail`(500)을 제공한다.
요청마다 서버 스팬을 OTLP/HTTP로 보내고, 같은 trace ID와 span ID를 JSON 로그로 stdout에 쓴다.

Prism에서는 이 저장소를 체크아웃해 언어별 CI를 실행하고, Observer에서는 같은 소스의
컨테이너를 배포해 로그·스팬과 스팬 기반 메트릭을 검증한다.

## CI와 컨테이너 이미지

언어별 디렉터리는 자체 Docker 빌드 컨텍스트다. 예를 들어 Go 이미지는
`docker build -t cubefin-example-go ./go`로 빌드한다. Java·Node.js·Python도
각각 `./java`, `./node`, `./python`을 사용한다.

앱 소스, Dockerfile 또는 이미지 워크플로를 `main`에 푸시하면 GitHub Actions의
**Example container images**가 네 앱의 Linux amd64/arm64 이미지를 같은 커밋 태그로 게시한다.
`main`에서 **Run workflow**로 다시 게시할 수도 있다.

`ghcr.io/cubefin/examples/<go|java|node|python>:sha-<전체 커밋 SHA>`

Observer에서는 [infra Helm 차트](https://github.com/cubefin/infra/tree/main/charts/observer)의
`examples.enabled=true`, `examples.image.tag`, `examples.otlpHttpEndpoint`를 지정해
`cubefin-observer`에 네 앱을 함께 설치한다. OTLP 주소에는 앱에서 접근 가능한
Collector의 OTLP/HTTP 기본 URL을 사용한다. Helm이 이미지 주소를 배포 매니페스트에 넣으면
Kubernetes가 GHCR에서 이미지를 내려받는다. 비공개 패키지는 `cubefin-observer`의
이미지 pull Secret을 차트의 `imagePullSecrets`에 지정한다.

## 실행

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
