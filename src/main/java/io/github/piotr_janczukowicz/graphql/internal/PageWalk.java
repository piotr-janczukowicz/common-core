package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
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
 * <p>Like {@link io.github.piotr_janczukowicz.pagination.PageWalkGuard} of a REST walk, it fails when {@code maxPages}
 * pages were read and another page is still available, and when an end cursor repeats. The stream is sequential: it
 * cannot be split, so {@code parallel()} does not read pages ahead.
 */
public final class PageWalk {

    private PageWalk() {}

    /**
     * Streams the items of all pages, fetching pages on demand.
     *
     * @param first the paging of the first page
     * @param maxPages the most pages to read, or {@code null} for no limit
     * @param fetch fetches one page
     * @param <R extends @Nullable Object> the item type
     * @return the lazy stream; a failed request surfaces as {@link UncheckedIOException}
     */
    public static <R extends @Nullable Object> Stream<R> stream(
            final Paging first, final @Nullable Integer maxPages, final Fetch<R> fetch) {
        return StreamSupport.stream(new Items<>(first, maxPages, fetch), false);
    }

    @FunctionalInterface
    public interface Fetch<R extends @Nullable Object> {

        /**
         * Fetches a page.
         *
         * @param paging how many items, and after which cursor
         * @return the page
         * @throws IOException when the request fails
         */
        Connection<R> fetch(Paging paging) throws IOException;
    }

    private static final class Items<R extends @Nullable Object> extends Spliterators.AbstractSpliterator<R> {

        private final @Nullable Integer maxPages;
        private final Fetch<R> fetch;
        private final Set<String> seenCursors = new HashSet<>();
        private Paging lastPaging;
        private @Nullable Connection<R> lastPage;
        private Iterator<R> current = Collections.emptyIterator();
        private int pageCount;

        Items(final Paging first, final @Nullable Integer maxPages, final Fetch<R> fetch) {
            super(Long.MAX_VALUE, ORDERED);
            this.lastPaging = first;
            this.maxPages = maxPages;
            this.fetch = fetch;
            if (first.cursor() != null) {
                seenCursors.add(first.cursor());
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
            if (maxPages != null && pageCount >= maxPages) {
                throw new PaginationLimitExceededException(maxPages, pageCount);
            }
            final Paging paging = lastPage == null ? lastPaging : nextPaging(lastPaging, lastPage);
            final Connection<R> page;
            try {
                page = fetch.fetch(paging);
            } catch (final IOException failure) {
                throw new UncheckedIOException(failure);
            }
            pageCount++;
            lastPaging = paging;
            lastPage = page;
            current = page.items().iterator();
        }

        private Paging nextPaging(final Paging paging, final Connection<R> page) {
            final String cursor = page.endCursor();
            if (cursor == null) {
                throw new IllegalStateException("page " + pageCount + " has a next page but no end cursor");
            }
            if (!seenCursors.add(cursor)) {
                throw new PaginationLoopException("end cursor repeated after " + pageCount + " page(s): " + cursor);
            }
            return paging.after(cursor);
        }
    }
}
