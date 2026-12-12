package com.paylink.paylink.integration;

import com.paylink.paylink.integration.api.TopUpNetCallbackController;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.TopUpNetCallbackHandler;
import com.paylink.paylink.integration.ports.VerifiedCallback;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TopUpNetCallbackControllerTest {

    private static final String PATH = "/callbacks/topupnet";

    private static final String SUCCESS_BODY = """
            {
              "eventId": "TN-EVT-001",
              "paymentReference": "PAY-3001",
              "status": "success"
            }
            """;

    private final ArrayList<VerifiedCallback> received = new ArrayList<>();

    private MockMvc mvc(Optional<TopUpNetCallbackHandler> handler) {
        return MockMvcBuilders
                .standaloneSetup(new TopUpNetCallbackController(handler))
                .build();
    }

    @Test
    void forwardsSuccessfulCallbackWithItsOriginalReferences() throws Exception {
        mvc(Optional.of(received::add))
                .perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUCCESS_BODY))
                .andExpect(status().isNoContent());

        assertEquals(1, received.size());
        var callback = received.get(0);
        assertEquals("TN-EVT-001", callback.externalEventId());
        assertEquals("PAY-3001", callback.paymentReference());
        assertEquals(BillerOutcome.Kind.CONFIRMED, callback.outcome().kind());
    }

    @Test
    void rejectsCallbackWithMissingPaymentReference() throws Exception {
        mvc(Optional.of(received::add))
                .perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"TN-EVT-002","status":"success"}
                                """))
                .andExpect(status().isBadRequest());

        assertTrue(received.isEmpty());
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mvc(Optional.of(received::add))
                .perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest());

        assertTrue(received.isEmpty());
    }

    @Test
    void returnsServiceUnavailableWhenProcessingIsNotConfigured() throws Exception {
        mvc(Optional.empty())
                .perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUCCESS_BODY))
                .andExpect(status().isServiceUnavailable());
    }
}