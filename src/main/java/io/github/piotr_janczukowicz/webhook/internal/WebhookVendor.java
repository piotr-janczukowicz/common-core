package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Map;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * What differs between the vendors of {@link WebhookDecoding}: the unknown event, the decode exception, the log and the
 * word of the selector.
 *
 * @param unknownEvent builds the unknown event from the event header and the body
 * @param failure builds the decode exception
 * @param log the logger of the vendor's decoder
 * @param selectorWord how the log names the selector value, such as {@code action}
 * @param <E> the root type of the vendor's events
 */
public record WebhookVendor<E>(
        BiFunction<@Nullable String, Map<String, Object>, E> unknownEvent,
        DecodeFailure failure,
        Logger log,
        String selectorWord) {

    public WebhookVendor {
        requireNonNull(unknownEvent, "unknownEvent");
        requireNonNull(failure, "failure");
        requireNonNull(log, "log");
        requireNonNull(selectorWord, "selectorWord");
    }
}
