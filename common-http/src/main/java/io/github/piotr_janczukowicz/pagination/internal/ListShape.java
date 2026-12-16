package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireBetween;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.util.SetUtils;
import java.util.Set;
import java.util.TreeSet;

/**
 * What one list endpoint accepts and returns: the kinds of page request it supports, whether and up to which size it
 * takes a page size, and how the body of a page is read.
 *
 * @param <K> the enum of page request kinds of the service
 * @param <T> type of an item
 * @param <D> type of the extra detail of a page
 */
public final class ListShape<K extends Enum<K>, T, D> {

    private final K none;
    private final Set<K> allowedKinds;
    private final PageDecoder<T, D> decoder;
    private final boolean isPerPageSent;
    private final int maxPerPage;

    private ListShape(
            final K none,
            final Set<K> allowedKinds,
            final PageDecoder<T, D> decoder,
            final boolean isPerPageSent,
            final int maxPerPage) {
        this.none = none;
        this.allowedKinds = allowedKinds;
        this.decoder = decoder;
        this.isPerPageSent = isPerPageSent;
        this.maxPerPage = requireBetween(maxPerPage, 1, PaginationConfiguration.MAX_PER_PAGE, "maxPerPage");
    }

    /**
     * A shape that sends the page size.
     *
     * @param none the kind of a request without paging, which every list accepts
     * @param allowedKinds the kinds the list accepts besides {@code none}; copied
     * @param decoder reads the body of a page
     * @param maxPerPage the largest page size the endpoint accepts
     * @return the shape
     * @param <K> the enum of page request kinds of the service
     * @param <T> type of an item
     * @param <D> type of the extra detail of a page
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code maxPerPage} is outside {@code 1..}
     *     {@value PaginationConfiguration#MAX_PER_PAGE}
     */
    public static <K extends Enum<K>, T, D> ListShape<K, T, D> of(
            final K none, final Set<K> allowedKinds, final PageDecoder<T, D> decoder, final int maxPerPage) {
        return new ListShape<>(
                requireNonNull(none, "none"),
                SetUtils.copyOf(allowedKinds, "allowedKinds"),
                requireNonNull(decoder, "decoder"),
                true,
                maxPerPage);
    }

    /**
     * Checks that a list accepts a kind of page request.
     *
     * @param kind the kind of the request
     * @param none the kind of a request without paging, which every list accepts
     * @param allowed the kinds the list accepts besides {@code none}
     * @param <K> the enum of page request kinds of the service
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the list does not accept the kind
     */
    public static <K extends Enum<K>> void requireKind(final K kind, final K none, final Set<K> allowed) {
        requireNonNull(kind, "kind");
        final Set<K> accepted = new TreeSet<>(requireNonNull(allowed, "allowed"));
        accepted.add(requireNonNull(none, "none"));
        if (!accepted.contains(kind)) {
            throw new IllegalArgumentException("unsupported pagination request: this list does not accept a " + kind
                    + " page request; it accepts " + accepted);
        }
    }

    /**
     * Copy that never sends a page size and refuses a request that names one.
     *
     * @return the shape
     */
    public ListShape<K, T, D> withoutPerPage() {
        return new ListShape<>(none, allowedKinds, decoder, false, maxPerPage);
    }

    /**
     * Copy with a lower limit of the page size, for an endpoint that documents one.
     *
     * @param maxPerPage the largest page size the endpoint accepts
     * @return the shape
     * @throws IllegalArgumentException if {@code maxPerPage} is outside {@code 1..}
     *     {@value PaginationConfiguration#MAX_PER_PAGE}
     */
    public ListShape<K, T, D> withMaxPerPage(final int maxPerPage) {
        return new ListShape<>(none, allowedKinds, decoder, isPerPageSent, maxPerPage);
    }

    /**
     * Checks that the list accepts a request.
     *
     * @param kind the kind of the request
     * @param hasPerPage whether the request names a page size
     * @throws NullPointerException if {@code kind} is {@code null}
     * @throws IllegalArgumentException if the list does not accept the kind, or the request names a page size and the
     *     list takes none
     */
    public void requireSupported(final K kind, final boolean hasPerPage) {
        requireKind(kind, none, allowedKinds);
        if (!isPerPageSent && hasPerPage) {
            throw new IllegalArgumentException("unsupported pagination request: this list does not accept a page size");
        }
    }

    /**
     * The kinds the list accepts besides the kind without paging, which every list accepts.
     *
     * @return the kinds; the set cannot be changed
     */
    public Set<K> allowedKinds() {
        return allowedKinds;
    }

    /**
     * Reads the body of a page.
     *
     * @return the decoder
     */
    public PageDecoder<T, D> decoder() {
        return decoder;
    }

    /**
     * Whether the walk sends a page size.
     *
     * @return {@code true} unless {@link #withoutPerPage()} was called
     */
    public boolean isPerPageSent() {
        return isPerPageSent;
    }

    /**
     * The largest page size the endpoint accepts.
     *
     * @return the size, at most {@value PaginationConfiguration#MAX_PER_PAGE}
     */
    public int maxPerPage() {
        return maxPerPage;
    }
}
