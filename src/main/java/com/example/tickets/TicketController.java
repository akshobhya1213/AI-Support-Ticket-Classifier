package com.example.tickets;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class TicketController {
    record TicketRequest(
        @JsonDeserialize(using = ComplaintDeserializer.class)
        // Include Unicode spaces such as nonbreaking spaces copied from a web page.
        @Pattern(regexp = "(?Us).*\\S.*")
        @NotBlank @Size(max = 4000) String complaint
    ) {}

    // Jackson normally converts numbers and booleans to strings.
    static class ComplaintDeserializer extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected complaint text");
            }
            return parser.getText();
        }
    }

    private final TicketClassifier classifier;

    TicketController(TicketClassifier classifier) {
        this.classifier = classifier;
    }

    @PostMapping("/tickets/classify")
    TicketClassification classify(@Valid @RequestBody TicketRequest request) {
        try {
            return classifier.classify(request.complaint());
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Could not obtain a valid classification from Ollama", ex);
        }
    }
}
