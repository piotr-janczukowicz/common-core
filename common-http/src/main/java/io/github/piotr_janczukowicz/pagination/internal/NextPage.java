package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.net.URI;

/**
 * Decides where the walk goes after a page.
 *
 * @param <B> the decoded body of a page
 */
@FunctionalInterface
public interface NextPage<B> {

    /**
     * Decides what follows the page that was just read.
     *
     * @param read the page that was just read
     * @return the next page to load, or the end of the walk
     */
    Next after(PageRead<B> read);

    /** The decision: load a page, or stop. */
    sealed interface Next {

        /**
         * Load the page at {@code uri}.
         *
         * @param uri the absolute URI of the page
         * @return the decision
         * @throws NullPointerException if {@code uri} is {@code null}
         */
        static Next at(final URI uri) {
            return new At(requireNonNull(uri, "uri"));
        }

        /**
         * Stop: the page just read is the last.
         *
         * @param reason why the walk ends, for the debug log
         * @return the decision
         * @throws NullPointerException if {@code reason} is {@code null}
         */
        static Next end(final String reason) {
            return new End(requireNonNull(reason, "reason"));
        }

        /**
         * Load a page.
         *
         * @param uri the absolute URI of the page
         */
        record At(URI uri) implements Next {}

        /**
         * Stop.
         *
         * @param reason why the walk ends
         */
        record End(String reason) implements Next {}
    }
}
