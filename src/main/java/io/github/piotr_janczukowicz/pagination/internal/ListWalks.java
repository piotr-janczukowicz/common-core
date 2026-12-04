package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStatus;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClientExecutor;
import io.github.piotr_janczukowicz.http.client.HttpOriginViolationException;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.pagination.AbstractPage;
import io.github.piotr_janczukowicz.pagination.PageLinks;
import io.github.piotr_janczukowicz.pagination.PageQueries;
import io.github.piotr_janczukowicz.pagination.PageWalk;
import io.github.piotr_janczukowicz.pagination.PageWalkGuard;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import io.github.piotr_janczukowicz.pagination.internal.NextPage.Next;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Starts the walk over a list that a service pages, and follows it page by page.
 *
 * <p>Every page is a {@code GET} with the headers of the first one, so a list read as one principal is read as that
 * principal throughout. A response with status 204 No Content is an empty page. A link to another origin is refused,
 * and so is one that was already followed or one past the limit of pages. The rule of the walk decides, from each page
 * that was read, whether another page follows and where.
 */
public final class ListWalks {

    private static final Logger LOG = LoggerFactory.getLogger(ListWalks.class);

    private static final String PER_PAGE = "per_page";
    private static final String HOST_HINT = "; the Link scheme, host or port differs from the base URI: configure the"
            + " client with the host name the server answers with, which a proxy may change";
    private static final String STALE_MESSAGE =
            "this page is not the latest of its walk: a walk goes forward only, so advance from the page that "
                    + "next() returned last";

    private ListWalks() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Requests the first page of a list.
     *
     * @param executor sends the requests, with the credentials of the client
     * @param codec reads the body of each page
     * @param pagination the page size and the limit of pages
     * @param target the path, query and headers of the list
     * @param query the page to start at
     * @param shape what the list returns
     * @param next decides where the walk goes after a page
     * @param factory builds the page type of the service
     * @return the first page; the others are requested when they are asked for
     * @param <T> type of an item
     * @param <D> type of the extra detail of a page
     * @param <P> the page type
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the query names a page size above the maximum of the shape, or the query of
     *     the target already holds a parameter that the page query sets
     * @throws IOException if the request fails
     */
    public static <T, D, P extends AbstractPage<T, P>> P start(
            final HttpClientExecutor executor,
            final JsonCodec codec,
            final PaginationConfiguration pagination,
            final PageTarget target,
            final PageQuery query,
            final ListShape<?, T, D> shape,
            final NextPage<PageBody<T, D>> next,
            final PageFactory<PageBody<T, D>, P> factory)
            throws IOException {
        requireNonNull(executor, "executor");
        requireNonNull(codec, "codec");
        requireNonNull(pagination, "pagination");
        requireNonNull(target, "target");
        requireNonNull(query, "query");
        requireNonNull(shape, "shape");
        requireNonNull(next, "next");
        requireNonNull(factory, "factory");
        return new Session<>(executor, codec, pagination, target, query, shape, next, factory).fetchFirst();
    }

    /**
     * Adds the page parameters of a request to a call that is sent once, not as a walk.
     *
     * @param call the call
     * @param query the page to ask for
     * @param pagination the page size of a request that names none
     * @return new call
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the request names a page size above
     *     {@value PaginationConfiguration#MAX_PER_PAGE}, or the query of the call already holds a parameter that the
     *     page query sets
     */
    public static HttpCall withPageParameters(
            final HttpCall call, final PageQuery query, final PaginationConfiguration pagination) {
        requireNonNull(call, "call");
        requireNonNull(query, "query");
        final int perPage = boundPerPage(query, pagination, PaginationConfiguration.MAX_PER_PAGE);
        return call.withQueryValues(queryValues(call.query(), query, perPage, true));
    }

    private static int boundPerPage(
            final PageQuery query, final PaginationConfiguration pagination, final int maxPerPage) {
        final Integer explicit = query.perPage().stream().boxed().findFirst().orElse(null);
        return PageQueries.boundPerPage(explicit, pagination, maxPerPage);
    }

    private static Map<String, List<String>> queryValues(
            final Map<String, List<String>> baseQuery,
            final PageQuery query,
            final int perPage,
            final boolean isPerPageSent) {
        final Map<String, String> parameters = new LinkedHashMap<>(query.parameters());
        if (isPerPageSent && !query.isNone()) {
            parameters.put(PER_PAGE, String.valueOf(perPage));
        }
        return PageQueries.withParameters(baseQuery, parameters);
    }

    private static final class Session<T, D, P extends AbstractPage<T, P>> implements PageWalk<P> {

