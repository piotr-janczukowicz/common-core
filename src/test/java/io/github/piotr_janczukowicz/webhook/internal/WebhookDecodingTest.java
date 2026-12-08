package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Event;
import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Opened;
import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Ping;
import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.Unknown;
import io.github.piotr_janczukowicz.test.model.TestWebhookEvents.UnknownAction;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import nl.altindag.log.LogCaptor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JsonPointer;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class WebhookDecodingTest {

    private static final JsonMapper MAPPER = JsonMapper.builder(JsonFactory.builder()
                    .streamReadConstraints(
                            StreamReadConstraints.builder().maxNestingDepth(8).build())
                    .build())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final Map<String, WebhookFamily<Event>> FAMILIES = Map.of(
            "ping",
            WebhookFamily.single(Ping.class),
            "issues",
            WebhookFamily.selected(
                    JsonPointer.compile("/object/kind"), Map.of("opened", Opened.class), UnknownAction::new));
    private static final WebhookVendor<Event> VENDOR =
            new WebhookVendor<>(Unknown::new, Failed::new, LoggerFactory.getLogger(WebhookDecodingTest.class));

    private final WebhookDecoding<Event> decoding = new WebhookDecoding<>(MAPPER, FAMILIES, VENDOR, 64);

    static final class Failed extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;

        Failed(final @Nullable String eventName, final String reason, final @Nullable Throwable cause) {
            super(eventName + ": " + reason, cause);
        }
    }

    private static byte[] bytes(final String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void decode_shouldReadTheOneRecord_whenTheFamilyHasNoSelector() {
        final byte[] body = bytes("{\"zen\":\"z\",\"extra\":1}");

        final DecodedDelivery<Event> decoded = decoding.decode("ping", body);

        assertSoftly(softly -> {
            softly.assertThat(decoded.event()).isEqualTo(new Ping("z", null));
            softly.assertThat(decoded.fallbackReason()).isNull();
            softly.assertThat(decoded.payload()).containsEntry("extra", 1);
        });
    }

    @Test
    void decode_shouldReadTheRecordOfTheSelectorValue_whenTheValueIsKnown() {
        final byte[] body = bytes("{\"object\":{\"kind\":\"opened\"},\"number\":3}");

        final DecodedDelivery<Event> decoded = decoding.decode("issues", body);

        assertThat(decoded.event()).isEqualTo(new Opened(3));
    }

    @Test
    void decode_shouldGiveTheFamilysUnknownRecord_whenTheSelectorValueIsUnknownMissingOrNotText() {
        final byte[] future = bytes("{\"object\":{\"kind\":\"future\"}}");
        final byte[] number = bytes("{\"object\":{\"kind\":7}}");
        final byte[] none = bytes("{\"object\":{}}");

        final Event unknown = decoding.decode("issues", future).event();
        final Event notText = decoding.decode("issues", number).event();
        final Event missing = decoding.decode("issues", none).event();

        assertSoftly(softly -> {
            softly.assertThat(unknown)
                    .isEqualTo(new UnknownAction("future", Map.of("object", Map.of("kind", "future"))));
            softly.assertThat(notText).isEqualTo(new UnknownAction(null, Map.of("object", Map.of("kind", 7))));
            softly.assertThat(missing).isEqualTo(new UnknownAction(null, Map.of("object", Map.of())));
        });
    }

    @Test
    void decode_shouldKeepTheEventName_whenTheDeliveryIsDecoded() {
        final byte[] body = bytes("{\"zen\":\"z\"}");

        final DecodedDelivery<Event> known = decoding.decode("ping", body);
        final DecodedDelivery<Event> unknown = decoding.decode("star", body);
        final DecodedDelivery<Event> unnamed = decoding.decode(null, body);

        assertSoftly(softly -> {
            softly.assertThat(known.eventName()).isEqualTo("ping");
            softly.assertThat(unknown.eventName()).isEqualTo("star");
            softly.assertThat(unnamed.eventName()).isNull();
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "Ping", "PING", "ping ", "star"})
    void decode_shouldGiveTheUnknownEvent_whenTheHeaderIsUnknownOrMissing(final @Nullable String header) {
        final byte[] body = bytes("{\"a\":1}");

        final Event event = decoding.decode(header, body).event();

        assertThat(event).isEqualTo(new Unknown(header, Map.of("a", 1)));
    }

    @Test
    void decode_shouldFallBackWithTheMissingProperty_whenARequiredPropertyIsMissing() {
        final byte[] body = bytes("{\"hooks\":[],\"note\":\"secret-value\"}");

        final DecodedDelivery<Event> decoded;
        try (LogCaptor logs = LogCaptor.forClass(WebhookDecodingTest.class)) {
            decoded = decoding.decode("ping", body);

            assertThat(logs.getWarnLogs()).singleElement().asString().contains("Webhook 'ping' does not fit", "zen");
        }

        assertSoftly(softly -> {
            softly.assertThat(decoded.event())
                    .isEqualTo(new Unknown("ping", Map.of("hooks", List.of(), "note", "secret-value")));
            softly.assertThat(decoded.fallbackReason())
                    .contains("Missing required creator property")
                    .contains("zen")
                    .doesNotContain("secret-value");
        });
    }

    @Test
    void decode_shouldFallBackWithTheTypeAndThePath_whenAListItemHasAValueOfAnotherType() {
        final byte[] body = bytes("{\"zen\":\"z\",\"hooks\":[{\"id\":1},{\"id\":\"secret-value\"}]}");

        final DecodedDelivery<Event> decoded = decoding.decode("ping", body);

        assertThat(decoded.fallbackReason())
                .isEqualTo("a value has the wrong type, expected Integer at hooks[1].id")
                .doesNotContain("secret-value");
    }

    @Test
    void decode_shouldFallBackToTheFamilysUnknownRecord_whenTheSelectedRecordCannotBeBuilt() {
        final byte[] body = bytes("{\"object\":{\"kind\":\"opened\"},\"number\":-1}");

        final DecodedDelivery<Event> decoded;
        try (LogCaptor logs = LogCaptor.forClass(WebhookDecodingTest.class)) {
            decoded = decoding.decode("issues", body);

            assertThat(logs.getWarnLogs()).singleElement().asString().contains("'issues' (/object/kind 'opened')");
        }

        assertSoftly(softly -> {
            softly.assertThat(decoded.event()).isInstanceOf(UnknownAction.class);
            softly.assertThat(decoded.fallbackReason()).isEqualTo("a value cannot be read at the body");
        });
    }

    @Test
    void decode_shouldNotPutTheNumberInTheReason_whenItIsOutOfRange() {
        final byte[] body = bytes("{\"zen\":\"z\",\"hooks\":[{\"id\":99999999999999999999123456}]}");

        final DecodedDelivery<Event> decoded = decoding.decode("ping", body);

        assertThat(decoded.fallbackReason()).isEqualTo("a value cannot be read at hooks[0].id");
    }

    @Test
    void decode_shouldKeepTheEvent_whenANumberHasAHugeExponent() {
        final byte[] body = bytes("{\"a\":1e9999999999,\"b\":[1e-9999999999]}");

        final DecodedDelivery<Event> decoded = decoding.decode("star", body);

        assertThat(decoded.event()).isInstanceOf(Unknown.class);
    }

    @Test
    void decode_shouldKeepControlCharactersOutOfTheLog_whenTheHeaderHasThem() {
        final WebhookDecoding<Event> any =
                new WebhookDecoding<>(MAPPER, Map.of("ping\r\nFORGED", WebhookFamily.single(Ping.class)), VENDOR, 64);
        final byte[] body = bytes("{}");

        try (LogCaptor logs = LogCaptor.forClass(WebhookDecodingTest.class)) {
            any.decode("ping\r\nFORGED", body);

            assertThat(logs.getWarnLogs()).singleElement().asString().contains("'ping  FORGED'");
        }
    }

    @Test
    void decode_shouldLimitTheEventNameInTheLog_whenTheHeaderIsLong() {
        final String header = "ping" + "z".repeat(5_000);
        final WebhookDecoding<Event> any =
                new WebhookDecoding<>(MAPPER, Map.of(header, WebhookFamily.single(Ping.class)), VENDOR, 64);
        final byte[] body = bytes("{\"hooks\":[]}");

        try (LogCaptor logs = LogCaptor.forClass(WebhookDecodingTest.class)) {
            any.decode(header, body);

            assertThat(logs.getWarnLogs())
                    .singleElement()
                    .asString()
                    .contains("'ping" + "z".repeat(96) + "... [truncated]'");
        }
    }

    @Test
    void decode_shouldRefuse_whenTheBodyIsEmpty() {
        final byte[] body = new byte[0];

        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", body));

        assertThat(thrown).isInstanceOf(Failed.class).hasMessageContaining("empty");
    }

    @Test
    void decode_shouldRefuse_whenTheBodyIsLargerThanTheLimit() {
        final byte[] body = new byte[65];

        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", body));

        assertThat(thrown).isInstanceOf(Failed.class).hasMessageContaining("larger than 64 bytes");
    }

    @Test
    void decode_shouldRefuse_whenTheBodyIsNotJson() {
        final byte[] body = bytes("secret-token-in-a-bad-body");

        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", body));

        assertThat(thrown)
                .isInstanceOf(Failed.class)
                .hasMessageMatching(".*the body is not JSON \\(at byte \\d+\\)")
                .hasMessageNotContaining("secret-token")
                .hasNoCause();
    }

    @Test
    void decode_shouldRefuse_whenTheBodyRepeatsAKey() {
        final byte[] body = bytes("{\"zen\":\"a\",\"zen\":\"b\"}");

        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", body));

        assertThat(thrown)
                .isInstanceOf(Failed.class)
                .hasMessageMatching(".*the body repeats a key \\(at byte \\d+\\)")
                .hasNoCause();
    }

    @Test
    void decode_shouldRefuse_whenTheBodyIsOverAJsonLimit() {
        final byte[] body = bytes("[[[[[[[[[[[[1]]]]]]]]]]]]");

        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", body));

        assertThat(thrown)
                .isInstanceOf(Failed.class)
                .hasMessageContaining("JSON limit")
                .hasNoCause();
    }

    @Test
    void decode_shouldRefuse_whenTheBodyIsNotAnObject() {
        final byte[] body = bytes("[1]");

        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", body));

        assertThat(thrown).isInstanceOf(Failed.class).hasMessageContaining("not a JSON object");
    }

    @Test
    void decode_shouldRefuseNull_whenTheBodyIsNull() {
        final Throwable thrown = catchThrowable(() -> decoding.decode("ping", null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("body");
    }

    @Test
    void checkSize_shouldAcceptABodyAtTheLimit_whenItIsNotLarger() {
        final byte[] body = new byte[64];

        final Throwable thrown = catchThrowable(() -> decoding.checkSize("ping", body));

        assertThat(thrown).isNull();
    }

    @Test
    void constructor_shouldRefuse_whenTheLimitIsNotPositive() {
        final Throwable thrown = catchThrowable(() -> new WebhookDecoding<>(MAPPER, FAMILIES, VENDOR, 0));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxBodyBytes");
    }

    @Test
    void vendor_shouldRefuseNull_whenTheLogIsNull() {
        final Throwable thrown = catchThrowable(() -> new WebhookVendor<Event>(Unknown::new, Failed::new, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("log");
    }

    @Test
    void decoded_shouldBuildThePayloadOnce_whenAskedTwice() {
        final DecodedDelivery<Event> decoded = decoding.decode("ping", bytes("{\"zen\":\"z\"}"));

        final Map<String, Object> first = decoded.payload();

        assertThat(decoded.payload()).isSameAs(first);
    }
}
