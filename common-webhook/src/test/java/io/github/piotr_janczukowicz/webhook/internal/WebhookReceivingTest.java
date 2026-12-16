package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Event;
import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Ping;
import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Unknown;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import nl.altindag.log.LogCaptor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class WebhookReceivingTest {

    private static final Logger LOG = LoggerFactory.getLogger(WebhookReceivingTest.class);
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final WebhookVendor<Event> VENDOR = new WebhookVendor<>(Unknown::new, Failed::new, LOG);
    private static final WebhookDecoding<Event> DECODING =
            new WebhookDecoding<>(MAPPER, Map.of("ping", WebhookFamily.single(Ping.class)), VENDOR, 64);
    private static final byte[] PING = bytes("{\"zen\":\"z\"}");

    interface Key {
        String name();
    }

    record First(String name) implements Key {}

    record Second(String name) implements Key {}

    static final class Failed extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;

        Failed(final @Nullable String eventName, final String reason, final @Nullable Throwable cause) {
            super(eventName + ": " + reason, cause);
        }
    }

    static final class Refused extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;
    }

    private static byte[] bytes(final String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static Verdict verdict(final Key key, final Function<String, @Nullable String> header, final byte[] body) {
        if ("boom".equals(key.name())) {
            throw new IllegalStateException("secret-marker");
        }
        if ("error".equals(key.name())) {
            throw new StackOverflowError();
        }
        final String sent = header.apply("X-Key");
        if (sent == null) {
            return Verdict.MISSING_HEADER;
        }
        return sent.equals(key.name()) ? Verdict.VALID : Verdict.NO_MATCH;
    }

    private static WebhookReceiving<Key, Event> receiving(final Key... keys) {
        return receiving(WebhookReceivingTest::verdict, keys);
    }

    private static WebhookReceiving<Key, Event> receiving(final WebhookReceiving.Check<Key> check, final Key... keys) {
        return new WebhookReceiving<>(
                DECODING, "X-Event", List.of("X-Id", "X-Fallback-Id"), List.of(keys), check, Refused::new, LOG);
    }

    private static Function<String, @Nullable String> headers(final String... pairs) {
        final Map<String, String> map = new java.util.HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map::get;
    }

    @Test
    void receive_shouldDecodeTheBody_whenTheVerifierAccepts() {
        final var receiving = receiving(new First("a"));

        final DecodedDelivery<Event> decoded = receiving.receive(headers("X-Event", "ping", "X-Key", "a"), PING);

        assertThat(decoded.event()).isEqualTo(new Ping("z", null));
    }

    @Test
    void receive_shouldKeepTheEventName_whenTheVerifierAccepts() {
        final var receiving = receiving(new First("a"));

        final DecodedDelivery<Event> decoded = receiving.receive(headers("X-Event", "ping", "X-Key", "a"), PING);
        final DecodedDelivery<Event> unnamed = receiving.receive(headers("X-Key", "a"), PING);

        assertSoftly(softly -> {
            softly.assertThat(decoded.eventName()).isEqualTo("ping");
            softly.assertThat(unnamed.eventName()).isNull();
        });
    }

    @Test
    void receive_shouldAskTheNextVerifier_whenOneThrows() {
        final var receiving = receiving(new First("boom"), new Second("a"));

        final DecodedDelivery<Event> decoded = receiving.receive(headers("X-Event", "ping", "X-Key", "a"), PING);

        assertThat(decoded.event()).isEqualTo(new Ping("z", null));
    }

    @Test
    void receive_shouldThrowTheRefusal_whenEveryVerifierRefusesOrThrows() {
        final var receiving = receiving(new First("boom"), new Second("a"));

        final Function<String, @Nullable String> header = headers("X-Key", "b");

        final Throwable thrown = catchThrowable(() -> receiving.receive(header, PING));

        assertThat(thrown).isInstanceOf(Refused.class);
    }

    @Test
    void receive_shouldPassAnErrorOn_whenAVerifierThrowsOne() {
        final var receiving = receiving(new First("error"), new Second("a"));
        final Function<String, @Nullable String> header = headers("X-Key", "a");

        assertThatThrownBy(() -> receiving.receive(header, PING)).isInstanceOf(StackOverflowError.class);
    }

    @Test
    void receive_shouldAskNoFurtherVerifier_whenOneAccepts() {
        final List<String> asked = new ArrayList<>();
        final var receiving = receiving(
                (key, header, body) -> {
                    asked.add(key.name());
                    return verdict(key, header, body);
                },
                new First("a"),
                new Second("a"));

        receiving.receive(headers("X-Key", "a"), PING);

        assertThat(asked).containsExactly("a");
    }

    @Test
    void receive_shouldAskTheVerifiersInOrder_whenEveryOneRefuses() {
        final List<Key> asked = new ArrayList<>();
        final var receiving = receiving(
                (key, header, body) -> {
                    asked.add(key);
                    return Verdict.NO_MATCH;
                },
                new First("a"),
                new Second("b"));
        final Function<String, @Nullable String> header = headers();

        assertThatThrownBy(() -> receiving.receive(header, PING)).isInstanceOf(Refused.class);

        assertThat(asked).containsExactly(new First("a"), new Second("b"));
    }

    @Test
    void receive_shouldLogOneDebugLineWithEachVerdictAndTheBodyLength_whenEveryVerifierRefuses() {
        final var receiving = receiving(new First("a"), new Second("b"), new First("boom"));
        final Function<String, @Nullable String> header = headers("X-Key", "c");

        try (LogCaptor logs = LogCaptor.forClass(WebhookReceivingTest.class)) {
            logs.setLogLevelToDebug();

            assertThatThrownBy(() -> receiving.receive(header, PING)).isInstanceOf(Refused.class);

            assertThat(logs.getDebugLogs())
                    .containsExactly("Webhook delivery refused by every verifier, body of 11 bytes: "
                            + "First NO_MATCH, Second NO_MATCH, First threw IllegalStateException");
            assertThat(logs.getLogs()).hasSize(1);
        }
    }

    @Test
    void receive_shouldLogNothingAndRefuse_whenDebugIsOff() {
        final var receiving = receiving(new First("boom"), new Second("b"));
        final Function<String, @Nullable String> header = headers("X-Key", "c");

        try (LogCaptor logs = LogCaptor.forClass(WebhookReceivingTest.class)) {
            logs.setLogLevelToInfo();

            assertThatThrownBy(() -> receiving.receive(header, PING)).isInstanceOf(Refused.class);

            assertThat(logs.getLogs()).isEmpty();
        }
    }

    @Test
    void receive_shouldNameOnlyTheExceptionClass_whenAVerifierThrows() {
        final var receiving = receiving(new First("boom"));
        final Function<String, @Nullable String> header = headers();

        try (LogCaptor logs = LogCaptor.forClass(WebhookReceivingTest.class)) {
            logs.setLogLevelToDebug();

            assertThatThrownBy(() -> receiving.receive(header, PING)).isInstanceOf(Refused.class);

            assertThat(logs.getLogs()).singleElement().asString().doesNotContain("secret-marker");
        }
    }

    @Test
    void receive_shouldLogNothing_whenALaterVerifierAccepts() {
        final var receiving = receiving(new First("boom"), new Second("b"), new First("a"));

        try (LogCaptor logs = LogCaptor.forClass(WebhookReceivingTest.class)) {
            logs.setLogLevelToDebug();

            receiving.receive(headers("X-Key", "a"), PING);

            assertThat(logs.getLogs()).isEmpty();
        }
    }

    @Test
    void receive_shouldRefuseBeforeAnyCheck_whenTheBodyIsLargerThanTheLimit() {
        final var receiving = receiving(
                (key, header, body) -> {
                    throw new AssertionError("a verifier must not be asked");
                },
                new First("a"));

        final Function<String, @Nullable String> header = headers("X-Event", "ping");
        final byte[] body = new byte[65];

        final Throwable thrown = catchThrowable(() -> receiving.receive(header, body));

        assertThat(thrown).isInstanceOf(Failed.class).hasMessageContaining("larger than 64 bytes");
    }

    @Test
    void receive_shouldDecodeTheBody_whenItIsReadFromAStream() throws IOException {
        final var receiving = receiving(new First("a"));
        final InputStream body = new ByteArrayInputStream(PING);

        final DecodedDelivery<Event> decoded = receiving.receive(headers("X-Event", "ping", "X-Key", "a"), body);

        assertThat(decoded.event()).isInstanceOf(Ping.class);
    }

    @Test
    void receive_shouldStopReadingAndRefuse_whenTheStreamIsLargerThanTheLimit() {
        final var receiving = receiving(
                (key, header, body) -> {
                    throw new AssertionError("a verifier must not be asked");
                },
                new First("a"));
        final Function<String, @Nullable String> header = headers("X-Event", "ping");
        final ByteArrayInputStream body = new ByteArrayInputStream(new byte[1000]);

        final Throwable thrown = catchThrowable(() -> receiving.receive(header, body));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(Failed.class).hasMessageContaining("larger than 64 bytes");
            softly.assertThat(body.available()).isPositive();
        });
    }

    @Test
    void receive_shouldRefuseNull_whenTheStreamIsNull() {
        final var receiving = receiving(new First("a"));
        final Function<String, @Nullable String> header = headers();
        final InputStream body = null;

        final Throwable thrown = catchThrowable(() -> receiving.receive(header, body));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("body must not be null");
    }

    @Test
    void receive_shouldNotParseTheBody_whenEveryVerifierRefuses() {
        final var receiving = receiving(new First("a"));

        final Function<String, @Nullable String> header = headers("X-Key", "b");
        final byte[] body = bytes("not json");

        final Throwable thrown = catchThrowable(() -> receiving.receive(header, body));

        assertThat(thrown).isInstanceOf(Refused.class);
    }

    @Test
    void receive_shouldThrowTheDecodeException_whenTheVerifierAcceptsABodyThatIsNotJson() {
        final var receiving = receiving(new First("a"));

        final Function<String, @Nullable String> header = headers("X-Key", "a");
        final byte[] body = bytes("not json");

        final Throwable thrown = catchThrowable(() -> receiving.receive(header, body));

        assertThat(thrown).isInstanceOf(Failed.class);
    }

    @Test
    void receive_shouldRefuseNull_whenTheHeaderOrTheBodyIsNull() {
        final var receiving = receiving(new First("a"));
        final Function<String, @Nullable String> header = headers();

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> receiving.receive(null, PING)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("header must not be null");
            softly.assertThat(catchThrowable(() -> receiving.receive(header, (byte[]) null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("body must not be null");
        });
    }

    @Test
    void new_shouldRefuse_whenNoVerifierIsGiven() {
        assertThatThrownBy(WebhookReceivingTest::receiving)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("verifiers");
    }

    @Test
    void new_shouldRefuseNull_whenAnArgumentIsNull() {
        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> new WebhookReceiving<Key, Event>(
                            null,
                            "X-Event",
                            List.of("X-Id"),
                            List.of(new First("a")),
                            WebhookReceivingTest::verdict,
                            Refused::new,
                            LOG)))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new WebhookReceiving<>(
                            DECODING,
                            "X-Event",
                            List.of("X-Id"),
                            null,
                            WebhookReceivingTest::verdict,
                            Refused::new,
                            LOG)))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new WebhookReceiving<Key, Event>(
                            DECODING, "X-Event", List.of("X-Id"), List.of(new First("a")), null, Refused::new, LOG)))
                    .isInstanceOf(NullPointerException.class);
        });
    }

    @Test
    void deliveryId_shouldTakeTheFirstHeaderPresent_whenSeveralAreSent() {
        final var receiving = receiving(new First("a"));

        final String both = receiving.deliveryId(headers("X-Id", "one", "X-Fallback-Id", "two"));
        final String fallback = receiving.deliveryId(headers("X-Fallback-Id", "two"));

        assertSoftly(softly -> {
            softly.assertThat(both).isEqualTo("one");
            softly.assertThat(fallback).isEqualTo("two");
        });
    }

    @Test
    void deliveryId_shouldBeNull_whenNoHeaderIsPresent() {
        final var receiving = receiving(new First("a"));

        assertThat(receiving.deliveryId(headers())).isNull();
    }

    @Test
    void deliveryId_shouldRefuseNull_whenTheHeaderLookupIsNull() {
        final var receiving = receiving(new First("a"));

        assertThatCode(() -> receiving.deliveryId(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void receive_shouldNotReadTheDeliveryIdHeaders_whenADeliveryIsDecoded() {
        final var receiving = receiving(new First("a"));
        final List<String> read = new ArrayList<>();

        receiving.receive(
                name -> {
                    read.add(name);
                    return "a";
                },
                PING);

        assertThat(read).isNotEmpty().doesNotContain("X-Id", "X-Fallback-Id");
    }
}
