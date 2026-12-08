package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

@UnitTest
class PageWalkTest {

    private static Connection<String> page(final String cursor, final boolean hasNext, final String... items) {
        return new Connection<>(List.of(items), hasNext, cursor);
    }

    private static final class Script implements PageWalk.Fetch<String> {

        private final Iterator<Connection<String>> pages;
        private final List<Paging> requested = new ArrayList<>();

        Script(final List<Connection<String>> pages) {
            this.pages = pages.iterator();
        }

        @Override
        public Connection<String> fetch(final Paging paging) {
            requested.add(paging);
            return pages.next();
        }
    }

    @SafeVarargs
    private static Script script(final Connection<String>... pages) {
        return new Script(List.of(pages));
    }

    @Test
    void stream_shouldReturnTheItemsOfAllPagesInOrder_whenEveryPageHasANextCursor() {
        final Script script = script(page("c1", true, "a", "b"), page("c2", true, "c"), page(null, false, "d"));

        final List<String> items =
                PageWalk.stream(Paging.first(2), null, script).toList();

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b", "c", "d");
            softly.assertThat(script.requested).extracting(Paging::cursor).containsExactly(null, "c1", "c2");
            softly.assertThat(script.requested).extracting(Paging::count).containsOnly(2);
        });
    }

    @Test
    void stream_shouldNotFetchAnything_whenTheStreamIsOnlyCreated() {
        final Script script = script(page(null, false, "a"));

        PageWalk.stream(Paging.first(2), null, script);

        assertThat(script.requested).isEmpty();
    }

    @Test
    void stream_shouldFetchLazily_whenOnlyTheFirstItemIsConsumed() {
        final Script script = script(page("c1", true, "a", "b"), page(null, false, "c"));

        final List<String> items =
                PageWalk.stream(Paging.first(2), null, script).limit(1).toList();

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            softly.assertThat(script.requested).hasSize(1);
        });
    }

    @Test
    void stream_shouldContinue_whenAPageIsEmptyButHasANextPage() {
        final Script script = script(page("c1", true), page(null, false, "x"));

        final List<String> items =
                PageWalk.stream(Paging.first(2), null, script).toList();

        assertThat(items).containsExactly("x");
    }

    @Test
    void stream_shouldFail_whenMaxPagesIsReachedAndMoreIsAvailable() {
        final Script script = script(page("c1", true, "a"), page(null, false, "b"));

        final Throwable thrown =
                catchThrowable(() -> PageWalk.stream(Paging.first(1), 1, script).toList());

        assertThat(thrown).isInstanceOfSatisfying(PaginationLimitExceededException.class, exception -> {
            assertThat(exception.maxPages()).isEqualTo(1);
            assertThat(exception.pageCount()).isEqualTo(1);
        });
    }

    @Test
    void stream_shouldNotFail_whenTheLastPageIsTheMaxPage() {
        final Script script = script(page("c1", true, "a"), page(null, false, "b"));

        final List<String> items = PageWalk.stream(Paging.first(1), 2, script).toList();

        assertThat(items).containsExactly("a", "b");
    }

    @Test
    void stream_shouldFail_whenTheCursorRepeats() {
        final Script script = script(page("c1", true, "a"), page("c1", true, "b"), page(null, false, "c"));

        final Throwable thrown = catchThrowable(
                () -> PageWalk.stream(Paging.first(1), null, script).toList());

        assertThat(thrown).isInstanceOf(PaginationLoopException.class).hasMessageContaining("c1");
    }

    @Test
    void stream_shouldFail_whenThereIsANextPageButNoCursor() {
        final Script script = script(page(null, true, "a"));

        final Throwable thrown = catchThrowable(
                () -> PageWalk.stream(Paging.first(1), null, script).toList());

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("no end cursor");
    }

    @Test
    void stream_shouldNotFail_whenTheCursorIsMissingButNoFurtherPageIsNeeded() {
        final Script script = script(page(null, true, "a"));

        final List<String> items =
                PageWalk.stream(Paging.first(1), null, script).limit(1).toList();

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            softly.assertThat(script.requested).hasSize(1);
        });
    }

    @Test
    void stream_shouldNotFail_whenTheCursorRepeatsButNoFurtherPageIsNeeded() {
        final Script script = script(page("c1", true, "a"), page("c1", true, "b"));

        final List<String> items =
                PageWalk.stream(Paging.first(1), null, script).limit(2).toList();

        assertThat(items).containsExactly("a", "b");
    }

    @Test
    void stream_shouldFail_whenTheStartingCursorIsReturnedAgain() {
        final Script script = script(page("x", true, "a"), page(null, false, "b"));

        final Throwable thrown = catchThrowable(
                () -> PageWalk.stream(Paging.first(1).after("x"), null, script).toList());

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationLoopException.class);
            softly.assertThat(script.requested).hasSize(1);
        });
    }

    @Test
    void stream_shouldNotFetchTheNextPage_whenTheLastRequestedItemIsTheLastOfAPage() {
        final Script script = script(page("c1", true, "a", "b"), page(null, false, "c"));

        final List<String> items =
                PageWalk.stream(Paging.first(2), null, script).limit(2).toList();

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b");
            softly.assertThat(script.requested).hasSize(1);
        });
    }

    @Test
    void stream_shouldFetchOnlyTheNeededPages_whenTheStreamIsParallel() {
        final AtomicInteger fetches = new AtomicInteger();
        final PageWalk.Fetch<String> fetch = paging -> {
            final int number = fetches.incrementAndGet();
            final List<String> items = new ArrayList<>();
            for (int index = 0; index < 10; index++) {
                items.add("p" + number + "-" + index);
            }
            return new Connection<>(items, true, "c" + number);
        };

        final List<String> items = PageWalk.stream(Paging.first(10), null, fetch)
                .parallel()
                .limit(20)
                .toList();

        assertSoftly(softly -> {
            softly.assertThat(items).hasSize(20);
            softly.assertThat(fetches).hasValue(2);
        });
    }

    @Test
    void stream_shouldFetchAgain_whenTheFetchFailedOnce() {
        final AtomicInteger calls = new AtomicInteger();
        final PageWalk.Fetch<String> fetch = paging -> {
            final int call = calls.incrementAndGet();
            if (call == 2) {
                throw new IOException("connection reset");
            }
            return call == 1 ? page("c1", true, "a") : page(null, false, "b");
        };
        final Iterator<String> items =
                PageWalk.stream(Paging.first(1), null, fetch).iterator();
        final String first = items.next();

        final Throwable failed = catchThrowable(items::hasNext);
        final List<String> rest = new ArrayList<>();
        items.forEachRemaining(rest::add);

        assertSoftly(softly -> {
            softly.assertThat(first).isEqualTo("a");
            softly.assertThat(failed).isInstanceOf(UncheckedIOException.class);
            softly.assertThat(rest).containsExactly("b");
        });
    }

    @Test
    void stream_shouldNotCountAFailedFetchAsAPage_whenMaxPagesIsReached() {
        final AtomicInteger calls = new AtomicInteger();
        final PageWalk.Fetch<String> fetch = paging -> {
            final int call = calls.incrementAndGet();
            if (call == 2) {
                throw new IOException("connection reset");
            }
            return call == 1 ? page("c1", true, "a") : page(null, false, "b");
        };
        final Iterator<String> items =
                PageWalk.stream(Paging.first(1), 2, fetch).iterator();
        items.next();

        catchThrowable(items::hasNext);
        final List<String> rest = new ArrayList<>();
        items.forEachRemaining(rest::add);

        assertThat(rest).containsExactly("b");
    }

    @Test
    void stream_shouldThrowAnUncheckedIoException_whenTheFetchFails() {
        final IOException failure = new IOException("connection reset");
        final PageWalk.Fetch<String> fetch = paging -> {
            throw failure;
        };

        final Throwable thrown = catchThrowable(
                () -> PageWalk.stream(Paging.first(1), null, fetch).toList());

        assertThat(thrown).isInstanceOf(UncheckedIOException.class).hasCause(failure);
    }

    @Test
    void forEach_shouldThrowTheIoException_whenTheFetchFails() {
        final IOException failure = new IOException("connection reset");
        final PageWalk.Fetch<String> fetch = paging -> {
            throw failure;
        };
        final List<String> items = new ArrayList<>();

        final Throwable thrown = catchThrowable(() -> PageWalk.forEach(Paging.first(1), null, fetch, items::add));

        assertThat(thrown).isSameAs(failure);
    }

    @Test
    void forEach_shouldLeaveTheFailureAlone_whenTheConsumerThrowsAnUncheckedIoException() {
        final Script script = script(page(null, false, "a"));
        final UncheckedIOException failure = new UncheckedIOException(new IOException("disk full"));
        final Consumer<String> consumer = item -> {
            throw failure;
        };

        final Throwable thrown = catchThrowable(() -> PageWalk.forEach(Paging.first(1), null, script, consumer));

        assertThat(thrown).isSameAs(failure);
    }
}
