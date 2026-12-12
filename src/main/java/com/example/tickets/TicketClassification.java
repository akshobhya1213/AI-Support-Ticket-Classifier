package com.example.tickets;

import java.util.Objects;

public record TicketClassification(Category category, String summary) {
    public enum Category { BILLING, DELIVERY, ACCOUNT, OTHER }

    public TicketClassification {
        Objects.requireNonNull(category, "Missing category");
        if (summary == null || summary.isBlank()) {
            throw new IllegalArgumentException("Missing summary");
        }
        summary = summary.strip().replaceAll("\\s+", " ");
    }
}
