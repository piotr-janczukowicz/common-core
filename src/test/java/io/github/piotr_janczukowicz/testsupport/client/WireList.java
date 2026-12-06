package io.github.piotr_janczukowicz.testsupport.client;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** A page of a list walk as the suites see it: the ids of its items and the way on to the next page. */
public interface WireList {

    /**
     * Returns the items of this page.
     *
     * @return the {@code id} of each item, in the order of the response
     */
    List<Long> ids();

    /**
     * Returns the number of this page in its walk.
     *
     * @return one for the first page
     */
    int pageCount();

    /**
     * Requests the next page.
     *
     * @return the next page, or empty when the walk ended
     * @throws IOException if the request fails
     */
    Optional<WireList> next() throws IOException;

    /**
     * Reads every remaining page.
     *
     * @return the {@code id} of every item of this page and the following ones
     * @throws IOException if a request fails
     */
    List<Long> all() throws IOException;

    /**
     * Streams the items of this page and the following ones, requesting a page only when the stream reaches it.
     *
     * @return the {@code id} of each item
     */
    Stream<Long> stream();
}
