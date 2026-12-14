package com.example.tickets;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TicketApiTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicReference<String> answer = new AtomicReference<>();
    private static final AtomicReference<String> sent = new AtomicReference<>();
    private static HttpServer server;
    @Autowired MockMvc mvc;

    @DynamicPropertySource
    static void modelEndpoint(DynamicPropertyRegistry properties) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            try (exchange) {
                sent.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                var response = JSON.createObjectNode();
                response.put("model", "llama3.2:3b").put("done", true);
                response.putObject("message").put("role", "assistant").put("content", answer.get());
                byte[] bytes = JSON.writeValueAsBytes(response);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        properties.add("spring.ai.ollama.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void classifiesThroughSpringAi() throws Exception {
        answer.set("""
            {"category":"BILLING","summary":"Customer reports a duplicate charge."}
            """);
        mvc.perform(post("/tickets/classify").contentType("application/json")
                .content("{\"complaint\":\"My card was charged twice.\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.category").value("BILLING"))
            .andExpect(jsonPath("$.summary").value("Customer reports a duplicate charge."));
        assertTrue(sent.get().contains("My card was charged twice."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"complaint\":null}", "{\"complaint\":\"\"}", "{\"complaint\":\"   \"}"})
    void rejectsMissingOrBlankComplaintBeforeCallingOllama(String body) throws Exception {
        assertBadRequestWithoutModelCall(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{\"complaint\":", "[]", "{\"complaint\":{\"text\":\"Help\"}}"})
    void rejectsUnreadableRequestBodiesBeforeCallingOllama(String body) throws Exception {
        assertBadRequestWithoutModelCall(body);
    }

    @Test
    void forwardsTheFullComplaintAtTheLengthLimit() throws Exception {
        String complaint = "a".repeat(3999) + "Z";
        String body = JSON.createObjectNode().put("complaint", complaint).toString();
        answer.set("""
            {"category":"OTHER","summary":"Unclear request."}
            """);
        sent.set(null);
        mvc.perform(post("/tickets/classify").contentType("application/json").content(body))
            .andExpect(status().isOk());
        assertNotNull(sent.get());
        assertTrue(sent.get().contains(complaint));
    }

    @Test
    void rejectsOneCharacterOverTheLimitBeforeCallingOllama() throws Exception {
        String body = JSON.createObjectNode().put("complaint", "a".repeat(4001)).toString();
        assertBadRequestWithoutModelCall(body);
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml", "application/x-www-form-urlencoded"})
    void rejectsUnsupportedMediaTypesBeforeCallingOllama(String mediaType) throws Exception {
        sent.set(null);
        mvc.perform(post("/tickets/classify").contentType(mediaType)
                .content("{\"complaint\":\"Where is my order?\"}"))
            .andExpect(status().isUnsupportedMediaType());
        assertNull(sent.get());
    }

    private void assertBadRequestWithoutModelCall(String body) throws Exception {
        sent.set(null);
        mvc.perform(post("/tickets/classify").contentType("application/json").content(body))
            .andExpect(status().isBadRequest());
        assertNull(sent.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"category\":\"UNKNOWN\",\"summary\":\"Example\"}",
        "{\"category\":0,\"summary\":\"Example\"}",
        "{\"category\":\"1\",\"summary\":\"Example\"}",
        "{\"category\":null,\"summary\":\"Example\"}",
        "{\"summary\":\"Example\"}"
    })
    void rejectsInvalidModelCategories(String response) throws Exception {
        assertInvalidModelResponse(response);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "null", "[]", "{}", "invalid JSON",
        "{\"category\":\"ACCOUNT\",\"category\":\"OTHER\",\"summary\":\"Example\"}",
        "{\"category\":\"OTHER\",\"summary\":\"Example\"} {}",
        "{\"category\":\"OTHER\",\"summary\":\"Example\",\"extra\":true}"
    })
    void rejectsMalformedOrAmbiguousModelOutput(String response) throws Exception {
        assertInvalidModelResponse(response);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"category\":\"OTHER\"}",
        "{\"category\":\"OTHER\",\"summary\":null}",
        "{\"category\":\"OTHER\",\"summary\":\"\"}",
        "{\"category\":\"OTHER\",\"summary\":\" \\t\\n\"}",
        "{\"category\":\"OTHER\",\"summary\":\"\\u00a0\\u2007\"}",
        "{\"category\":\"OTHER\",\"summary\":42}",
        "{\"category\":\"OTHER\",\"summary\":1.5}",
        "{\"category\":\"OTHER\",\"summary\":true}"
    })
    void rejectsMissingBlankAndNonTextSummaries(String response) throws Exception {
        assertInvalidModelResponse(response);
    }

    @Test
    void returnsASingleLineForMixedWhitespaceInModelSummary() throws Exception {
        answer.set("""
            {"category":"DELIVERY","summary":"\\u00a0Package\\n\\tarrived\\u2028late.  "}
            """);
        mvc.perform(post("/tickets/classify").contentType("application/json")
                .content("{\"complaint\":\"My order was late.\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.summary").value("Package arrived late."));
    }

    private void assertInvalidModelResponse(String response) throws Exception {
        answer.set(response);
        sent.set(null);
        mvc.perform(post("/tickets/classify").contentType("application/json")
                .content("{\"complaint\":\"Where is my order?\"}"))
            .andExpect(status().isBadGateway());
        assertNotNull(sent.get());
    }
}
