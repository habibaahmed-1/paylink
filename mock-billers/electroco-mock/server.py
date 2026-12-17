
import hashlib
import hmac
import json
import os
import time

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

PAYMENTS = {}

DEFAULT_DELAY_MS = int(os.getenv("MOCK_DELAY_MS", "0"))
FORCE_FAIL = os.getenv("MOCK_FORCE_FAIL", "false").lower() == "true"

SIGNING_SECRET = os.getenv(
    "ELECTROCO_SIGNING_SECRET",
    "local-electroco-development-secret"
).encode("utf-8")

SIGNATURE_TOLERANCE_SECONDS = 300


class ElectroCoHandler(BaseHTTPRequestHandler):

    def _send_json(self, status, payload):
        body = json.dumps(
            payload,
            separators=(",", ":")
        ).encode("utf-8")

        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()

        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _read_body(self):
        length = int(self.headers.get("Content-Length", "0"))

        if length < 0 or length > 1_000_000:
            raise ValueError("Invalid request body size")

        return self.rfile.read(length)

    def _verify_signature(self, body):
        timestamp = self.headers.get("X-ElectroCo-Timestamp")
        signature = self.headers.get("X-ElectroCo-Signature")

        if not timestamp or not signature:
            return False

        try:
            timestamp_value = int(timestamp)

            if abs(time.time() - timestamp_value) > SIGNATURE_TOLERANCE_SECONDS:
                return False

        except ValueError:
            return False

        canonical = (
            timestamp
            + "\n"
            + self.command
            + "\n"
            + self.path
            + "\n"
            + body.decode("utf-8")
        )

        expected = hmac.new(
            SIGNING_SECRET,
            canonical.encode("utf-8"),
            hashlib.sha256
        ).hexdigest()

        return hmac.compare_digest(expected, signature)

    def _authorized(self, body):
        if not self._verify_signature(body):
            self._send_json(401, {
                "error": "Invalid or missing ElectroCo signature"
            })
            return False

        return True

    def _payment_response(self, record):
        return {
            "paymentRef": record["paymentRef"],
            "providerReference": record["providerReference"],
            "status": record["status"],
            "reasonCode": record["reasonCode"],
            "reasonMessage": record["reasonMessage"]
        }

    def do_GET(self):
        parsed = urlparse(self.path)

        if parsed.path == "/health":
            return self._send_json(200, {
                "status": "UP",
                "biller": "ELECTRO_CO",
                "apiVersion": "v2"
            })

        body = b""

        if not self._authorized(body):
            return

        if parsed.path == "/v2/bills":
            qs = parse_qs(parsed.query)
            meter = qs.get("meterId", [None])[0]

            if not meter:
                return self._send_json(400, {
                    "error": "meterId is required"
                })

            return self._send_json(200, {
                "meterId": meter,
                "amountPiasters": 35000,
                "currency": "EGP"
            })

        prefix = "/v2/payments/"

        if parsed.path.startswith(prefix):
            ref = unquote(parsed.path[len(prefix):])

            if not ref:
                return self._send_json(400, {
                    "error": "paymentRef is required"
                })

            record = PAYMENTS.get(ref)

            if not record:
                return self._send_json(404, {
                    "error": "Payment not found",
                    "paymentRef": ref
                })

            return self._send_json(
                200,
                self._payment_response(record)
            )

        return self._send_json(404, {
            "error": "Not found"
        })

    def do_POST(self):
        parsed = urlparse(self.path)

        if parsed.path != "/v2/payments":
            return self._send_json(404, {
                "error": "Not found"
            })

        try:
            body = self._read_body()
        except (ValueError, OSError):
            return self._send_json(400, {
                "error": "Invalid request body"
            })

        if not self._authorized(body):
            return

        try:
            data = json.loads(body.decode("utf-8") or "{}")
        except (json.JSONDecodeError, UnicodeDecodeError):
            return self._send_json(400, {
                "error": "Invalid JSON"
            })

        ref = data.get("paymentRef")
        meter = data.get("meterId")
        amount = data.get("amountPiasters")
        currency = data.get("currency")

        if (
            not isinstance(ref, str)
            or not ref.strip()
            or not isinstance(meter, str)
            or not meter.strip()
            or type(amount) is not int
            or amount <= 0
            or currency != "EGP"
        ):
            return self._send_json(400, {
                "error": "Invalid payment details"
            })

        existing = PAYMENTS.get(ref)

        if existing:
            if (
                existing["meterId"] != meter
                or existing["amountPiasters"] != amount
            ):
                return self._send_json(409, {
                    "error": "Payment reference already used with different details",
                    "paymentRef": ref
                })

            return self._send_json(
                200,
                self._payment_response(existing)
            )

        failed = FORCE_FAIL or str(meter).strip() == "20000000"

        record = {
            "paymentRef": ref,
            "meterId": meter,
            "amountPiasters": amount,
            "currency": currency,
            "providerReference": "EC-" + hashlib.sha256(
                ref.encode("utf-8")
            ).hexdigest()[:12].upper(),
            "status": "FAILED" if failed else "CONFIRMED",
            "reasonCode": "PAYMENT_DECLINED" if failed else None,
            "reasonMessage": (
                "ElectroCo declined the payment."
                if failed else None
            )
        }

        # Store the payment before applying the delay.
        # ThreadingHTTPServer allows a status query during this delay.
        PAYMENTS[ref] = record

        delay_ms = max(0, DEFAULT_DELAY_MS)
        if str(meter).strip() == "99999999":
            delay_ms = max(delay_ms, 12000)

        if delay_ms > 0:
            time.sleep(delay_ms / 1000.0)

        response = self._payment_response(record)

        if failed:
            return self._send_json(502, response)

        return self._send_json(200, response)

    def log_message(self, format, *args):
        print("[ElectroCo Mock] " + (format % args))


if __name__ == "__main__":
    port = int(os.getenv("ELECTROCO_PORT", "8081"))

    server = ThreadingHTTPServer(
        ("0.0.0.0", port),
        ElectroCoHandler
    )

    print(f"ElectroCo v2 Mock running on port {port}")

    server.serve_forever()
