package com.example.tickets;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class TicketController {
    record TicketRequest(@NotBlank @Size(max = 4000) String complaint) {}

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
