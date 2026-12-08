package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"

	sdk "go.opentelemetry.io/otel/sdk/trace"
)

func TestRoutes(t *testing.T) {
	server := httptest.NewServer(newMux(sdk.NewTracerProvider()))
	defer server.Close()

	for _, tc := range []struct {
		path   string
		status int
	}{
		{"/", 200},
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
			var row struct {
				Route   string `json:"route"`
				Status  int    `json:"status"`
				TraceID string `json:"trace_id"`
			}
			if err := json.NewDecoder(res.Body).Decode(&row); err != nil {
				t.Fatalf("%s: %v", tc.path, err)
			}
			if row.Route != tc.path || row.Status != tc.status || len(row.TraceID) != 32 || row.TraceID == "00000000000000000000000000000000" {
				t.Errorf("%s: unexpected body %+v", tc.path, row)
			}
		}
		res.Body.Close()
	}
}
