package io.github.piotr_janczukowicz.test.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

public final class TestWebhookEvents {

    private TestWebhookEvents() {}

    public sealed interface Event permits Ping, Opened, Unknown, UnknownAction {}

    public record Ping(@JsonProperty(required = true) String zen, List<Hook> hooks) implements Event {}

    public record Hook(Integer id) {}

    public record Opened(Integer number) implements Event {
        public Opened {
            if (number != null && number < 0) {
                throw new IllegalArgumentException("number must not be negative");
            }
        }
    }

    public record Unknown(String eventName, Map<String, Object> payload) implements Event {}

    public record UnknownAction(String action, Map<String, Object> payload) implements Event {}
}
