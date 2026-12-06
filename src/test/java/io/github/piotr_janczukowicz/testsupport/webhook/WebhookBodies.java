package io.github.piotr_janczukowicz.testsupport.webhook;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

final class WebhookBodies {

    private WebhookBodies() {
        throw new UnsupportedOperationException("Utility class");
    }

    static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static Map<String, Object> map(final byte[] body) {
        return JsonMapper.shared().readValue(body, new TypeReference<>() {});
    }
}
