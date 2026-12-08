*# PayLink Phase 2 Module Contracts*



*## ElectroCo Mock Biller Contract*



*### 1. Bill inquiry (v1)*



*Request: `GET /v1/bills?meterNumber=12345678`*



*Successful response: `200 OK`*



*```json*

*{*

&#x20; *"amountDue": "350.00",*

&#x20; *"currency": "EGP"*

*}*

*```*

### 2. Submit a payment (v1)

Request: `POST /v1/payments` with `Content-Type: application/json`.

```json
{
  "paymentReference": "PAY-1001",
  "meterNumber": "12345678",
  "amount": "350.00",
  "currency": "EGP"
}
```

The amount sent to ElectroCo is the bill amount. PayLink's service fee is charged separately.

Normal response: `200 OK`, in under one second.

```json
{
  "paymentReference": "PAY-1001",
  "externalReference": "EC-9001",
  "status": "CONFIRMED"
}
```

### 3. Query a payment's status (v1)

Request: `GET /v1/payments/PAY-1001/status`

Use the original payment reference. For the confirmed payment above, the mock
returns `200 OK` with the same payment reference, external reference and status
shown in section 2. A status query must never create another payment.

### 4. Timeout scenario (Hard Case 2)

In this mock scenario, ElectroCo records the payment but delays its response
for 12 seconds. PayLink stops waiting after 10 seconds. The adapter reports
TIMEOUT, the payment becomes Unknown, and the funds remain held.

PayLink queries the original payment reference at 1, 5 and 15 minutes after
entry into Unknown, stopping as soon as the outcome is confirmed. For this
scenario, the first status query returns CONFIRMED.

## AquaCo Mock Biller Contract

Endpoint: `POST /aquaco/soap`
Content-Type: `text/xml; charset=utf-8`

Each example below shows the XML element inside the SOAP Body.
The mock responds within 2 to 4 seconds during normal operation.

### 1. Bill inquiry

Request body:

```xml
<WaterBillInquiry>
  <SubscriberNumber>W-1001</SubscriberNumber>
</WaterBillInquiry>
```

Response body:

```xml
<WaterBillDetails>
  <SubscriberNumber>W-1001</SubscriberNumber>
  <OutstandingAmount>100.00</OutstandingAmount>
  <Currency>EGP</Currency>
</WaterBillDetails>
```

### 2. Successful payment

Request body:

```xml
<WaterPayment>
  <ClientReference>PAY-2001</ClientReference>
  <SubscriberNumber>W-1001</SubscriberNumber>
  <PaidAmount>100.00</PaidAmount>
</WaterPayment>
```

Response body:

```xml
<WaterPaymentResult>
  <ClientReference>PAY-2001</ClientReference>
  <ProviderReference>AQ-9001</ProviderReference>
  <ResultCode>OK</ResultCode>
</WaterPaymentResult>
```

The adapter maps `OK` to `CONFIRMED`. For the Phase 1 success test,
the mock returns this response after 4 seconds.

### 3. Overpayment refusal (Hard Case 3)

Start this test with an unpaid bill of 100.00 EGP. Send the same
WaterPayment structure with a new ClientReference of PAY-2002
and a PaidAmount of 100.01. AquaCo returns:

```xml
<WaterPaymentResult>
  <ClientReference>PAY-2002</ClientReference>
  <ResultCode>OVERPAYMENT</ResultCode>
  <ResultMessage>Payment amount exceeds the bill amount.</ResultMessage>
</WaterPaymentResult>
```

The adapter returns `REFUSED` with reasonCode `OVERPAYMENT` and the
reasonMessage above. PayLink marks the payment Failed, releases the
full hold, and sends the customer an SMS explaining the refusal.

### 4. Status query

Send `WaterPaymentStatus` with the original `ClientReference`.
Return the stored `WaterPaymentResult` for that reference.
The query must not create a payment.

## TopUpNet Mock Biller Contract

Protocol: REST with JSON. The customer supplies the mobile number and
top-up amount. All amounts in these examples are in EGP.

### 1. Submit a mobile top-up

PayLink sends `POST /v1/topups` to TopUpNet:

```json
{
  "paymentReference": "PAY-3001",
  "mobileNumber": "01000000001",
  "amount": "50.00"
}
```

TopUpNet responds with `202 Accepted`:

```json
{
  "paymentReference": "PAY-3001",
  "status": "accepted"
}
```

The adapter maps `accepted` to `PENDING`. PayLink keeps the payment
in SentToBiller and keeps the full total, including the fee, held.

### 2. Deliver the final callback

TopUpNet sends `POST /callbacks/topupnet` to PayLink. The mock uses
a configurable PayLink base URL.

Success example:

```json
{
  "eventId": "TN-EVT-001",
  "paymentReference": "PAY-3001",
  "status": "success"
}
```

A matching payment in SentToBiller or Unknown becomes Completed.
PayLink captures the held funds exactly once.

Failure example for a separate payment:

```json
{
  "eventId": "TN-EVT-002",
  "paymentReference": "PAY-3002",
  "status": "failed",
  "reasonCode": "TOPUP_DECLINED",
  "reasonMessage": "The mobile top-up was declined."
}
```

The payment becomes Failed. PayLink releases the full hold to the
funding wallet and records the payment as Refunded after release.

### 3. Duplicate callback (Hard Case 6)

Send the PAY-3001 success callback twice. PayLink completes the payment
and captures the funds on the first delivery. On the second delivery,
it logs the duplicate. The payment stays Completed and no new ledger
entry is created.

If a callback references an unknown payment, log the unmatched reference
and leave all payments and wallet balances unchanged.

### 4. Missing callback and status query

If no final result arrives within 5 minutes of `accepted`, the payment
becomes Unknown and the full total remains held.

PayLink sends `GET /v1/topups/PAY-3001/status` using the original
payment reference. The mock returns that reference and its current
status: `accepted`, `success` or `failed`. While the result is unresolved,
check at 1, 5 and 15 minutes after entry into Unknown. Stop checking
when a final outcome is confirmed.