package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.JSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonType;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.model.TestItem;
import io.github.piotr_janczukowicz.test.model.TestItemList;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class PageDecodersTest {

    private static final JsonType<List<TestItem>> ITEMS = JsonTypes.listOf(TestItem.class);

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<PageDecoders> constructor = PageDecoders.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void array_shouldDecodeTheItemsWithoutATotal_whenTheBodyIsAnArray() {
        final HttpResponse response = HttpResponses.ok("[{\"id\":1},{\"id\":2}]");

        final PageBody<TestItem, Void> body = PageDecoders.array(ITEMS).decode(response, JSON);

        assertSoftly(softly -> {
            softly.assertThat(body.items()).containsExactly(new TestItem(1), new TestItem(2));
            softly.assertThat(body.totalCount()).isNull();
        });
    }

    @Test
    void array_shouldRefuse_whenTheBodyIsAnObject() {
        final HttpResponse response = HttpResponses.ok("{\"id\":1}");
        final PageDecoder<TestItem, Void> decoder = PageDecoders.array(ITEMS);

        final Throwable thrown = catchThrowable(() -> decoder.decode(response, JSON));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("must be a JSON array");
    }

    @Test
    void array_shouldReadTheTotalFromTheHeader_whenTheHeaderIsAWholeNumber() {
        final HttpResponse response = HttpResponses.response(200, "[]", "X-Total", "12");

        final PageBody<TestItem, Void> body =
                PageDecoders.array(ITEMS, "X-Total").decode(response, JSON);

        assertThat(body.totalCount()).isEqualTo(12);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "-1"})
    void array_shouldReportNoTotal_whenTheHeaderIsNotAWholeNumberOfAtLeastZero(final String value) {
        final HttpResponse response = HttpResponses.response(200, "[]", "X-Total", value);

        final PageBody<TestItem, Void> body =
                PageDecoders.array(ITEMS, "X-Total").decode(response, JSON);

        assertThat(body.totalCount()).isNull();
    }

    @Test
    void array_shouldReportNoTotal_whenTheHeaderIsMissing() {
        final HttpResponse response = HttpResponses.ok("[]");

        final PageBody<TestItem, Void> body =
                PageDecoders.array(ITEMS, "X-Total").decode(response, JSON);

        assertThat(body.totalCount()).isNull();
    }

    @Test
    void noContent_shouldCarryTheTotalOfTheHeaders_whenTheDecoderReadsAHeader() {
        final HttpResponse response = HttpResponses.response(204, null, "X-Total", "7");

        final PageBody<TestItem, Void> body =
                PageDecoders.array(ITEMS, "X-Total").noContent(response);

        assertSoftly(softly -> {
            softly.assertThat(body.items()).isEmpty();
            softly.assertThat(body.totalCount()).isEqualTo(7);
        });
    }

    @Test
    void wrapped_shouldTakeTheItemsAndTheTotalOutOfTheObject_whenTheBodyIsAnObject() {
        final HttpResponse response = HttpResponses.ok("{\"items\":[{\"id\":4}],\"total\":9}");

        final PageBody<TestItem, Void> body = PageDecoders.wrapped(
                        JsonTypes.of(TestItemList.class), TestItemList::items, TestItemList::total)
                .decode(response, JSON);

        assertSoftly(softly -> {
            softly.assertThat(body.items()).containsExactly(new TestItem(4));
            softly.assertThat(body.totalCount()).isEqualTo(9);
        });
    }

    @Test
    void wrapped_shouldGiveNoItemsAndNoTotal_whenTheObjectHasNeither() {
        final HttpResponse response = HttpResponses.ok("{}");

        final PageBody<TestItem, Void> body = PageDecoders.wrapped(TestItemList.class, TestItemList::items, null)
                .decode(response, JSON);

        assertSoftly(softly -> {
            softly.assertThat(body.items()).isEmpty();
            softly.assertThat(body.totalCount()).isNull();
        });
    }

    @Test
    void wrapped_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final Throwable type =
                catchThrowable(() -> PageDecoders.wrapped((Class<TestItemList>) null, TestItemList::items, null));
        final Throwable items = catchThrowable(() -> PageDecoders.wrapped(TestItemList.class, null, null));
        final Throwable jsonType =
                catchThrowable(() -> PageDecoders.wrapped((JsonType<TestItemList>) null, TestItemList::items, null));

        assertSoftly(softly -> {
            softly.assertThat(type).isInstanceOf(NullPointerException.class).hasMessageContaining("type");
            softly.assertThat(items).isInstanceOf(NullPointerException.class).hasMessageContaining("items");
            softly.assertThat(jsonType).isInstanceOf(NullPointerException.class).hasMessageContaining("type");
        });
    }

    @Test
    void array_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final Throwable type = catchThrowable(() -> PageDecoders.array(null));
        final Throwable typeWithHeader = catchThrowable(() -> PageDecoders.array(null, "X-Total"));
        final Throwable header = catchThrowable(() -> PageDecoders.array(ITEMS, null));

        assertSoftly(softly -> {
            softly.assertThat(type).isInstanceOf(NullPointerException.class).hasMessageContaining("type");
            softly.assertThat(typeWithHeader)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("type");
            softly.assertThat(header).isInstanceOf(NullPointerException.class).hasMessageContaining("totalHeader");
        });
    }
}
