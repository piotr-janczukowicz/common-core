package io.github.piotr_janczukowicz.testsupport.webhook;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import tools.jackson.databind.json.JsonMapper;

final class WebhookBodies {

    private static final JsonMapper TREE = JsonMapper.builder().build();

    private WebhookBodies() {
        throw new UnsupportedOperationException("Utility class");
    }

    static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static Collection<String> keys(final byte[] body) {
        return TREE.readTree(body).propertyNames();
    }
}
