package io.github.piotr_janczukowicz.http;

/** Whether a successful request created a resource or updated an existing one. */
public enum HttpUpsertOutcome {
    CREATED,
    UPDATED;

    /**
     * The outcome of a successful answer.
     *
     * @param statusCode status of the successful response
     * @return {@link #CREATED} for HTTP 201, {@link #UPDATED} for any other status
     */
    public static HttpUpsertOutcome fromStatus(final int statusCode) {
        return HttpStatus.CREATED.hasCode(statusCode) ? CREATED : UPDATED;
    }
}
