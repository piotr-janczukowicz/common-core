package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requirePositive;

import io.github.piotr_janczukowicz.util.BoundedReadLimitException;
import io.github.piotr_janczukowicz.util.IoUtils;
import io.github.piotr_janczukowicz.util.MapUtils;
import io.github.piotr_janczukowicz.util.StringUtils;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonPointer;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns a webhook delivery (the value of the event header and the raw body) into the record of its family.
 *
 * <p>The event header picks the family and, in a family with a selector, the text at the selector's pointer picks the
 * record. An unknown event decodes to the vendor's unknown event, and an unknown or missing selector value to the
 * family's unknown record; both carry the body as a map. So does a known record whose body does not fit it: the
 * fallback is logged at {@code WARN} (event, selector and its value, the failing property and why, never the body) and
 * {@link DecodedDelivery#fallbackReason()} reports it. Only a body that is empty, larger than the limit, not a JSON
 * object or over a JSON limit (such as the nesting depth) throws the vendor's decode exception. The header is compared
 * exactly.
 *
 * <p>It is thread-safe.
 *
 * @param <E> the root type of the vendor's events
 */
public final class WebhookDecoding<E> {

    /** The largest body this library accepts: 25 MiB. */
    public static final int MAX_BODY_BYTES = 25 * 1024 * 1024;

    private static final int MAX_REASON_LENGTH = 300;
    private static final String MISSING_PROPERTY = "Missing required creator property";
    private static final String DUPLICATE_KEY = "Duplicate";

    private final JsonMapper mapper;
    private final Map<String, WebhookFamily<E>> families;
    private final WebhookVendor<E> vendor;
    private final int maxBodyBytes;

    /**
     * Creates the decoding.
     *
     * @param mapper the vendor's mapper
     * @param families the family of each event header value; the map is copied
     * @param vendor what differs between vendors
     * @param maxBodyBytes the largest body to accept, positive
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code maxBodyBytes} is not positive
     */
    public WebhookDecoding(
            final JsonMapper mapper,
            final Map<String, WebhookFamily<E>> families,
            final WebhookVendor<E> vendor,
            final int maxBodyBytes) {
        this.mapper = requireNonNull(mapper, "mapper");
        this.families = MapUtils.copyOf(families, "families");
        this.vendor = requireNonNull(vendor, "vendor");
        this.maxBodyBytes = requirePositive(maxBodyBytes, "maxBodyBytes");
    }

    /**
     * Decodes one delivery.
     *
     * @param eventName the value of the event header, or {@code null}
     * @param body the raw request body
     * @return the typed event, its body as a map and why a known record fell back
     * @throws NullPointerException if {@code body} is {@code null}
     * @throws RuntimeException the vendor's decode exception when the body is empty, too large, not a JSON object, or
     *     over a JSON limit
     */
    public DecodedDelivery<E> decode(final @Nullable String eventName, final byte[] body) {
        final JsonNode root = parse(eventName, body);
        final DecodedDelivery<E> decoded = new DecodedDelivery<>(mapper, root, eventName);
        final WebhookFamily<E> family = eventName == null ? null : families.get(eventName);
        if (family == null) {
            return decoded.with(vendor.unknownEvent().apply(eventName, decoded.payload()), null);
        }
        final Class<? extends E> single = family.singleRecord();
        if (single != null) {
            return read(single, family, root, eventName, null, decoded);
        }
        final String value = textAt(root, requireNonNull(family.selector(), "selector"));
        final Class<? extends E> type = family.recordOf(value);
        if (type != null) {
            return read(type, family, root, eventName, value, decoded);
        }
        return decoded.with(family.unknown(eventName, value, decoded.payload(), vendor.unknownEvent()), null);
    }

    /**
     * Refuses a body above the limit, before anything else reads it.
     *
     * @param eventName the value of the event header, or {@code null}
     * @param body the raw request body
     * @throws NullPointerException if {@code body} is {@code null}
     * @throws RuntimeException the vendor's decode exception when the body is larger than the limit
     */
    void checkSize(final @Nullable String eventName, final byte[] body) {
        requireNonNull(body, "body");
        if (body.length > maxBodyBytes) {
            throw tooLarge(eventName, null);
        }
    }

    /**
     * Reads a body from {@code body} to its end, and stops at the first byte above the limit.
     *
     * @param eventName the value of the event header, or {@code null}
     * @param body the raw request body; not closed
     * @return the bytes of the body
     * @throws NullPointerException if {@code body} is {@code null}
     * @throws IOException if reading fails
     * @throws RuntimeException the vendor's decode exception when the body is larger than the limit
     */
    byte[] readBody(final @Nullable String eventName, final InputStream body) throws IOException {
        requireNonNull(body, "body");
        try {
            return IoUtils.readAllBounded(body, maxBodyBytes);
        } catch (final BoundedReadLimitException tooLong) {
            throw tooLarge(eventName, tooLong);
        }
    }

    private RuntimeException tooLarge(final @Nullable String eventName, final @Nullable Throwable cause) {
        return vendor.failure().of(eventName, "the body is larger than " + maxBodyBytes + " bytes", cause);
    }

    private static @Nullable String textAt(final JsonNode root, final JsonPointer pointer) {
        final JsonNode value = root.at(pointer);
        return value.isString() ? value.asString() : null;
    }

    private JsonNode parse(final @Nullable String eventName, final byte[] body) {
        checkSize(eventName, body);
        if (body.length == 0) {
            throw vendor.failure().of(eventName, "the body is empty", null);
        }
        final JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JacksonException e) {
            throw vendor.failure().of(eventName, notJson(e), null);
        }
        if (!root.isObject()) {
            throw vendor.failure().of(eventName, "the body is not a JSON object", null);
        }
        return root;
    }

    private DecodedDelivery<E> read(
            final Class<? extends E> type,
            final WebhookFamily<E> family,
            final JsonNode root,
            final @Nullable String eventName,
            final @Nullable String value,
            final DecodedDelivery<E> decoded) {
        try {
            return decoded.with(mapper.treeToValue(root, type), null);
        } catch (JacksonException e) {
            final String reason = reasonOf(e);
            vendor.log()
                    .atWarn()
                    .setMessage("Webhook '{}'{} does not fit its record, kept as unknown: {}")
                    .addArgument(DecodeMessage.eventName(eventName))
                    .addArgument(selection(family, value))
                    .addArgument(reason)
                    .log();
            return decoded.with(family.unknown(eventName, value, decoded.payload(), vendor.unknownEvent()), reason);
        }
    }

    private static String selection(final WebhookFamily<?> family, final @Nullable String value) {
        final JsonPointer selector = family.selector();
        return selector == null ? "" : " (" + selector + " '" + DecodeMessage.eventName(value) + "')";
    }

    private static String notJson(final JacksonException failure) {
        if (failure instanceof StreamConstraintsException) {
            return "the body is over a JSON limit (nesting depth, string length or number length)";
        }
        final String what = String.valueOf(failure.getOriginalMessage()).startsWith(DUPLICATE_KEY)
                ? "the body repeats a key"
                : "the body is not JSON";
        final TokenStreamLocation location = failure.getLocation();
        final long offset = location == null ? -1 : location.getByteOffset();
        return offset < 0 ? what : what + " (at byte " + offset + ")";
    }

    /**
     * Why the body does not fit: the failing property and what is wrong, on one short line. The reason never carries a
     * value of the body: a value of the wrong type is described by the type that was expected, and a failure that is
     * not about a type (a number out of range, say) by a fixed phrase, because Jackson puts the value in its message.
     */
    private static String reasonOf(final JacksonException failure) {
        return StringUtils.printable(whatOf(failure) + " at " + pathOf(failure), MAX_REASON_LENGTH);
    }

    private static String whatOf(final JacksonException failure) {
        if (failure instanceof MismatchedInputException mismatch) {
            return isMissingProperty(mismatch)
                    ? String.valueOf(mismatch.getOriginalMessage())
                    : "a value has the wrong type, expected " + expected(mismatch);
        }
        return "a value cannot be read";
    }

    /** The property names and list indexes down to the failure, without the class names Jackson adds. */
    private static String pathOf(final JacksonException failure) {
        final StringBuilder path = new StringBuilder();
        for (final JacksonException.Reference step : failure.getPath()) {
            if (step.getIndex() >= 0) {
                path.append('[').append(step.getIndex()).append(']');
            } else {
                path.append(path.isEmpty() ? "" : ".").append(step.getPropertyName());
            }
        }
        return path.isEmpty() ? "the body" : path.toString();
    }

    private static boolean isMissingProperty(final MismatchedInputException failure) {
        return String.valueOf(failure.getOriginalMessage()).startsWith(MISSING_PROPERTY);
    }

    private static String expected(final MismatchedInputException failure) {
        final Class<?> target = failure.getTargetType();
        return target == null ? "another type" : target.getSimpleName();
    }
}
