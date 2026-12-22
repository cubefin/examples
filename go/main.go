package main

import (
	"context"
	_ "embed"
	"encoding/json"
	"errors"
	"log"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"go.opentelemetry.io/contrib/instrumentation/net/http/otelhttp"
	"go.opentelemetry.io/otel/exporters/otlp/otlptrace/otlptracehttp"
	"go.opentelemetry.io/otel/propagation"
	"go.opentelemetry.io/otel/sdk/resource"
	sdk "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/trace"
)

func run(ctx context.Context) error {
	exporter, err := otlptracehttp.New(ctx)
	if err != nil {
		return err
	}
	tp := sdk.NewTracerProvider(sdk.WithBatcher(exporter), sdk.WithResource(resource.Default()))
	defer func() {
		ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		if err := tp.Shutdown(ctx); err != nil {
			log.Print(err)
		}
	}()
	mux := newMux(tp)
	addr := os.Getenv("APP_ADDR")
	if addr == "" {
		addr = "127.0.0.1:8080"
	}
	srv := &http.Server{Addr: addr, Handler: mux, ReadHeaderTimeout: 5 * time.Second}
	done := make(chan struct{})
	go func() {
		select {
		case <-ctx.Done():
			shut, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			defer cancel()
			_ = srv.Shutdown(shut)
		case <-done:
		}
	}()
	defer close(done)
	err = srv.ListenAndServe()
	if errors.Is(err, http.ErrServerClosed) {
		return nil
	}
	return err
}

//go:embed index.html
var indexHTML []byte

// newMux registers the example routes. Each request becomes a server span and a JSON log row.
// / returns the example page. /hello and /fail return JSON with the trace ID.
func newMux(tp trace.TracerProvider) *http.ServeMux {
	host, _ := os.Hostname()
	route := func(path string, status int) http.Handler {
		return otelhttp.NewHandler(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			sc := trace.SpanContextFromContext(r.Context())
			row := map[string]any{"message": "request handled", "route": path, "status": status, "trace_id": sc.TraceID().String(), "span_id": sc.SpanID().String()}
			if err := json.NewEncoder(os.Stdout).Encode(row); err != nil {
				log.Print(err)
			}
			if path == "/" {
				w.Header().Set("Content-Type", "text/html; charset=utf-8")
				_, _ = w.Write(indexHTML)
				return
			}
			message := "Go example is running"
			if status >= 500 {
				message = "intentional error"
			}
			w.Header().Set("Content-Type", "application/json")
			w.WriteHeader(status)
			_ = json.NewEncoder(w).Encode(map[string]any{
				"language": "Go", "route": path, "status": status, "message": message, "host": host,
				"trace_id": sc.TraceID().String(), "span_id": sc.SpanID().String(),
			})
		}), "GET "+path, otelhttp.WithTracerProvider(tp), otelhttp.WithPropagators(propagation.TraceContext{}))
	}
	mux := http.NewServeMux()
	mux.Handle("GET /{$}", route("/", 200))
	mux.Handle("GET /hello", route("/hello", 200))
	mux.Handle("GET /fail", route("/fail", 500))
	return mux
}

func main() {
	ctx, cancel := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer cancel()
	if err := run(ctx); err != nil {
		log.Fatal(err)
	}
}
