package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.pagination.internal.PageWalkGuard;
import java.io.IOException;
import java.io.Serial;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.Iterator;
import java.util.Objects;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/**
 * Follows the pages of a connection lazily: a page is fetched only when the stream needs its first item, and the end
 * cursor of a page is checked only when the next page is requested.
 *
 * <p>Like the walk of a REST list (see {@link PageWalkGuard}), it fails when {@code maxPages} pages were read and
 * another page is still available, and when an end cursor repeats. A page whose fetch failed does not count as read, so
 * iterating again fetches it again. The stream is sequential: it cannot be split, so {@code parallel()} does not read
 * pages ahead.
 */
final class PageWalk {

    private PageWalk() {}

    /**
     * Streams the items of all pages, fetching pages on demand.
     *
     * @param first the paging of the first page
     * @param maxPages the most pages to read, or {@code null} for no limit
     * @param fetch fetches one page
     * @param <R> the item type
     * @return the lazy stream; a failed request surfaces as {@link UncheckedIOException}
     */
    static <R extends @Nullable Object> Stream<R> stream(
            final Paging first, final @Nullable Integer maxPages, final Fetch<R> fetch) {
        return StreamSupport.stream(new Items<>(first, maxPages, fetch), false);
    }

    /**
     * Passes the items of all pages to {@code consumer}, in order, fetching pages on demand.
     *
     * @param first the paging of the first page
     * @param maxPages the most pages to read, or {@code null} for no limit
     * @param fetch fetches one page
     * @param consumer receives each item; a failure it throws is not an I/O failure of the walk and is left alone
     * @param <R> the item type
     * @throws IOException when a request fails
     */
    static <R extends @Nullable Object> void forEach(
            final Paging first,
            final @Nullable Integer maxPages,
            final Fetch<R> fetch,
            final Consumer<? super R> consumer)
            throws IOException {
        try {
            stream(first, maxPages, fetch).forEach(consumer);
        } catch (final WalkFailure ex) {
            throw checked(ex);
        }
    }

    private static IOException checked(final UncheckedIOException failure) {
        return Objects.requireNonNull(failure.getCause());
    }

    /**
     * Fetches the pages of a connection.
     *
     * @param <R> the item type
     */
    @FunctionalInterface
    interface Fetch<R extends @Nullable Object> {

        /**
         * Fetches a page.
         *
         * @param paging how many items, and after which cursor
         * @return the page
         * @throws IOException when the request fails
         */
        Connection<R> fetch(Paging paging) throws IOException;
    }

    private static final class WalkFailure extends UncheckedIOException {

        @Serial
        private static final long serialVersionUID = 1L;

        WalkFailure(final IOException cause) {
            super(cause);
        }
    }

    private static final class Items<R extends @Nullable Object> extends Spliterators.AbstractSpliterator<R> {

        private final Fetch<R> fetch;
        private final PageWalkGuard<String> guard;
        private Paging lastPaging;
        private @Nullable Connection<R> lastPage;
        private Iterator<R> current = Collections.emptyIterator();
        private int pageCount;

        Items(final Paging first, final @Nullable Integer maxPages, final Fetch<R> fetch) {
            super(Long.MAX_VALUE, ORDERED);
            this.lastPaging = first;
            this.fetch = fetch;
            this.guard = PageWalkGuard.of(
                    maxPages,
                    cursor -> cursor,
                    (cursor, count) -> "end cursor repeated after " + count + " page(s): " + cursor);
            if (first.cursor() != null) {
                guard.markFollowed(first.cursor());
            }
        }

        @Override
        public boolean tryAdvance(final Consumer<? super R> action) {
            while (!current.hasNext()) {
                if (lastPage != null && !lastPage.hasNext()) {
                    return false;
                }
                fetchNextPage();
            }
            action.accept(current.next());
            return true;
        }

        @Override
        public @Nullable Spliterator<R> trySplit() {
            return null;
        }

        private void fetchNextPage() {
            guard.requireWithinLimit(pageCount);
            final Paging paging = lastPage == null ? lastPaging : nextPaging(lastPaging, lastPage);
            final Connection<R> page;
            try {
                page = fetch.fetch(paging);
            } catch (final IOException ex) {
                throw new WalkFailure(ex);
            }
            if (paging.cursor() != null) {
                guard.markFollowed(paging.cursor());
            }
            pageCount++;
            lastPaging = paging;
            lastPage = page;
            current = page.items().iterator();
        }

        private Paging nextPaging(final Paging paging, final Connection<R> page) {
            final String cursor = page.endCursor();
            if (cursor == null) {
                throw new JsonDecodeException("page " + pageCount + " has a next page but no end cursor");
            }
            guard.requireNext(cursor, pageCount);
            return paging.after(cursor);
        }
    }
}
