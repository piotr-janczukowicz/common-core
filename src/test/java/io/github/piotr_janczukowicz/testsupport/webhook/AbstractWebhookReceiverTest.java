package io.github.piotr_janczukowicz.testsupport.webhook;

import static io.github.piotr_janczukowicz.testsupport.webhook.WebhookBodies.bytes;
import static io.github.piotr_janczukowicz.testsupport.webhook.WebhookBodies.keys;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * What every webhook receiver does: it decodes a delivery that one of its verifiers accepts, refuses another one
 * without reading its body, and checks the size of the body first. A subclass gives the receiver and a signed delivery.
 *
 * @param <R> the receiver type
 * @param <V> the type of the verifiers the receiver is built of
 */
@UnitTest
public abstract class AbstractWebhookReceiverTest<R, V> {

    /**
     * Creates a receiver.
     *
     * @param verifiers the verifiers; an empty list is passed on, for a call the receiver refuses
     * @return the receiver
     */
    protected abstract R receiver(List<V> verifiers);

    /**
     * Returns a verifier that accepts the deliveries of {@link #signed}.
     *
     * @return the verifier, whose signature covers the body
     */
    protected abstract V verifier();

    /**
     * Returns a verifier of another secret, which refuses those deliveries.
     *
     * @return the verifier
     */
    protected abstract V otherVerifier();

    /**
     * Returns the headers of a signed delivery of {@link #eventName()} and {@link #deliveryId()}.
     *
     * @param body the body that is signed
     * @return the headers, with the event, the id and the signature
     */
    protected abstract Map<String, String> signed(byte[] body);

    /**
     * Receives an event with the arguments as they are.
     *
     * @param receiver the receiver
     * @param header the header lookup, or {@code null} for a call the receiver refuses
     * @param body the body, or {@code null} for a call the receiver refuses
     * @return the event
     */
    protected abstract Object receive(
            R receiver, @Nullable Function<String, @Nullable String> header, byte @Nullable [] body);

    /**
     * Receives a delivery.
     *
     * @param receiver the receiver
     * @param header the header lookup
     * @param body the body
     * @return the components of the delivery
     */
    protected abstract WebhookDeliveryView receiveDelivery(
            R receiver, Function<String, @Nullable String> header, byte[] body);

    /**
     * Returns the body of an event of {@link #eventType()}.
     *
     * @return a JSON object with at least one property
     */
    protected abstract byte[] body();

    /**
     * Returns the event header that picks {@link #eventType()}.
     *
     * @return the value of the header
     */
    protected abstract String eventName();

    /**
     * Returns the id of the deliveries of {@link #signed}.
     *
     * @return the id
     */
    protected abstract String deliveryId();

    /**
     * Returns the record {@link #body()} decodes to.
     *
     * @return the type of the event
     */
    protected abstract Class<?> eventType();

    /**
     * Returns the exception of a delivery that no verifier accepts.
     *
     * @return the type of the exception
     */
    protected abstract Class<? extends RuntimeException> authenticationException();

    /**
     * Returns the exception of a body that cannot be decoded.
     *
     * @return the type of the exception
     */
    protected abstract Class<? extends RuntimeException> decodeException();

    /**
     * Returns the size of the largest body the receiver reads.
     *
     * @return the number of bytes
     */
    protected abstract int maxBodyBytes();

    @Test
    protected final void receive_shouldDecode_whenTheSignatureMatches() {
        final R receiver = verified();
        final Map<String, String> headers = signed(body());

        final Object event = receive(receiver, headers::get, body());

        assertThat(event).isInstanceOf(eventType());
    }

    @Test
    protected final void receiveDelivery_shouldKeepTheEventNameTheIdAndTheBody_whenTheSignatureMatches() {
        final R receiver = verified();
        final Map<String, String> headers = signed(body());

        final WebhookDeliveryView delivery = receiveDelivery(receiver, headers::get, body());

        assertSoftly(softly -> {
            softly.assertThat(delivery.eventName()).isEqualTo(eventName());
            softly.assertThat(delivery.deliveryId()).isEqualTo(deliveryId());
            softly.assertThat(delivery.event()).isInstanceOf(eventType());
            softly.assertThat(delivery.payload().keySet()).isNotEmpty().hasSameElementsAs(keys(body()));
            softly.assertThat(delivery.fallbackReason()).isNull();
        });
    }

    @Test
    protected final void receive_shouldAcceptAnyVerifier_whenSeveralAreGiven() {
        final R rotating = receiver(List.of(otherVerifier(), verifier()));
        final Map<String, String> headers = signed(body());

        final Object event = receive(rotating, headers::get, body());

        assertThat(event).isInstanceOf(eventType());
    }

    @Test
    protected final void receive_shouldNotReadTheBody_whenNoVerifierAccepts() {
        final R other = receiver(List.of(otherVerifier()));
        final byte[] notJson = bytes("not json");
        final Map<String, String> headers = signed(notJson);

        final Throwable thrown = catchThrowable(() -> receive(other, headers::get, notJson));

        assertThat(thrown).isInstanceOf(authenticationException());
    }

    @Test
    protected final void receiveDelivery_shouldRefuse_whenTheBodyWasChangedAfterItWasSigned() {
        final R receiver = verified();
        final Map<String, String> headers = signed(body());
        final byte[] changed = bytes("{\"changed\":true}");

        final Throwable thrown = catchThrowable(() -> receiveDelivery(receiver, headers::get, changed));

        assertThat(thrown).isInstanceOf(authenticationException());
    }

    @Test
    protected final void receive_shouldRefuseBeforeAnyCheck_whenTheBodyIsLargerThanTheLimit() {
        final R receiver = verified();
        final byte[] body = new byte[maxBodyBytes() + 1];
        final Map<String, String> headers = Map.of();

        final Throwable thrown = catchThrowable(() -> receive(receiver, headers::get, body));

        assertThat(thrown).isInstanceOf(decodeException()).hasMessageContaining("larger than");
    }

    @Test
    protected final void of_shouldRefuse_whenNoVerifierIsGiven() {
        final List<V> none = List.of();

        final Throwable thrown = catchThrowable(() -> receiver(none));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("verifiers");
    }

    @Test
    protected final void receive_shouldRefuseNull_whenTheHeaderLookupIsNull() {
        final R receiver = verified();

        final Throwable thrown = catchThrowable(() -> receive(receiver, null, body()));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("header must not be null");
    }

    @Test
    protected final void receive_shouldRefuseNull_whenTheBodyIsNull() {
        final R receiver = verified();
        final Map<String, String> headers = Map.of();

        final Throwable thrown = catchThrowable(() -> receive(receiver, headers::get, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("body must not be null");
    }

    private R verified() {
        return receiver(List.of(verifier()));
    }
}
