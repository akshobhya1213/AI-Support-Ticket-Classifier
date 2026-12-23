package com.example.tickets;

import java.net.URI;
import java.net.URISyntaxException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class OllamaSettingsCheck {
    OllamaSettingsCheck(@Value("${spring.ai.ollama.base-url}") String baseUrl,
                        @Value("${spring.ai.ollama.chat.options.model}") String model) {
        if (model.isBlank() || model.codePoints().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("Set OLLAMA_MODEL to a model name from ollama list.");
        }
        if (!isServerUrl(baseUrl)) {
            throw new IllegalArgumentException(
                "Set OLLAMA_BASE_URL to an HTTP or HTTPS server URL such as http://localhost:11434.");
        }
    }

    private static boolean isServerUrl(String value) {
        try {
            URI uri = new URI(value);
            boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            return http && uri.getHost() != null
                && uri.getPort() != 0 && uri.getPort() <= 65535
                && !uri.getRawAuthority().endsWith(":")
                && uri.getQuery() == null && uri.getFragment() == null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}
