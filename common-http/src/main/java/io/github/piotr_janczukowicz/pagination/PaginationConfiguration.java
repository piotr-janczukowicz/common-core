package io.github.piotr_janczukowicz.pagination;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtMost;

import org.jspecify.annotations.Nullable;

/**
 * Page-follow cap and default page size for list pagination.
 *
 * <p>{@code maxPages} is {@code null} for an unlimited walk, or at least 1 when set. {@code perPage} is between 1 and
 * {@link #MAX_PER_PAGE}. {@code perPage} is the default page size, sent when a list request omits an explicit size,
 * under the page-size parameter of the list: {@code per_page} unless the service names another. It does not cap an
 * explicit page size (the endpoint maximum does).
 *
 * <p>{@link #defaults()} caps a walk at {@link #DEFAULT_MAX_PAGES} pages, so a server that keeps sending new next links
 * cannot keep a walk going forever. A walk that reaches the cap while another page is available fails rather than
 * truncating silently. Lower the cap for endpoints that can return very large lists, or call
 * {@link Builder#unlimitedPages()} to follow every next link.
 *
 * @param maxPages inclusive maximum HTTP pages per walk, or {@code null} for no cap
 * @param perPage default page size when a request does not set one
 */
public record PaginationConfiguration(@Nullable Integer maxPages, int perPage) {

    /** Largest page size that a list accepts. */
    public static final int MAX_PER_PAGE = 100;

    /** Most pages a walk of the {@link #defaults()} follows. */
    public static final int DEFAULT_MAX_PAGES = 10_000;

    public PaginationConfiguration {
        if (maxPages != null) {
            requireAtLeast(maxPages, 1, "maxPages");
        }
        requireAtLeast(perPage, 1, "perPage");
        requireAtMost(perPage, MAX_PER_PAGE, "perPage");
    }

    /**
     * Configuration with a cap of {@link #DEFAULT_MAX_PAGES} pages and a default page size of {@link #MAX_PER_PAGE}.
     *
     * @return default configuration
     */
    public static PaginationConfiguration defaults() {
        return builder().build();
    }

    /**
     * Builder initialized to {@link #defaults()}.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /** Collects the settings of a {@link PaginationConfiguration}. */
    public static final class Builder {
        private @Nullable Integer maxPages = DEFAULT_MAX_PAGES;
        private int perPage = MAX_PER_PAGE;

        private Builder() {}

        /**
         * Sets the inclusive maximum HTTP pages per walk.
         *
         * @param maxPages maximum pages to follow
         * @return this builder
         */
        public Builder maxPages(final int maxPages) {
            this.maxPages = maxPages;
            return this;
        }

        /**
         * Clears the page-follow cap so every next link is followed.
         *
         * @return this builder
         */
        @SuppressWarnings("PMD.NullAssignment")
        public Builder unlimitedPages() {
            this.maxPages = null;
            return this;
        }

        /**
         * Sets the default page size when a request does not set one.
         *
         * @param perPage default page size, sent under the page-size parameter of the list
         * @return this builder
         */
        public Builder perPage(final int perPage) {
            this.perPage = perPage;
            return this;
        }

        /**
         * Builds the configuration.
         *
         * @return configuration from this builder
         * @throws IllegalArgumentException if {@code maxPages} is below 1 or {@code perPage} is outside
         *     1..{@link PaginationConfiguration#MAX_PER_PAGE}
         */
        public PaginationConfiguration build() {
            return new PaginationConfiguration(maxPages, perPage);
        }
    }
}
