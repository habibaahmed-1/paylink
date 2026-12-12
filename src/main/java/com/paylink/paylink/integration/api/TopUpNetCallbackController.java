package com.paylink.paylink.integration.api;

import com.paylink.paylink.integration.pattern.adapter.TopUpNetCallbackDecoder;
import com.paylink.paylink.integration.ports.CallbackEnvelope;
import com.paylink.paylink.integration.ports.TopUpNetCallbackHandler;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

@RestController
public class TopUpNetCallbackController {

    private final TopUpNetCallbackDecoder decoder = new TopUpNetCallbackDecoder();
    private final Optional<TopUpNetCallbackHandler> handler;

    public TopUpNetCallbackController(Optional<TopUpNetCallbackHandler> handler) {
        this.handler = handler;
    }

    @PostMapping(
            path = "/callbacks/topupnet",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<Void> receiveCallback(
            @RequestBody String body,
            @RequestHeader Map<String, String> headers
    ) {
        VerifiedCallback callback;
        try {
            callback = decoder.decodeCallback(new CallbackEnvelope(body, headers));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().build();
        }

        if (handler.isEmpty()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        handler.get().handle(callback);
        return ResponseEntity.noContent().build();
    }
}