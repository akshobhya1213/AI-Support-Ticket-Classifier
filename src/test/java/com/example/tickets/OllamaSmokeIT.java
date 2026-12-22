package com.example.tickets;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Stream;

import com.example.tickets.EvaluationCasesTest.Example;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OllamaSmokeIT {
    @Autowired TestRestTemplate client;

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
    void classifiesOneTicketPerCategory(Example example) {
        var response = client.postForEntity("/tickets/classify",
            Map.of("complaint", example.complaint()), JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode(), example.id());
        JsonNode body = response.getBody();
        assertNotNull(body, example.id());
        assertEquals(example.expectedCategory().name(), body.path("category").asText(), example.id());
        assertTrue(body.path("summary").isTextual(), example.id());
        assertFalse(body.path("summary").asText().isBlank(), example.id());
    }
}
