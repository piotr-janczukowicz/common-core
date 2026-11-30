package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.API;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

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
import nl.altindag.log.LogCaptor;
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
}
