package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The two rules that keep a walk over server-supplied pages finite: a page limit and the refusal to load a page twice.
 * A server that alternates the order of the query parameters of a link, or names the first page again, cannot walk the
 * caller in circles. A page is identified by a key: the link of the page of a REST list, or the cursor of a page of a
 * GraphQL connection.
 *
 * <p>Call {@link #requireNext(Object, int)} before loading the page a key names, and {@link #markFollowed(Object)} once
 * it loaded, so that a failed load does not count as a visit and can be tried again. The first page counts as visited
 * from the start where the walk registers it, so a key that points back at it is caught at once instead of after one
 * extra page. An instance belongs to one walk and is not thread-safe.
 *
 * @param <K> the key of a page
 */
public final class PageWalkGuard<K> {

    private final @Nullable Integer maxPages;
    private final Function<? super K, ?> identity;
    private final BiFunction<? super K, Integer, String> loopMessage;
    private final Set<Object> followed = new HashSet<>();

    private PageWalkGuard(
            final @Nullable Integer maxPages,
            final Function<? super K, ?> identity,
            final BiFunction<? super K, Integer, String> loopMessage) {
        if (maxPages != null) {
            requireAtLeast(maxPages, 1, "maxPages");
        }
        this.maxPages = maxPages;
        this.identity = requireNonNull(identity, "identity");
        this.loopMessage = requireNonNull(loopMessage, "loopMessage");
    }

    /**
     * Guard for a walk over pages that are identified by a key.
     *
     * @param maxPages the most pages the walk may read, or {@code null} for no limit
     * @param identity gives what makes two keys the same page; compared with {@code equals}
     * @param loopMessage gives the message of the {@link PaginationLoopException} for a key and the pages read so far
     * @param <K> the key of a page
     * @return the guard, with no page visited yet
     * @throws NullPointerException if {@code identity} or {@code loopMessage} is {@code null}
     * @throws IllegalArgumentException if {@code maxPages} is below one
     */
    public static <K> PageWalkGuard<K> of(
            final @Nullable Integer maxPages,
            final Function<? super K, ?> identity,
            final BiFunction<? super K, Integer, String> loopMessage) {
        return new PageWalkGuard<>(maxPages, identity, loopMessage);
    }

    /**
     * Checks that the walk may read another page.
     *
     * @param pageCount pages read so far
     * @throws PaginationLimitExceededException if {@code pageCount} has reached {@code maxPages}
     */
    public void requireWithinLimit(final int pageCount) {
        if (maxPages != null && pageCount >= maxPages) {
            throw new PaginationLimitExceededException(maxPages, pageCount);
        }
    }

    /**
     * Checks that the page {@code key} names may be loaded.
     *
     * @param key key of the next page
     * @param pageCount pages read so far
     * @throws PaginationLimitExceededException if {@code pageCount} has reached {@code maxPages}; checked first, so a
     *     walk never silently stops early
     * @throws PaginationLoopException if {@code key} names a page that was already followed
     */
    public void requireNext(final K key, final int pageCount) {
        requireNonNull(key, "key");
        requireWithinLimit(pageCount);
        if (followed.contains(identity.apply(key))) {
            throw new PaginationLoopException(loopMessage.apply(key, pageCount));
        }
    }

    /**
     * Records that the page {@code key} names was loaded.
     *
     * @param key key of the page that was loaded
     */
    public void markFollowed(final K key) {
        followed.add(identity.apply(requireNonNull(key, "key")));
    }

    /**
     * Guard for a walk over the links of a REST list. Two links that differ only in the order of their query parameters
     * name the same page, and a loop message names a link without its query.
     *
     * @param maxPages the most pages the walk may read, or {@code null} for no limit
     * @param firstRequest URI of the first request, which counts as visited
     * @return the guard
     * @throws NullPointerException if {@code firstRequest} is {@code null}
     * @throws IllegalArgumentException if {@code maxPages} is below one
     */
    static PageWalkGuard<URI> forLinks(final @Nullable Integer maxPages, final URI firstRequest) {
        final PageWalkGuard<URI> guard = new PageWalkGuard<>(
                maxPages,
                PageWalkGuard::visitedKey,
                (link, pageCount) ->
                        "Link rel=\"next\" repeated after " + pageCount + " page(s): " + HttpUris.describeSafe(link));
        guard.markFollowed(requireNonNull(firstRequest, "firstRequest"));
        return guard;
    }

    // The same page with its query parameters in another order is the same page.
    private static String visitedKey(final URI uri) {
        final String rawQuery = uri.getRawQuery();
        final StringBuilder key = new StringBuilder(String.valueOf(uri.getScheme()))
                .append("://")
                .append(uri.getRawAuthority())
                .append(uri.getRawPath());
        if (rawQuery != null) {
            final String[] parameters = rawQuery.split("&");
            Arrays.sort(parameters);
            key.append('?').append(String.join("&", parameters));
        }
        return key.toString();
    }
}
