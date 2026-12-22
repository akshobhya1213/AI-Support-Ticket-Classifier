package com.example.tickets;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Stream;

import com.example.tickets.EvaluationCasesTest.Example;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OllamaSmokeIT {
    @Autowired TestRestTemplate client;

    @Value("${spring.ai.ollama.chat.options.model}")
    String model;

    static Stream<Example> sampleTickets() throws IOException {
        var samples = new EnumMap<TicketClassification.Category, Example>(TicketClassification.Category.class);
        for (Example example : EvaluationCasesTest.loadExamples()) {
            samples.putIfAbsent(example.expectedCategory(), example);
        }
        assertEquals(TicketClassification.Category.values().length, samples.size(), "Missing category");
        return samples.values().stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sampleTickets")
    @Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void classifiesOneTicketPerCategory(Example example) {
        var response = client.postForEntity("/tickets/classify",
            Map.of("complaint", example.complaint()), JsonNode.class);
        JsonNode body = response.getBody();
        String context = example.id() + " with model " + model;
        if (response.getStatusCode() != HttpStatus.OK) {
            String code = body == null ? "empty response" : body.path("code").asText("unknown error");
            fail(context + " returned " + response.getStatusCode() + " (" + code
                + "). Check the README troubleshooting section.");
        }
        assertNotNull(body, context);
        assertEquals(example.expectedCategory().name(), body.path("category").asText(), context);
        assertTrue(body.path("summary").isTextual(), context);
        assertFalse(body.path("summary").asText().isBlank(), context);
    }
}
