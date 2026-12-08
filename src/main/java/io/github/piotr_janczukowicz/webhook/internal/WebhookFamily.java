package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.MapUtils;
import java.util.Map;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonPointer;

/**
 * How one family of webhook events is decoded: a family has one record, or a selector, the text at a pointer of the
 * body, whose value picks the record and a way to build the record of an unknown or missing value.
 *
 * @param <E> the root type of the vendor's events
 */
public final class WebhookFamily<E> {

    private final @Nullable Class<? extends E> single;
    private final @Nullable JsonPointer selector;
    private final Map<String, Class<? extends E>> records;
    private final @Nullable BiFunction<@Nullable String, Map<String, Object>, E> unknown;

    private WebhookFamily(
            final @Nullable Class<? extends E> single,
            final @Nullable JsonPointer selector,
            final Map<String, Class<? extends E>> records,
            final @Nullable BiFunction<@Nullable String, Map<String, Object>, E> unknown) {
        this.single = single;
        this.selector = selector;
        this.records = records;
        this.unknown = unknown;
    }

    /**
     * A family of one record.
     *
     * @param type the record
     * @param <E> the root type of the vendor's events
     * @return the family
     * @throws NullPointerException if {@code type} is {@code null}
     */
    public static <E> WebhookFamily<E> single(final Class<? extends E> type) {
        return new WebhookFamily<>(requireNonNull(type, "type"), null, Map.of(), null);
    }

    /**
     * A family whose record the value of a selector picks.
     *
     * @param selector the pointer of the selector in the body, such as {@code /action}
     * @param records the record of each known selector value; the map is copied
     * @param unknown builds the record of a selector value that is not in {@code records}, or is missing, from the
     *     value and the body
     * @param <E> the root type of the vendor's events
     * @return the family
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <E> WebhookFamily<E> selected(
            final JsonPointer selector,
            final Map<String, Class<? extends E>> records,
            final BiFunction<@Nullable String, Map<String, Object>, E> unknown) {
        return new WebhookFamily<>(
                null,
                requireNonNull(selector, "selector"),
                MapUtils.copyOf(records, "records"),
                requireNonNull(unknown, "unknown"));
    }

    /**
     * The one record of a family without a selector.
     *
     * @return the record, or {@code null} for a family with a selector
     */
    @Nullable Class<? extends E> singleRecord() {
        return single;
    }

    /**
     * The pointer of the selector.
     *
     * @return the pointer, or {@code null} for a family of one record
     */
    @Nullable JsonPointer selector() {
        return selector;
    }

    /**
     * The record of a selector value.
     *
     * @param value the selector value, or {@code null} when the body has none
     * @return the record, or {@code null} when the value is unknown or missing
     */
    @Nullable Class<? extends E> recordOf(final @Nullable String value) {
        return value == null ? null : records.get(value);
    }

    /**
     * The event of a delivery that has no record of its own: the unknown record of a family with a selector, else the
     * vendor's unknown event.
     *
     * @param eventName the value of the event header
     * @param value the selector value, or {@code null}
     * @param payload the body as a map
     * @param unknownEvent builds the vendor's unknown event from the event header and the body
     * @return the unknown event of this family
     */
    E unknown(
            final @Nullable String eventName,
            final @Nullable String value,
            final Map<String, Object> payload,
            final BiFunction<@Nullable String, Map<String, Object>, E> unknownEvent) {
        return unknown == null ? unknownEvent.apply(eventName, payload) : unknown.apply(value, payload);
    }
}
