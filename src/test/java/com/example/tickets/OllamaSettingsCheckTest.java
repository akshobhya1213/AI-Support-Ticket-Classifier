package com.example.tickets;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class OllamaSettingsCheckTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(OllamaSettingsCheck.class);

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:11434", "https://example.test/ollama", "http://[::1]:11434/"})
    void acceptsServerOverridesWithoutContactingThem(String url) {
        context.withPropertyValues("OLLAMA_BASE_URL=" + url, "OLLAMA_MODEL=team/model:latest")
            .run(app -> {
                assertThat(app).hasNotFailed();
                assertThat(app.getEnvironment().getProperty("spring.ai.ollama.base-url")).isEqualTo(url);
                assertThat(app.getEnvironment().getProperty("spring.ai.ollama.chat.options.model"))
                    .isEqualTo("team/model:latest");
            });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "localhost:11434", "ftp://example.test", "http://", "http://bad host",
        "http://localhost:", "http://localhost:0", "http://localhost:65536", "https://example.test?q=1",
        "https://example.test/#fragment"})
    void identifiesInvalidServerSettings(String url) {
        context.withPropertyValues("OLLAMA_BASE_URL=" + url, "OLLAMA_MODEL=local:latest")
            .run(app -> assertThat(app.getStartupFailure()).rootCause()
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("OLLAMA_BASE_URL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "two words"})
    void identifiesInvalidModelSettings(String model) {
        context.withPropertyValues("OLLAMA_BASE_URL=http://localhost:11434", "OLLAMA_MODEL=" + model)
            .run(app -> assertThat(app.getStartupFailure()).rootCause()
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("OLLAMA_MODEL"));
    }
}
