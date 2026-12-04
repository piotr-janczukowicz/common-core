package io.github.piotr_janczukowicz.pagination.internal;

import io.github.piotr_janczukowicz.pagination.PageWalk;

/**
 * Builds the page of a service from a decoded body.
 *
 * @param <B> the decoded body
 * @param <P> the page type
 */
@FunctionalInterface
public interface PageFactory<B, P> {

    /**
     * Builds a page.
     *
     * @param body what the page decoded to
     * @param walk how the page reaches the next one
     * @param pageCount the number of the page in its walk, counted from one
     * @return the page
     */
    P create(B body, PageWalk<P> walk, int pageCount);
}
