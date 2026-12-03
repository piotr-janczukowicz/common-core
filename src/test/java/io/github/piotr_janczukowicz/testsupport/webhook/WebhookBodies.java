package io.github.piotr_janczukowicz.testsupport.webhook;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

final class WebhookBodies {

    private static final JsonMapper TREE = JsonMapper.builder().build();

    private WebhookBodies() {
        throw new UnsupportedOperationException("Utility class");
    }

    static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static Map<String, Object> map(final byte[] body) {
        return TREE.readValue(body, new TypeReference<Map<String, Object>>() {});
    }
}
