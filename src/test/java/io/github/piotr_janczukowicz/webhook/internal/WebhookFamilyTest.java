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
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JsonPointer;

@UnitTest
class WebhookFamilyTest {

    private static final JsonPointer ACTION = JsonPointer.compile("/action");

    @Test
    void single_shouldKeepTheRecordAndNoSelector_whenTheTypeIsGiven() {
        final WebhookFamily<Event> family = WebhookFamily.single(Ping.class);

        assertSoftly(softly -> {
            softly.assertThat(family.singleRecord()).isEqualTo(Ping.class);
            softly.assertThat(family.selector()).isNull();
            softly.assertThat(family.recordOf("opened")).isNull();
        });
    }

    @Test
    void selected_shouldGiveTheRecordOfAKnownValue_whenTheValueIsGiven() {
        final WebhookFamily<Event> family =
                WebhookFamily.selected(ACTION, Map.of("opened", Opened.class), UnknownAction::new);

        assertSoftly(softly -> {
            softly.assertThat(family.singleRecord()).isNull();
            softly.assertThat(family.selector()).isEqualTo(ACTION);
            softly.assertThat(family.recordOf("opened")).isEqualTo(Opened.class);
            softly.assertThat(family.recordOf("closed")).isNull();
            softly.assertThat(family.recordOf(null)).isNull();
        });
    }

    @Test
    void selected_shouldCopyTheRecords_whenTheMapIsChangedAfterwards() {
        final Map<String, Class<? extends Event>> records = new HashMap<>(Map.of("opened", Opened.class));
        final WebhookFamily<Event> family = WebhookFamily.selected(ACTION, records, UnknownAction::new);

        records.clear();

        assertThat(family.recordOf("opened")).isEqualTo(Opened.class);
    }

    @Test
    void unknown_shouldBuildTheUnknownRecordOfTheFamily_whenTheFamilyHasASelector() {
        final WebhookFamily<Event> family = WebhookFamily.selected(ACTION, Map.of(), UnknownAction::new);

        final Event event = family.unknown("issues", "future", Map.of("k", "v"), Unknown::new);

        assertThat(event).isEqualTo(new UnknownAction("future", Map.of("k", "v")));
    }

    @Test
    void unknown_shouldBuildTheVendorsUnknownEvent_whenTheFamilyHasOneRecord() {
        final WebhookFamily<Event> family = WebhookFamily.single(Ping.class);

        final Event event = family.unknown("ping", null, Map.of("k", "v"), Unknown::new);

        assertThat(event).isEqualTo(new Unknown("ping", Map.of("k", "v")));
    }

    @Test
    void single_shouldRefuseNull_whenTheTypeIsNull() {
        final Throwable thrown = catchThrowable(() -> WebhookFamily.single(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("type");
    }

    @Test
    void selected_shouldRefuseNull_whenTheUnknownBuilderIsNull() {
        final Map<String, Class<? extends Event>> records = Map.of();

        final Throwable thrown = catchThrowable(() -> WebhookFamily.selected(ACTION, records, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("unknown");
    }

    @Test
    void selected_shouldRefuseNull_whenTheSelectorIsNull() {
        final Map<String, Class<? extends Event>> records = Map.of();

        final Throwable thrown = catchThrowable(() -> WebhookFamily.selected(null, records, UnknownAction::new));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("selector");
    }
}