        private final HttpClientExecutor http;
        private final JsonCodec codec;
        private final PageTarget target;
        private final PageQuery query;
        private final ListShape<?, T, D> shape;
        private final NextPage<PageBody<T, D>> nextPage;
        private final PageFactory<PageBody<T, D>, P> factory;
        private final int perPage;
        private final boolean isPerPageSent;
        private final Map<String, List<String>> firstQuery;
        private final URI firstUri;
        private final PageWalkGuard guard;
        private @Nullable PageRead<PageBody<T, D>> latest;
        private int itemsSeen;

        private Session(
                final HttpClientExecutor executor,
                final JsonCodec codec,
                final PaginationConfiguration pagination,
                final PageTarget target,
                final PageQuery query,
                final ListShape<?, T, D> shape,
                final NextPage<PageBody<T, D>> nextPage,
                final PageFactory<PageBody<T, D>, P> factory) {
            this.http = executor;
            this.codec = codec;
            this.target = target;
            this.query = query;
            this.shape = shape;
            this.nextPage = nextPage;
            this.factory = factory;
            this.perPage = boundPerPage(query, pagination, shape.maxPerPage());
            this.isPerPageSent = shape.isPerPageSent();
            this.firstQuery = queryValues(target.query(), query, perPage, isPerPageSent);
            this.firstUri = HttpUris.resolveApiPath(http.baseUri(), target.path(), firstQuery);
            this.guard = new PageWalkGuard(pagination.maxPages(), firstUri);
        }

        @Override
        public Optional<P> loadNext(final P current) throws IOException {
            return switch (nextPage.after(latest())) {
                case Next.End end -> {
                    logEnd(end.reason());
                    yield Optional.empty();
                }
                case Next.At at -> Optional.of(loadPage(at.uri(), current.pageCount()));
            };
        }

        @Override
        public void requireLatest(final P page) {
            if (page.pageCount() != latest().pageCount()) {
                throw new IllegalStateException(STALE_MESSAGE);
            }
        }

        private P fetchFirst() throws IOException {
            final HttpResponse response = http.execute(
                    HttpCall.get(target.path()).withQueryValues(firstQuery).withHeaders(target.overlayHeaders()));
            return toPage(response, firstUri, 1);
        }

        private P loadPage(final URI link, final int pageCount) throws IOException {
            guard.requireNext(link, pageCount);
            LOG.atDebug()
                    .setMessage("Loading page {} of {}")
                    .addArgument(pageCount + 1)
                    .addArgument(() -> HttpUris.describeSafe(link))
                    .log();
            final P page = toPage(execute(link), link, pageCount + 1);
            guard.markFollowed(link);
            return page;
        }

        private HttpResponse execute(final URI link) throws IOException {
            try {
                return http.execute(HttpCall.get(link).withHeaders(target.overlayHeaders()));
            } catch (final HttpOriginViolationException ex) {
                throw new PaginationException(outsideBaseMessage(link), ex);
            }
        }

        private P toPage(final HttpResponse response, final URI uri, final int pageCount) {
            final PageDecoder<T, D> decoder = shape.decoder();
            final PageBody<T, D> body = response.hasStatus(HttpStatus.NO_CONTENT)
                    ? decoder.noContent(response)
                    : decoder.decode(response, codec);
            itemsSeen += body.items().size();
            latest = new PageRead<>(
                    response, body, uri, pageCount, itemsSeen, query.firstPage(), perPage, this::resolve);
            return factory.create(body, this, pageCount);
        }

        private URI resolve(final Map<String, String> pageParameters) {
            final PageQuery pageQuery =
                    new PageQuery(pageParameters, query.perPage(), query.isNone(), query.firstPage());
            return HttpUris.resolveApiPath(
                    http.baseUri(), target.path(), queryValues(target.query(), pageQuery, perPage, isPerPageSent));
        }

        private PageRead<PageBody<T, D>> latest() {
            return requireNonNull(latest, "latest");
        }

        private String outsideBaseMessage(final URI link) {
            final String message = "Link rel=\"next\" is outside the API base URI: " + HttpUris.describeSafe(link);
            return PageLinks.differsOnlyByOrigin(http.baseUri(), link) ? message + HOST_HINT : message;
        }

        private void logEnd(final String reason) {
            LOG.atDebug()
                    .setMessage("No page after page {} of {}: {}")
                    .addArgument(latest().pageCount())
                    .addArgument(() -> HttpUris.describeSafe(firstUri))
                    .addArgument(reason)
                    .log();
        }
    }
}
