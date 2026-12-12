import json
import os
import time
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs

PAYMENTS = {}
DEFAULT_DELAY_MS = int(os.getenv("MOCK_DELAY_MS", "0"))
FORCE_FAIL = os.getenv("MOCK_FORCE_FAIL", "false").lower() == "true"

class ElectroCoHandler(BaseHTTPRequestHandler):
    def _send_json(self, status, payload):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        parsed = urlparse(self.path)
        if parsed.path == "/health":
            return self._send_json(200, {"status": "UP", "biller": "ELECTRO_CO"})

        if parsed.path == "/v1/bills":
            qs = parse_qs(parsed.query)
            meter = qs.get("meterNumber", ["12345678"])[0]
            return self._send_json(200, {
                "meterNumber": meter,
                "amountDue": "350.00",
                "currency": "EGP"
            })

        if parsed.path.startswith("/v1/payments/") and parsed.path.endswith("/status"):
            parts = parsed.path.split("/")
            ref = parts[3]
            record = PAYMENTS.get(ref)
            if not record:
                return self._send_json(404, {"error": "Payment not found", "paymentReference": ref})
            return self._send_json(200, record)

        return self._send_json(404, {"error": "Not found"})

    def do_POST(self):
        parsed = urlparse(self.path)
        if parsed.path == "/v1/payments":
            length = int(self.headers.get("Content-Length", 0))
            data = json.loads(self.rfile.read(length).decode("utf-8") or "{}")
            ref = data.get("paymentReference", "PAY-UNKNOWN")

            # Idempotent record before delay (for Hard Case 2 status query)
            if ref not in PAYMENTS:
                PAYMENTS[ref] = {
                    "paymentReference": ref,
                    "externalReference": f"EC-{abs(hash(ref)) % 9000 + 1000}",
                    "status": "CONFIRMED"
                }

            delay_ms = int(data.get("delayMs", DEFAULT_DELAY_MS))
            if delay_ms > 0:
                time.sleep(delay_ms / 1000.0)

            if FORCE_FAIL or data.get("forceFail") is True:
                PAYMENTS[ref]["status"] = "FAILED"
                return self._send_json(502, {"paymentReference": ref, "status": "FAILED"})

            return self._send_json(200, PAYMENTS[ref])

        return self._send_json(404, {"error": "Not found"})

if __name__ == "__main__":
    port = int(os.getenv("ELECTROCO_PORT", "8081"))
    HTTPServer(("0.0.0.0", port), ElectroCoHandler).serve_forever()
