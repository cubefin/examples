FROM --platform=$BUILDPLATFORM golang:1.25-alpine AS build
ARG TARGETOS
ARG TARGETARCH
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY *.go index.html ./
RUN CGO_ENABLED=0 go test ./...
RUN CGO_ENABLED=0 GOOS=$TARGETOS GOARCH=$TARGETARCH go build -o /example .

FROM alpine:3.23
RUN apk add --no-cache ca-certificates
COPY --from=build /example /example
ENV APP_ADDR=0.0.0.0:8080
USER 1000:1000
EXPOSE 8080
ENTRYPOINT ["/example"]
