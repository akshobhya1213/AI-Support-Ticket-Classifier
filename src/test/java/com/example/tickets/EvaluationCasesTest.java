package com.example.tickets;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EvaluationCasesTest {
    record Example(String id, String complaint, TicketClassification.Category expectedCategory) {}

    static Example[] loadExamples() throws IOException {
        return new ObjectMapper().readValue(
            Path.of("evaluation", "tickets.json").toFile(), Example[].class);
    }

    @Test
    void examplesAreUniqueValidAndBalanced() throws IOException {
        var examples = loadExamples();
        var ids = new HashSet<String>();
        var complaints = new HashSet<String>();
        var counts = new EnumMap<TicketClassification.Category, Integer>(TicketClassification.Category.class);

        for (Example example : examples) {
            assertNotNull(example.id());
            assertFalse(example.id().isBlank());
            assertTrue(ids.add(example.id()), "Repeated ID " + example.id());
            assertNotNull(example.complaint(), example.id());
            String text = example.complaint().strip().toLowerCase(Locale.ROOT);
            assertFalse(text.isEmpty(), example.id());
            assertTrue(example.complaint().length() <= 4000, example.id());
            assertTrue(complaints.add(text), "Repeated complaint at " + example.id());
            assertNotNull(example.expectedCategory(), example.id());
            counts.merge(example.expectedCategory(), 1, Integer::sum);
        }

        assertEquals(TicketClassification.Category.values().length, counts.size(), "Missing category");
        assertEquals(1, counts.values().stream().distinct().count(), "Unequal category counts");
    }
}
