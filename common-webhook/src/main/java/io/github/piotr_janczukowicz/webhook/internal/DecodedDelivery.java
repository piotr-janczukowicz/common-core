package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.TypeFactory;

/**
 * One delivery {@link WebhookDecoding} decoded: the typed event, the value of the event header, the body as a map
 * (built on first use, once) and why a known record fell back to an unknown one. Not thread-safe: it belongs to the
 * call that decoded it.
 *
 * @param <E> the root type of the vendor's events
 */
public final class DecodedDelivery<E> {

    private static final JavaType PAYLOAD_TYPE =
            TypeFactory.createDefaultInstance().constructMapType(Map.class, String.class, Object.class);

    private final JsonMapper mapper;
    private final JsonNode root;
    private final @Nullable String eventName;
    private @Nullable Map<String, Object> payload;
    private @Nullable E event;
    private @Nullable String fallbackReason;

    DecodedDelivery(final JsonMapper mapper, final JsonNode root, final @Nullable String eventName) {
        this.mapper = mapper;
        this.root = root;
        this.eventName = eventName;
    }

    /**
     * The typed event.
     *
     * @return the record of the delivery, or an unknown event
     */
    public E event() {
        return requireNonNull(event, "event");
    }

    /**
     * The value of the event header, as sent.
     *
     * @return the value, or {@code null} when there was no event header
     */
    public @Nullable String eventName() {
        return eventName;
    }

    /**
     * The body as a map, with every field untouched.
     *
     * @return the body
     */
    public Map<String, Object> payload() {
        Map<String, Object> built = payload;
        if (built == null) {
            built = mapper.convertValue(root, PAYLOAD_TYPE);
            payload = built;
        }
        return built;
    }

    /**
     * Why a known record was kept as an unknown one.
     *
     * @return the failing property and why, never the body; {@code null} when the event decoded as its own record or is
     *     genuinely unknown
     */
    public @Nullable String fallbackReason() {
        return fallbackReason;
    }

    DecodedDelivery<E> with(final E decoded, final @Nullable String reason) {
        this.event = decoded;
        this.fallbackReason = reason;
        return this;
    }
}
