package io.github.piotr_janczukowicz.pagination.internal;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.json.JsonCodec;

/**
 * Reads the body of one page of a list.
 *
 * @param <T> type of an item
 * @param <D> type of the extra detail of a page
 */
@FunctionalInterface
public interface PageDecoder<T, D> {

    /**
     * Decodes the response of a page that has a body.
     *
     * @param response the response
     * @param codec the codec of the caller
     * @return the decoded page
     */
    PageBody<T, D> decode(HttpResponse response, JsonCodec codec);

    /**
     * Reads a response that has no content, which is an empty page.
     *
     * @param response the response, whose headers may still carry what the service reports
     * @return the empty page
     */
    default PageBody<T, D> noContent(final HttpResponse response) {
        return PageBody.empty();
    }
}
