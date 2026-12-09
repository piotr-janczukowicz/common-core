package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonEmpty;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.ListUtils;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Receives a webhook delivery for one vendor: refuses a body above the decoding's limit before anything else, asks the
 * verifiers in the order given until one accepts, then decodes the body. A body that no verifier accepts is never
 * parsed.
 *
 * <p>A verifier that throws a {@link RuntimeException} counts as a refusal, and the next one is asked; an {@link Error}
 * is passed on. When every verifier refuses, one {@code DEBUG} line on the vendor's log names each verifier's class and
 * verdict, in list order, and the body length; a verifier that threw shows only the class of its exception. Nothing is
 * logged when a verifier accepts. Then the vendor's refusal exception is thrown.
 *
 * <p>The event header and the delivery id are not authenticated by every scheme: the engine passes them on as sent and
 * keeps no record of the deliveries it has seen.
 *
 * <p>It is thread-safe.
 *
 * @param <V> the vendor's verifier type
 * @param <E> the root type of the vendor's events
 */
public final class WebhookReceiving<V, E> {

    private static final String PARAM_HEADER = "header";

    private final WebhookDecoding<E> decoding;
    private final String eventHeader;
    private final List<String> deliveryIdHeaders;
    private final List<V> verifiers;
    private final Check<V> check;
    private final Supplier<? extends RuntimeException> refusal;
    private final Logger log;

    /**
     * Creates the engine.
     *
     * @param decoding the vendor's decoding, which also holds the body limit
     * @param eventHeader the name of the header that names the event
     * @param deliveryIdHeaders the names of the headers that carry the delivery id, the preferred one first; the list
     *     is copied
     * @param verifiers the verifiers, at least one, in the order they are asked; the list is copied
     * @param check the verdict of one verifier
     * @param refusal the exception thrown when every verifier refuses
     * @param log the vendor's receiver log
     * @throws NullPointerException if an argument, a verifier or a header name is {@code null}
     * @throws IllegalArgumentException if {@code verifiers} is empty
     */
    public WebhookReceiving(
            final WebhookDecoding<E> decoding,
            final String eventHeader,
            final List<String> deliveryIdHeaders,
            final List<? extends V> verifiers,
            final Check<V> check,
            final Supplier<? extends RuntimeException> refusal,
            final Logger log) {
        this.decoding = requireNonNull(decoding, "decoding");
        this.eventHeader = requireNonNull(eventHeader, "eventHeader");
        this.deliveryIdHeaders = ListUtils.copyOf(deliveryIdHeaders, "deliveryIdHeaders");
        this.verifiers = List.copyOf(requireNonEmpty(verifiers, "verifiers"));
        this.check = requireNonNull(check, "check");
        this.refusal = requireNonNull(refusal, "refusal");
        this.log = requireNonNull(log, "log");
    }

    /**
     * Verifies and decodes one delivery.
     *
     * @param header the value of a request header by its name, or {@code null} when absent
     * @param body the raw request body, exactly as received
     * @return the decoded delivery with the value of the event header
     * @throws NullPointerException if an argument is {@code null}
     * @throws RuntimeException the vendor's decode exception when the body is above the limit (before any verifier is
     *     asked) or cannot be decoded, and the vendor's refusal exception when no verifier accepts
     */
    public DecodedDelivery<E> receive(final Function<String, @Nullable String> header, final byte[] body) {
        requireNonNull(header, PARAM_HEADER);
        requireNonNull(body, "body");
        final String eventName = header.apply(eventHeader);
        decoding.checkSize(eventName, body);
        final boolean describe = log.isDebugEnabled();
        final List<String> refusals = new ArrayList<>();
        for (final V verifier : verifiers) {
            final Verdict verdict;
            try {
                verdict = check.verdict(verifier, header, body);
            } catch (RuntimeException failure) {
                if (describe) {
                    refusals.add(verifier.getClass().getSimpleName() + " threw "
                            + failure.getClass().getSimpleName());
                }
                continue;
            }
            if (verdict == Verdict.VALID) {
                return decoding.decode(eventName, body);
            }
            if (describe) {
                refusals.add(verifier.getClass().getSimpleName() + " " + verdict);
            }
        }
        if (describe) {
            log.atDebug()
                    .setMessage("Webhook delivery refused by every verifier, body of {} bytes: {}")
                    .addArgument(body.length)
                    .addArgument(() -> String.join(", ", refusals))
                    .log();
        }
        throw refusal.get();
    }

    /**
     * Reads one delivery from {@code body}, then verifies and decodes it as {@link #receive(Function, byte[])} does.
     * The read stops at the first byte above the decoding's limit, so a sender cannot make it hold more than the limit
     * in memory.
     *
     * @param header the value of a request header by its name, or {@code null} when absent
     * @param body the raw request body, exactly as received; read to its end and not closed
     * @return the decoded delivery with the value of the event header
     * @throws NullPointerException if an argument is {@code null}
     * @throws IOException if reading the body fails
     * @throws RuntimeException the vendor's decode exception when the body is above the limit (before any verifier is
     *     asked) or cannot be decoded, and the vendor's refusal exception when no verifier accepts
     */
    public DecodedDelivery<E> receive(final Function<String, @Nullable String> header, final InputStream body)
            throws IOException {
        requireNonNull(header, PARAM_HEADER);
        requireNonNull(body, "body");
        return receive(header, decoding.readBody(header.apply(eventHeader), body));
    }

    /**
     * The delivery id: the value of the first delivery-id header that is present.
     *
     * @param header the value of a request header by its name, or {@code null} when absent
     * @return the id, or {@code null} when no such header is present
     * @throws NullPointerException if {@code header} is {@code null}
     */
    public @Nullable String deliveryId(final Function<String, @Nullable String> header) {
        requireNonNull(header, PARAM_HEADER);
        for (final String name : deliveryIdHeaders) {
            final String id = header.apply(name);
            if (id != null) {
                return id;
            }
        }
        return null;
    }

    /**
     * Checks one delivery with one verifier, without logging.
     *
     * @param <V> the vendor's verifier type
     */
    @FunctionalInterface
    public interface Check<V> {

        /**
         * The verdict of {@code verifier} on the delivery.
         *
         * @param verifier the verifier
         * @param header the value of a request header by its name, or {@code null} when absent
         * @param body the raw request body
         * @return {@link Verdict#VALID}, or why the delivery is refused
         */
        Verdict verdict(V verifier, Function<String, @Nullable String> header, byte[] body);
    }
}
