"""Route tests for the example app. Run with: python -m unittest -v"""
import json
import threading
import unittest
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer

from opentelemetry.sdk.trace import TracerProvider

from app import make_handler


class RouteTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tracer = TracerProvider().get_tracer("test")
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(tracer))
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()
        cls.base_url = f"http://127.0.0.1:{cls.server.server_address[1]}"

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def get(self, path):
        try:
            with urllib.request.urlopen(self.base_url + path) as response:
                return response.status, response.read()
        except urllib.error.HTTPError as error:
            return error.code, error.read()

    def test_page(self):
        code, body = self.get("/")
        self.assertEqual(code, 200)
        self.assertIn(b"CubeFin", body)

    def test_routes(self):
        for path, status in (("/hello", 200), ("/fail", 500)):
            with self.subTest(path=path):
                code, body = self.get(path)
                self.assertEqual(code, status)
                row = json.loads(body)
                self.assertEqual(row["language"], "Python")
                self.assertEqual(row["route"], path)
                self.assertEqual(row["status"], status)
                self.assertRegex(row["trace_id"], r"^[0-9a-f]{32}$")
                self.assertNotEqual(row["trace_id"], "0" * 32)

    def test_unknown_path(self):
        self.assertEqual(self.get("/not-found")[0], 404)


if __name__ == "__main__":
    unittest.main()
