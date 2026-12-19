package com.example.tickets;

import java.util.Objects;

public record TicketClassification(Category category, String summary) {
    public enum Category { BILLING, DELIVERY, ACCOUNT, OTHER }

    public TicketClassification {
        Objects.requireNonNull(category, "Missing category");
        if (summary == null) {
            throw new IllegalArgumentException("Missing summary");
        }
        summary = summary.replaceAll("(?U)\\s+", " ").strip();
        if (summary.codePoints().noneMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Summary must contain text");
        }
        if (summary.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Unexpected control character in summary");
        }
    }
}
