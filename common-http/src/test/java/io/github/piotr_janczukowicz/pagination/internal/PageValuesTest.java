package io.github.piotr_janczukowicz.pagination.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.pagination.internal.NextPage.Next;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

@UnitTest
class PageValuesTest {

    @Test
    void of_shouldCopyTheCallParts_whenTheCallIsAGetWithoutBody() {
        final HttpCall call = HttpCall.get("/items").withQuery(Map.of("a", "1")).withHeader("X-H", "v");

        final PageTarget target = PageTarget.of(call);

        assertSoftly(softly -> {
            softly.assertThat(target.path()).isEqualTo("/items");
            softly.assertThat(target.query()).containsEntry("a", List.of("1"));
            softly.assertThat(target.overlayHeaders().get("X-H")).hasValue("v");
        });
    }

    @Test
    void of_shouldRefuse_whenTheCallIsNotAGet() {
        final HttpCall call = HttpCall.post("/items");

        final Throwable thrown = catchThrowable(() -> PageTarget.of(call));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("a list call must be a GET, not POST");
    }

    @Test
    void of_shouldRefuse_whenTheCallHasABody() {
        final HttpCall call =
                HttpCall.get("/items").withBody(io.github.piotr_janczukowicz.http.HttpBody.of(new byte[] {1}));

        final Throwable thrown = catchThrowable(() -> PageTarget.of(call));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("a list call must not have a body");
    }

    @Test
    void of_shouldThrowNullPointerException_whenTheCallIsNull() {
        final Throwable thrown = catchThrowable(() -> PageTarget.of(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("call");
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenAPartOfTheTargetIsNull() {
        final Throwable path = catchThrowable(() -> new PageTarget(null, Map.of(), HttpHeaders.empty()));
        final Throwable query = catchThrowable(() -> new PageTarget("/a", null, HttpHeaders.empty()));
        final Throwable headers = catchThrowable(() -> new PageTarget("/a", Map.of(), null));

        assertSoftly(softly -> {
            softly.assertThat(path).isInstanceOf(NullPointerException.class).hasMessageContaining("path");
            softly.assertThat(query).isInstanceOf(NullPointerException.class).hasMessageContaining("query");
            softly.assertThat(headers).isInstanceOf(NullPointerException.class).hasMessageContaining("overlayHeaders");
        });
    }

    @Test
    void constructor_shouldCopyTheParameters_whenThePageQueryIsBuilt() {
        final Map<String, String> source = new java.util.LinkedHashMap<>(Map.of("page", "1"));

        final PageQuery query = new PageQuery(source, OptionalInt.of(5), true, 3);
        source.put("other", "2");

        assertSoftly(softly -> {
            softly.assertThat(query.parameters()).containsOnlyKeys("page");
            softly.assertThat(query.perPage()).hasValue(5);
            softly.assertThat(query.isNone()).isTrue();
            softly.assertThat(query.firstPage()).isEqualTo(3);
        });
    }

    @Test
    void constructor_shouldRefuse_whenThePageQueryStartsBelowOne() {
        final Throwable thrown = catchThrowable(() -> new PageQuery(Map.of(), OptionalInt.empty(), false, 0));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("firstPage");
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenAPartOfThePageQueryIsNull() {
        final Throwable parameters = catchThrowable(() -> new PageQuery(null, OptionalInt.empty(), false, 1));
        final Throwable perPage = catchThrowable(() -> new PageQuery(Map.of(), null, false, 1));

        assertSoftly(softly -> {
            softly.assertThat(parameters)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("parameters");
            softly.assertThat(perPage).isInstanceOf(NullPointerException.class).hasMessageContaining("perPage");
        });
    }

    @Test
    void constructor_shouldUsePerPage_whenNoPageSizeParameterIsGiven() {
        final PageQuery query = new PageQuery(Map.of(), OptionalInt.empty(), false, 1);

        assertThat(query.pageSizeParameter()).isEqualTo("per_page");
    }

    @Test
    void constructor_shouldRefuseNullPageSizeParameter_whenItIsNull() {
        final Throwable thrown = catchThrowable(() -> new PageQuery(Map.of(), OptionalInt.empty(), false, 1, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("pageSizeParameter");
    }

    @Test
    void constructor_shouldCopyTheItems_whenThePageBodyIsBuilt() {
        final List<String> source = new ArrayList<>(List.of("a"));

        final PageBody<String, Integer> body = new PageBody<>(source, 4, 9);
        source.add("b");

        assertSoftly(softly -> {
            softly.assertThat(body.items()).containsExactly("a");
            softly.assertThat(body.totalCount()).isEqualTo(4);
            softly.assertThat(body.detail()).isEqualTo(9);
        });
    }

    @Test
    void empty_shouldHaveNoItemsTotalOrDetail_whenCalled() {
        final PageBody<String, Integer> body = PageBody.empty();

        assertSoftly(softly -> {
            softly.assertThat(body.items()).isEmpty();
            softly.assertThat(body.totalCount()).isNull();
            softly.assertThat(body.detail()).isNull();
        });
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenTheItemsAreNull() {
        final Throwable thrown = catchThrowable(() -> new PageBody<String, Void>(null, null, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("items");
    }

    @Test
    void at_shouldCarryTheUri_whenTheUriIsGiven() {
        final Next next = Next.at(URI.create("https://a.test/x"));

        assertThat(next)
                .isInstanceOfSatisfying(
                        Next.At.class, at -> assertThat(at.uri()).hasPath("/x"));
    }

    @Test
    void end_shouldCarryTheReason_whenTheReasonIsGiven() {
        final Next next = Next.end("done");

        assertThat(next)
                .isInstanceOfSatisfying(
                        Next.End.class, end -> assertThat(end.reason()).isEqualTo("done"));
    }

    @Test
    void factories_shouldThrowNullPointerException_whenTheArgumentIsNull() {
        final Throwable uri = catchThrowable(() -> Next.at(null));
        final Throwable reason = catchThrowable(() -> Next.end(null));

        assertSoftly(softly -> {
            softly.assertThat(uri).isInstanceOf(NullPointerException.class).hasMessageContaining("uri");
            softly.assertThat(reason).isInstanceOf(NullPointerException.class).hasMessageContaining("reason");
        });
    }

    @Test
    void noContent_shouldBeAnEmptyBody_whenTheDecoderDoesNotOverrideIt() {
        final PageDecoder<String, Void> decoder = (response, codec) -> PageBody.empty();
        final HttpResponse response = new HttpResponse(204, HttpHeaders.empty(), null);

        final PageBody<String, Void> body = decoder.noContent(response);

        assertThat(body.items()).isEmpty();
    }

    @Test
    void resolver_shouldBeTheFunctionOfTheRead_whenAReadIsBuilt() {
        final HttpResponse response = new HttpResponse(200, HttpHeaders.empty(), null);
        final PageRead<String> read = new PageRead<>(
                response, "b", URI.create("https://a.test/"), 2, 3, 4, 5, parameters -> URI.create("https://a.test/z"));

        assertSoftly(softly -> {
            softly.assertThat(read.resolver().apply(Map.of())).hasPath("/z");
            softly.assertThat(read.uriWith(Map.of())).hasPath("/z");
        });
    }
}
