package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.API;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import io.github.piotr_janczukowicz.pagination.internal.NextPage.Next;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.LinkHeaders;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import nl.altindag.log.LogCaptor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class NextPagesTest {

    private static final URI CURRENT = URI.create(API + "/items?page=1");

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<NextPages> constructor = NextPages.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void link_shouldLoadTheNextLink_whenTheHeaderHasOne() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", LinkHeaders.next(API + "/items?page=2")), 1, 1, 1, 10);

        final Next next = NextPages.<String>link().after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=2")));
    }

    @Test
    void link_shouldResolveARelativeLink_whenTheLinkIsNotAbsolute() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", LinkHeaders.next("/v1/items?page=2")), 1, 1, 1, 10);

        final Next next = NextPages.<String>link().after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=2")));
    }

    @Test
    void link_shouldEnd_whenTheHeaderHasNoNext() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", "<" + API + "/items?page=1>; rel=\"first\""), 1, 1, 1, 10);

        final Next next = NextPages.<String>link().after(read);

        assertThat(next).isEqualTo(Next.end("the Link header has no rel=\"next\""));
    }

    @Test
    void link_shouldEnd_whenThereIsNoHeader() {
        final PageRead<String> read = read(HttpResponses.response(200, ""), 1, 1, 1, 10);

        final Next next = NextPages.<String>link().after(read);

        assertThat(next).isEqualTo(Next.end("there is no Link header"));
    }

    @Test
    void linkThenHeader_shouldLoadTheNamedPage_whenThereIsNoLinkHeader() {
        final PageRead<String> read = read(HttpResponses.response(200, "", "X-Next", "2"), 1, 1, 1, 10);

        final Next next = NextPages.<String>linkThenHeader("X-Next", "page").after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=2")));
    }

    @Test
    void linkThenHeader_shouldPreferTheLink_whenBothArePresent() {
        final PageRead<String> read = read(
                HttpResponses.response(200, "", "Link", LinkHeaders.next(API + "/items?page=7"), "X-Next", "2"),
                1,
                1,
                1,
                10);

        final Next next = NextPages.<String>linkThenHeader("X-Next", "page").after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=7")));
    }

    @Test
    void linkThenHeader_shouldReplaceThePageParameter_whenTheUriOfThePageHoldsOne() {
        final PageRead<String> read = read(
                HttpResponses.response(200, "", "X-Next", "4"),
                URI.create(API + "/items?page=3&per_page=20&q=a%2Fb"),
                1,
                1,
                1,
                10);

        final Next next = NextPages.<String>linkThenHeader("X-Next", "page").after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?per_page=20&q=a%2Fb&page=4")));
    }

    @Test
    void linkThenHeader_shouldAddThePageParameter_whenTheUriOfThePageHasNone() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "X-Next", "2"), URI.create(API + "/items?q=a"), 1, 1, 1, 10);

        final Next next = NextPages.<String>linkThenHeader("X-Next", "page").after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?q=a&page=2")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "0", "-1", "abc", "1.5", "99999999999999999999"})
    void linkThenHeader_shouldEnd_whenTheHeaderIsNotAPositiveWholeNumber(final String value) {
        final PageRead<String> read = read(HttpResponses.response(200, "", "X-Next", value), 1, 1, 1, 10);

        final Next next = NextPages.<String>linkThenHeader("X-Next", "page").after(read);

        assertThat(next).isEqualTo(Next.end("there is no Link header and X-Next names no page"));
    }

    @Test
    void linkThenHeader_shouldEndAndWarn_whenTheLinkHasNoNextButTheHeaderNamesAPage() {
        final PageRead<String> read = read(
                HttpResponses.response(200, "", "Link", "<" + API + "/items?page=1>; rel=\"first\"", "X-Next", "3"),
                1,
                1,
                1,
                10);

        final Next next;
        final List<String> warnings;
        try (LogCaptor logs = LogCaptor.forClass(NextPages.class)) {
            next = NextPages.<String>linkThenHeader("X-Next", "page").after(read);
            warnings = logs.getWarnLogs();
        }

        assertThat(next).isEqualTo(Next.end("the Link header has no rel=\"next\""));
        assertThat(warnings)
                .singleElement()
                .asString()
                .contains("X-Next")
                .contains("page 3")
                .contains("page 1");
    }

    @Test
    void linkThenHeader_shouldEndWithoutWarning_whenTheLinkHasNoNextAndTheHeaderNamesNone() {
        final PageRead<String> read = read(
                HttpResponses.response(200, "", "Link", "<" + API + "/items?page=1>; rel=\"first\"", "X-Next", ""),
                1,
                1,
                1,
                10);

        final List<String> warnings;
        try (LogCaptor logs = LogCaptor.forClass(NextPages.class)) {
            NextPages.<String>linkThenHeader("X-Next", "page").after(read);
            warnings = logs.getWarnLogs();
        }

        assertThat(warnings).isEmpty();
    }

    @Test
    void linkThenHeader_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final Throwable header = catchThrowable(() -> NextPages.linkThenHeader(null, "page"));
        final Throwable parameter = catchThrowable(() -> NextPages.linkThenHeader("X-Next", null));

        assertThat(header).isInstanceOf(NullPointerException.class).hasMessageContaining("header");
        assertThat(parameter).isInstanceOf(NullPointerException.class).hasMessageContaining("pageParameter");
    }

    @Test
    void upTo_shouldEnd_whenTheFirstPageOffsetPlusTheItemsSeenReachTheCap() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", LinkHeaders.next(API + "/items?page=2")), 1, 3, 80, 10);

        final Next next = NextPages.upTo(100, NextPages.<String>link()).after(read);

        assertThat(next).isEqualTo(Next.end("the result cap is reached"));
    }

    @Test
    void upTo_shouldDeferToTheRule_whenTheCapIsNotReached() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", LinkHeaders.next(API + "/items?page=2")), 1, 1, 10, 10);

        final Next next = NextPages.upTo(100, NextPages.<String>link()).after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=2")));
    }

    @Test
    void upTo_shouldCountTheOffsetOfALaterFirstPage_whenTheWalkStartedPastPageOne() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", LinkHeaders.next(API + "/items?page=2")), 1, 10, 10, 10);

        final Next next = NextPages.upTo(100, NextPages.<String>link()).after(read);

        assertThat(next).isEqualTo(Next.end("the result cap is reached"));
    }

    @Test
    void upTo_shouldThrowIllegalArgumentException_whenTheCapIsBelowOne() {
        final NextPage<String> rule = NextPages.link();

        final Throwable thrown = catchThrowable(() -> NextPages.upTo(0, rule));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxResults");
    }

    @Test
    void upTo_shouldThrowNullPointerException_whenTheRuleIsNull() {
        final Throwable thrown = catchThrowable(() -> NextPages.upTo(1, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("rule");
    }

    @Test
    void link_shouldThrowPaginationException_whenTheLinkIsNotAnHttpUrl() {
        final PageRead<String> read =
                read(HttpResponses.response(200, "", "Link", LinkHeaders.next("ftp://host/x")), 1, 1, 1, 10);
        final NextPage<String> rule = NextPages.link();

        final Throwable thrown = catchThrowable(() -> rule.after(read));

        assertThat(thrown).isInstanceOf(PaginationException.class);
    }

    @Test
    void bodyLink_shouldLoadTheNamedUri_whenTheBodyNamesOne() {
        final PageRead<Linked> read = bodyRead(new Linked(URI.create(API + "/items?page=2")), CURRENT);

        final Next next = NextPages.bodyLink(Linked::next).after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=2")));
    }

    @Test
    void bodyLink_shouldKeepAnOpaqueQuery_whenTheUriCarriesOne() {
        final URI named = URI.create(API + "/items?page=2&ctx=a%2Fb");
        final PageRead<Linked> read = bodyRead(new Linked(named), CURRENT);

        final Next next = NextPages.bodyLink(Linked::next).after(read);

        assertSoftly(softly -> {
            softly.assertThat(next).isEqualTo(Next.at(named));
            softly.assertThat(next)
                    .isInstanceOfSatisfying(
                            Next.At.class,
                            at -> assertThat(at.uri().getRawQuery()).isEqualTo("page=2&ctx=a%2Fb"));
        });
    }

    @Test
    void bodyLink_shouldResolveARelativeUri_whenTheBodyNamesOne() {
        final PageRead<Linked> read = bodyRead(new Linked(URI.create("items?page=2")), CURRENT);

        final Next next = NextPages.bodyLink(Linked::next).after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?page=2")));
    }

    @Test
    void bodyLink_shouldThrowPaginationException_whenTheLinkIsNotAnHttpUrl() {
        final PageRead<Linked> read = bodyRead(new Linked(URI.create("ftp://host/x")), CURRENT);
        final NextPage<Linked> rule = NextPages.bodyLink(Linked::next);

        final Throwable thrown = catchThrowable(() -> rule.after(read));

        assertThat(thrown)
                .isInstanceOf(PaginationException.class)
                .hasMessageStartingWith("The next page is not an http(s) URL");
    }

    @Test
    void bodyLink_shouldEnd_whenTheBodyNamesNone() {
        final PageRead<Linked> read = bodyRead(new Linked(null), CURRENT);

        final Next next = NextPages.bodyLink(Linked::next).after(read);

        assertThat(next).isEqualTo(Next.end("the body names no next page"));
    }

    @Test
    void bodyLink_shouldRefuseNull_whenTheFunctionIsNull() {
        final Throwable thrown = catchThrowable(() -> NextPages.bodyLink(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("next");
    }

    @Test
    void bodyOffset_shouldEnd_whenTheBodyMarksTheLastPage() {
        final PageRead<Offset> read = bodyRead(new Offset(true, OptionalInt.of(25)), CURRENT);

        final Next next = NextPages.bodyOffset(Offset::isLastPage, Offset::nextStart, "start")
                .after(read);

        assertThat(next).isEqualTo(Next.end("the body marks the last page"));
    }

    @Test
    void bodyOffset_shouldSetTheOffset_whenTheBodyNamesTheNextOne() {
        final PageRead<Offset> read =
                bodyRead(new Offset(false, OptionalInt.of(25)), URI.create(API + "/items?start=0&limit=25"));

        final Next next = NextPages.bodyOffset(Offset::isLastPage, Offset::nextStart, "start")
                .after(read);

        assertThat(next).isEqualTo(Next.at(URI.create(API + "/items?limit=25&start=25")));
    }

    @Test
    void bodyOffset_shouldEnd_whenTheBodyNamesNoNextOffset() {
        final PageRead<Offset> read = bodyRead(new Offset(false, OptionalInt.empty()), CURRENT);

        final Next next = NextPages.bodyOffset(Offset::isLastPage, Offset::nextStart, "start")
                .after(read);

        assertThat(next).isEqualTo(Next.end("the body names no next offset"));
    }

    @Test
    void bodyOffset_shouldRefuseNull_whenAnArgumentIsNull() {
        final Throwable isLastPage = catchThrowable(() -> NextPages.bodyOffset(null, Offset::nextStart, "start"));
        final Throwable nextOffset = catchThrowable(() -> NextPages.bodyOffset(Offset::isLastPage, null, "start"));
        final Throwable parameter =
                catchThrowable(() -> NextPages.bodyOffset(Offset::isLastPage, Offset::nextStart, null));

        assertSoftly(softly -> {
            softly.assertThat(isLastPage)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("isLastPage");
            softly.assertThat(nextOffset)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("nextOffset");
            softly.assertThat(parameter)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("offsetParameter");
        });
    }

    private static PageRead<String> read(
            final HttpResponse response,
            final int pageCount,
            final int firstPage,
            final int itemsSeen,
            final int perPage) {
        return read(response, CURRENT, pageCount, firstPage, itemsSeen, perPage);
    }

    private static PageRead<String> read(
            final HttpResponse response,
            final URI uri,
            final int pageCount,
            final int firstPage,
            final int itemsSeen,
            final int perPage) {
        return new PageRead<>(
                response,
                "body",
                uri,
                pageCount,
                itemsSeen,
                firstPage,
                perPage,
                parameters -> URI.create(API + "/items?"
                        + parameters.entrySet().iterator().next().getKey() + "="
                        + parameters.values().iterator().next()));
    }

    @Test
    void uriWith_shouldHandThePageParametersToTheResolver_whenCalled() {
        final PageRead<String> read = read(HttpResponses.response(200, ""), 1, 1, 1, 10);

        final URI uri = read.uriWith(Map.of("page", "4"));

        assertThat(uri).isEqualTo(URI.create(API + "/items?page=4"));
    }

    private static <B> PageRead<B> bodyRead(final B body, final URI uri) {
        return new PageRead<>(HttpResponses.response(200, ""), body, uri, 1, 1, 1, 10, parameters -> {
            throw new UnsupportedOperationException("the rule builds its own URI");
        });
    }

    private record Linked(@Nullable URI next) {}

    private record Offset(boolean isLastPage, OptionalInt nextStart) {}
}
