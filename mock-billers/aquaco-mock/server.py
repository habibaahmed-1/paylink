import os
import re
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

PAYMENTS = {}
BILLS = {"W-1001": "100.00"}
DEFAULT_DELAY_SEC = float(os.getenv("MOCK_DELAY_SEC", "2.0"))
FORCE_FAIL = os.getenv("MOCK_FORCE_FAIL", "false").lower() == "true"

def extract_tag(xml_text, tag):
    m = re.search(rf"<{tag}>(.*?)</{tag}>", xml_text, re.DOTALL)
    return m.group(1).strip() if m else ""

class AquaCoHandler(BaseHTTPRequestHandler):
    def _send_xml(self, status, xml_body):
        raw = xml_body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/xml; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        if self.path == "/health":
            return self._send_xml(200, "<Health><Status>UP</Status></Health>")
        return self._send_xml(404, "<Error>Not Found</Error>")

    def do_POST(self):
        if self.path != "/aquaco/soap":
            return self._send_xml(404, "<Error>Not Found</Error>")

        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length).decode("utf-8")

        if DEFAULT_DELAY_SEC > 0:
            time.sleep(DEFAULT_DELAY_SEC)

        if FORCE_FAIL:
            return self._send_xml(500, "<Fault><Reason>Simulated AquaCo Failure</Reason></Fault>")

        if "<WaterBillInquiry>" in body:
            sub = extract_tag(body, "SubscriberNumber") or "W-1001"
            due = BILLS.get(sub, "100.00")
            return self._send_xml(200, f"""<WaterBillDetails>
  <SubscriberNumber>{sub}</SubscriberNumber>
  <OutstandingAmount>{due}</OutstandingAmount>
  <Currency>EGP</Currency>
</WaterBillDetails>""")

        if "<WaterPayment>" in body:
            ref = extract_tag(body, "ClientReference")
            sub = extract_tag(body, "SubscriberNumber") or "W-1001"
            paid = float(extract_tag(body, "PaidAmount") or "0")
            due = float(BILLS.get(sub, "100.00"))

            if ref in PAYMENTS:
                return self._send_xml(200, PAYMENTS[ref])

            if paid > due:
                res = f"""<WaterPaymentResult>
  <ClientReference>{ref}</ClientReference>
  <ResultCode>OVERPAYMENT</ResultCode>
  <ResultMessage>Payment amount exceeds the bill amount.</ResultMessage>
</WaterPaymentResult>"""
                PAYMENTS[ref] = res
                return self._send_xml(200, res)

            prov_ref = f"AQ-{abs(hash(ref)) % 9000 + 1000}"
            res = f"""<WaterPaymentResult>
  <ClientReference>{ref}</ClientReference>
  <ProviderReference>{prov_ref}</ProviderReference>
  <ResultCode>OK</ResultCode>
</WaterPaymentResult>"""
            PAYMENTS[ref] = res
            return self._send_xml(200, res)

        if "<WaterPaymentStatus>" in body:
            ref = extract_tag(body, "ClientReference")
            res = PAYMENTS.get(ref)
            if not res:
                return self._send_xml(404, f"<WaterPaymentResult><ClientReference>{ref}</ClientReference><ResultCode>NOT_FOUND</ResultCode></WaterPaymentResult>")
            return self._send_xml(200, res)

        return self._send_xml(400, "<Error>Unsupported SOAP operation</Error>")

if __name__ == "__main__":
    HTTPServer(("0.0.0.0", 8082), AquaCoHandler).serve_forever()
