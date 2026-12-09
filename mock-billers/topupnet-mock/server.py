import json
import os
import threading
import time
import urllib.request
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse

TOPUPS = {}
PAYLINK_CALLBACK_URL = os.getenv("PAYLINK_CALLBACK_URL", "http://app:8080/callbacks/topupnet")
CALLBACK_DELAY_SEC = float(os.getenv("MOCK_CALLBACK_DELAY_SEC", "1.0"))
SEND_CALLBACK = os.getenv("MOCK_SEND_CALLBACK", "true").lower() == "true"
DUPLICATE_CALLBACK = os.getenv("MOCK_DUPLICATE_CALLBACK", "false").lower() == "true"
FORCE_FAIL = os.getenv("MOCK_FORCE_FAIL", "false").lower() == "true"

def deliver_callback(ref, final_status, duplicate=False):
    time.sleep(CALLBACK_DELAY_SEC)
    TOPUPS[ref]["status"] = final_status
    payload = {
        "eventId": f"TN-EVT-{abs(hash(ref)) % 9000 + 1000}",
        "paymentReference": ref,
        "status": final_status
    }
    if final_status == "failed":
        payload["reasonCode"] = "TOPUP_DECLINED"
        payload["reasonMessage"] = "The mobile top-up was declined."

    attempts = 2 if duplicate else 1
    for _ in range(attempts):
        try:
            req = urllib.request.Request(
                PAYLINK_CALLBACK_URL,
                data=json.dumps(payload).encode("utf-8"),
                headers={"Content-Type": "application/json"},
                method="POST"
            )
            urllib.request.urlopen(req, timeout=5)
        except Exception:
            pass

class TopUpNetHandler(BaseHTTPRequestHandler):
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
            return self._send_json(200, {"status": "UP", "biller": "TOPUP_NET"})

        if parsed.path.startswith("/v1/topups/") and parsed.path.endswith("/status"):
            ref = parsed.path.split("/")[3]
            record = TOPUPS.get(ref)
            if not record:
                return self._send_json(404, {"error": "Topup not found", "paymentReference": ref})
            return self._send_json(200, record)

        return self._send_json(404, {"error": "Not found"})

    def do_POST(self):
        parsed = urlparse(self.path)
        if parsed.path == "/v1/topups":
            length = int(self.headers.get("Content-Length", 0))
            data = json.loads(self.rfile.read(length).decode("utf-8") or "{}")
            ref = data.get("paymentReference", "PAY-UNKNOWN")

            TOPUPS[ref] = {"paymentReference": ref, "status": "accepted"}
            final_status = "failed" if (FORCE_FAIL or data.get("forceFail") is True) else "success"
            dup = DUPLICATE_CALLBACK or (data.get("duplicateCallback") is True)

            if SEND_CALLBACK and data.get("skipCallback") is not True:
                threading.Thread(target=deliver_callback, args=(ref, final_status, dup), daemon=True).start()

            return self._send_json(202, TOPUPS[ref])

        return self._send_json(404, {"error": "Not found"})

if __name__ == "__main__":
    HTTPServer(("0.0.0.0", 8083), TopUpNetHandler).serve_forever()
