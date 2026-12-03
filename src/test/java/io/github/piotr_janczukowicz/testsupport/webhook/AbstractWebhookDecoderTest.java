package io.github.piotr_janczukowicz.testsupport.webhook;

import static io.github.piotr_janczukowicz.testsupport.webhook.WebhookBodies.bytes;
import static io.github.piotr_janczukowicz.testsupport.webhook.WebhookBodies.keys;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * What every webhook decoder does: it picks the record by the event header and the selector of the family, keeps what
 * it does not know or cannot fit as an unknown event, and refuses a body that is no JSON object or too large. A
 * subclass gives the decoder, one event without a selector and one family with a selector.
 */
@UnitTest
public abstract class AbstractWebhookDecoderTest {

    private static final String NEW_SELECTOR_VALUE = "no_such_value";

    /**
     * Decodes a delivery with the arguments as they are.
     *
     * @param eventHeader the value of the event header, or {@code null} when it is missing
     * @param body the body, or {@code null} for a call the decoder refuses
     * @return the event
     */
    protected abstract Object decode(@Nullable String eventHeader, byte @Nullable [] body);

    /**
     * Decodes a delivery without an id.
     *
     * @param eventHeader the value of the event header
     * @param body the body
     * @return the components of the delivery
     */
    protected abstract WebhookDeliveryView decodeDelivery(String eventHeader, byte[] body);

    /**
     * Returns the event header of a family with one record.
     *
     * @return the value of the header
     */
    protected abstract String knownEvent();

    /**
     * Returns a body of {@link #knownEvent()}.
     *
     * @return a body that fits the record
     */
    protected abstract byte[] knownBody();

    /**
     * Returns the record of {@link #knownEvent()}.
     *
     * @return the type of the event
     */
    protected abstract Class<?> knownType();

    /**
     * Returns the event header of a family with a selector.
     *
     * @return the value of the header
     */
    protected abstract String selectedEvent();

    /**
     * Returns a selector value of {@link #selectedEvent()}.
     *
     * @return the value that picks {@link #selectedType()}
     */
    protected abstract String selectorValue();

    /**
     * Returns a body of {@link #selectedEvent()}.
     *
     * @param selectorValue the value of the selector
     * @return a body that fits {@link #selectedType()}, with that selector value
     */
    protected abstract byte[] selectedBody(String selectorValue);

    /**
     * Returns the record of {@link #selectorValue()}.
     *
     * @return the type of the event
     */
    protected abstract Class<?> selectedType();

    /**
     * Creates the unknown event of the family of {@link #selectedEvent()}.
     *
     * @param selectorValue the value of the selector
     * @param payload the body as a map
     * @return the event
     */
    protected abstract Object familyUnknown(String selectorValue, Map<String, Object> payload);

    /**
     * Returns a body of {@link #knownEvent()} that does not fit its record.
     *
     * @return a JSON object
     */
    protected abstract byte[] unfitBody();

    /**
     * Returns why {@link #unfitBody()} does not fit.
     *
     * @return the whole reason
     */
    protected abstract String unfitReason();

    /**
     * Creates the unknown event of the vendor.
     *
     * @param eventHeader the value of the event header, or {@code null} when it is missing
     * @param payload the body as a map
     * @return the event
     */
    protected abstract Object unknown(@Nullable String eventHeader, Map<String, Object> payload);

    /**
     * Returns the exception of a body that cannot be decoded.
     *
     * @return the type of the exception
     */
    protected abstract Class<? extends RuntimeException> decodeException();

    /**
     * Returns the size of the largest body the decoder reads.
     *
     * @return the number of bytes
     */
    protected abstract int maxBodyBytes();

    @Test
    protected final void decode_shouldReadTheRecordOfTheHeader_whenTheFamilyHasOneRecord() {
        final byte[] body = knownBody();

        final Object event = decode(knownEvent(), body);

        assertThat(event).isInstanceOf(knownType());
    }

    @Test
    protected final void decode_shouldReadTheRecordOfTheSelector_whenTheFamilyHasASelector() {
        final byte[] body = selectedBody(selectorValue());

        final Object event = decode(selectedEvent(), body);

        assertThat(event).isInstanceOf(selectedType());
    }

    @Test
    protected final void decodeDelivery_shouldGiveTheFamilysUnknownEvent_whenTheSelectorValueIsNew() {
        final byte[] body = selectedBody(NEW_SELECTOR_VALUE);

        final WebhookDeliveryView delivery = decodeDelivery(selectedEvent(), body);

        assertSoftly(softly -> {
            softly.assertThat(delivery.payload().keySet()).hasSameElementsAs(keys(body));
            softly.assertThat(delivery.event()).isEqualTo(familyUnknown(NEW_SELECTOR_VALUE, delivery.payload()));
        });
    }

    @Test
    protected final void decode_shouldGiveTheUnknownEvent_whenTheHeaderIsUnknownOrMissing() {
        final byte[] body = bytes("{\"a\":1}");

        final Object unknown = decode("no_such_event", body);
        final Object missing = decode(null, body);

        assertSoftly(softly -> {
            softly.assertThat(unknown).isEqualTo(unknown("no_such_event", Map.of("a", 1)));
            softly.assertThat(missing).isEqualTo(unknown(null, Map.of("a", 1)));
        });
    }

    @Test
    protected final void decodeDelivery_shouldKeepTheBodyAndTheReason_whenAKnownRecordDoesNotFit() {
        final byte[] body = unfitBody();

        final WebhookDeliveryView delivery = decodeDelivery(knownEvent(), body);

        assertSoftly(softly -> {
            softly.assertThat(delivery.eventName()).isEqualTo(knownEvent());
            softly.assertThat(delivery.deliveryId()).isNull();
            softly.assertThat(delivery.payload().keySet()).hasSameElementsAs(keys(body));
            softly.assertThat(delivery.event()).isEqualTo(unknown(knownEvent(), delivery.payload()));
            softly.assertThat(delivery.fallbackReason()).isEqualTo(unfitReason());
        });
    }

    @Test
    protected final void decode_shouldRefuse_whenTheBodyIsNotAJsonObject() {
        final byte[] body = bytes("[1]");

        final Throwable thrown = catchThrowable(() -> decode(knownEvent(), body));

        assertThat(thrown).isInstanceOf(decodeException()).hasMessageContaining("'" + knownEvent() + "'");
    }

    @Test
    protected final void decode_shouldRefuse_whenTheBodyIsLargerThanTheLimit() {
        final byte[] body = new byte[maxBodyBytes() + 1];

        final Throwable thrown = catchThrowable(() -> decode(knownEvent(), body));

        assertThat(thrown).isInstanceOf(decodeException()).hasMessageContaining("larger than");
    }

    @Test
    protected final void decode_shouldRefuseNull_whenTheBodyIsNull() {
        final Throwable thrown = catchThrowable(() -> decode(knownEvent(), null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("body must not be null");
    }
}
