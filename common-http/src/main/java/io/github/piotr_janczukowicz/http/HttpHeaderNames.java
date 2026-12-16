package io.github.piotr_janczukowicz.http;

/** The names of the HTTP headers that the library reads or sets, as it writes them. */
public final class HttpHeaderNames {

    /** The {@code Accept} header. */
    public static final String ACCEPT = "Accept";

    /** The {@code Accept-Encoding} header. */
    public static final String ACCEPT_ENCODING = "Accept-Encoding";

    /** The {@code Authorization} header. */
    public static final String AUTHORIZATION = "Authorization";

    /** The {@code Cache-Control} header. */
    public static final String CACHE_CONTROL = "Cache-Control";

    /** The {@code Connection} header. */
    public static final String CONNECTION = "Connection";

    /** The {@code Content-Encoding} header. */
    public static final String CONTENT_ENCODING = "Content-Encoding";

    /** The {@code Content-Length} header. */
    public static final String CONTENT_LENGTH = "Content-Length";

    /** The {@code Content-Type} header. */
    public static final String CONTENT_TYPE = "Content-Type";

    /** The {@code Cookie} header. */
    public static final String COOKIE = "Cookie";

    /** The {@code Date} header. */
    public static final String DATE = "Date";

    /** The {@code ETag} header. */
    public static final String ETAG = "ETag";

    /** The {@code Host} header. */
    public static final String HOST = "Host";

    /** The {@code If-Modified-Since} header. */
    public static final String IF_MODIFIED_SINCE = "If-Modified-Since";

    /** The {@code If-None-Match} header. */
    public static final String IF_NONE_MATCH = "If-None-Match";

    /** The {@code Last-Modified} header. */
    public static final String LAST_MODIFIED = "Last-Modified";

    /** The {@code Link} header. */
    public static final String LINK = "Link";

    /** The {@code Location} header. */
    public static final String LOCATION = "Location";

    /** The {@code Proxy-Authorization} header. */
    public static final String PROXY_AUTHORIZATION = "Proxy-Authorization";

    /** The {@code Range} header. */
    public static final String RANGE = "Range";

    /** The {@code Retry-After} header. */
    public static final String RETRY_AFTER = "Retry-After";

    /** The {@code Set-Cookie} header. */
    public static final String SET_COOKIE = "Set-Cookie";

    /** The {@code Transfer-Encoding} header. */
    public static final String TRANSFER_ENCODING = "Transfer-Encoding";

    /** The {@code Upgrade} header. */
    public static final String UPGRADE = "Upgrade";

    /** The {@code Vary} header. */
    public static final String VARY = "Vary";

    /** The {@code User-Agent} header. */
    public static final String USER_AGENT = "User-Agent";

    /**
     * The {@code X-Client-Rate-Limit-Gate} header. It names the gate that the client sets on a response it did not
     * fetch.
     */
    public static final String X_CLIENT_RATE_LIMIT_GATE = "X-Client-Rate-Limit-Gate";

    private HttpHeaderNames() {
        throw new UnsupportedOperationException("Utility class");
    }
}
