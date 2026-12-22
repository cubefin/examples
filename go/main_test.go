package main

import (
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	sdk "go.opentelemetry.io/otel/sdk/trace"
)

func TestRoutes(t *testing.T) {
	server := httptest.NewServer(newMux(sdk.NewTracerProvider()))
	defer server.Close()

	res, err := http.Get(server.URL + "/")
	if err != nil {
		t.Fatal(err)
	}
	page, _ := io.ReadAll(res.Body)
	res.Body.Close()
	if res.StatusCode != 200 || !strings.HasPrefix(res.Header.Get("Content-Type"), "text/html") || !strings.Contains(string(page), "CubeFin") {
		t.Errorf("/: status %d, type %q", res.StatusCode, res.Header.Get("Content-Type"))
	}

	for _, tc := range []struct {
		path   string
		status int
	}{
		{"/hello", 200},
		{"/fail", 500},
		{"/not-found", 404},
	} {
		res, err := http.Get(server.URL + tc.path)
		if err != nil {
			t.Fatal(err)
		}
		if res.StatusCode != tc.status {
			t.Errorf("%s: status %d, want %d", tc.path, res.StatusCode, tc.status)
		}
		if tc.status != 404 {
			var body struct {
				Language string `json:"language"`
				Route    string `json:"route"`
				Status   int    `json:"status"`
				TraceID  string `json:"trace_id"`
			}
			if err := json.NewDecoder(res.Body).Decode(&body); err != nil {
				t.Fatalf("%s: %v", tc.path, err)
			}
			if body.Language != "Go" || body.Route != tc.path || body.Status != tc.status || len(body.TraceID) != 32 || body.TraceID == "00000000000000000000000000000000" {
				t.Errorf("%s: unexpected body %+v", tc.path, body)
			}
		}
		res.Body.Close()
	}
}
