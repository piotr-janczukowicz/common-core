package io.github.piotr_janczukowicz.pagination;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.ListUtils;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * One page of a REST list and the walk it belongs to. A service's page type extends it and adds what that service
 * reports besides the items. The next page is requested when it is asked for, never earlier, so
 * {@code stream().limit(n)} stops further requests.
 *
 * <p>A page is not thread-safe to advance, and it can only advance while it is the latest page of its walk: every
 * operation that reads further pages first asks the walk, so a second read of the same first page fails at once with an
 * {@link IllegalStateException}, before it loads anything.
 *
 * @param <T> type of an item
 * @param <P> the page type that extends this class
 */
public abstract class AbstractPage<T, P extends AbstractPage<T, P>> implements Page<T, P> {

    private final List<T> items;
    private final @Nullable Integer totalCount;
    private final PageWalk<P> walk;
    private final int pageCount;

    /**
     * Describes a page.
     *
     * @param items the items of this page; copied
     * @param totalCount the total number of items the service reports, or {@code null} if it does not
     * @param walk how to reach the next page
     * @param pageCount the number of this page in its walk, counted from one
     * @throws NullPointerException if {@code items} or {@code walk} is {@code null}
     * @throws IllegalArgumentException if {@code pageCount} is below one
     */
    protected AbstractPage(
            final List<T> items, final @Nullable Integer totalCount, final PageWalk<P> walk, final int pageCount) {
        this.items = ListUtils.copyOf(items, "items");
        this.totalCount = totalCount;
        this.walk = requireNonNull(walk, "walk");
        this.pageCount = requireAtLeast(pageCount, 1, "pageCount");
    }

    /**
     * The items of this page.
     *
     * @return the items, possibly empty; a copy that cannot be changed
     */
    @Override
    public final List<T> items() {
        return items;
    }

    /**
     * The total number of items in the list.
     *
     * @return the total the service reports, or {@code null} if it left it out
     */
    public final @Nullable Integer totalCount() {
        return totalCount;
    }

    /**
     * The number of this page in its walk.
     *
     * @return the number, counted from one
     */
    public final int pageCount() {
        return pageCount;
    }

    /**
     * Requests the page after this one.
     *
     * @return the next page, or empty if this is the last
     * @throws IOException if the request fails
     * @throws IllegalStateException if the walk has moved past this page
     * @throws PaginationException if a link leaves the API or the walk would not end
     */
    @Override
    public final Optional<P> next() throws IOException {
        walk.requireLatest(self());
        return walk.loadNext(self());
    }

    /**
     * Every item of this page and of the pages after it, read eagerly. The number of pages is limited only if
     * {@link PaginationConfiguration#maxPages()} is set, so set it when the server is not trusted.
     *
     * @return all the items
     * @throws IllegalStateException if the walk has moved past this page
     * @throws IOException if a request fails
     */
    public final List<T> all() throws IOException {
        walk.requireLatest(self());
        return Pages.all(self());
    }

    /**
     * The items of this page and of the pages after it, requested lazily. A failure to load a page surfaces as an
     * {@link java.io.UncheckedIOException} from the stream operation.
     *
     * @return a sequential stream of items
     * @throws IllegalStateException if the walk has moved past this page
     */
    public final Stream<T> stream() {
        walk.requireLatest(self());
        return Pages.items(self());
    }

    /**
     * This page and the pages after it, requested lazily. A failure to load a page surfaces as an
     * {@link java.io.UncheckedIOException} from the stream operation.
     *
     * @return a sequential stream of pages
     * @throws IllegalStateException if the walk has moved past this page
     */
    public final Stream<P> pages() {
        walk.requireLatest(self());
        return Pages.pages(self());
    }

    /**
     * Passes this page and the pages after it to {@code consumer}.
     *
     * @param consumer receives each page in order
     * @throws NullPointerException if {@code consumer} is {@code null}
     * @throws IllegalStateException if the walk has moved past this page
     * @throws IOException if a request fails
     */
    public final void forEachPage(final Consumer<P> consumer) throws IOException {
        walk.requireLatest(self());
        Pages.forEachPage(self(), consumer);
    }

    /**
     * This page as its own type, which the walk receives.
     *
     * @return this
     */
    protected abstract P self();
}
