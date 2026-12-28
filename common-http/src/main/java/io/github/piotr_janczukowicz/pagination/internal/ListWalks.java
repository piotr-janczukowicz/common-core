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
import io.github.piotr_janczukowicz.pagination.PageWalk;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import io.github.piotr_janczukowicz.pagination.internal.NextPage.Next;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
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

    private static final String BINDING = "binding";
    private static final String REQUEST = "request";
    private static final String SHAPE = "shape";
    private static final String HOST_HINT = "; its scheme, host or port differs from the base URI: configure the client"
            + " with the host name the server answers with, which a proxy may change";
    private static final String STALE_MESSAGE =
            "this page is not the latest of its walk: a walk goes forward only, so advance from the page that "
                    + "next() returned last";

    private ListWalks() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Requests the first page of the list that a call names, after checking the call and the kind of the page request.
     * The call is checked first, then the kind, so a call that is refused is refused whatever the kind.
     *
     * @param executor sends the requests, with the credentials of the client
     * @param codec reads the body of each page
     * @param pagination the page size and the limit of pages
     * @param call the {@code GET} of the list, without a body; its query and headers apply to every page
     * @param kind the kind of the page request the caller made
     * @param hasPerPage whether that request names a page size
     * @param query the page to start at
     * @param shape what the list returns
     * @param next decides where the walk goes after a page
     * @param factory builds the page type of the service
     * @return the first page; the others are requested when they are asked for
     * @param <K> the enum of page request kinds of the service
     * @param <T> type of an item
     * @param <D> type of the extra detail of a page
     * @param <P> the page type
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code call} has no API path (checked first), is not a {@code GET} or has a
     *     body; otherwise if the shape does not accept the kind, or the request names a page size and the shape takes
     *     none; otherwise if the query names a page size above the maximum of the shape, or the query of the call
     *     already holds a parameter that the page query sets
     * @throws IOException if the request fails
     */
    public static <K extends Enum<K>, T, D, P extends AbstractPage<T, P>> P start(
            final HttpClientExecutor executor,
            final JsonCodec codec,
            final PaginationConfiguration pagination,
            final HttpCall call,
            final K kind,
            final boolean hasPerPage,
            final PageQuery query,
            final ListShape<K, T, D> shape,
            final NextPage<PageBody<T, D>> next,
            final PageFactory<PageBody<T, D>, P> factory)
            throws IOException {
        requireNonNull(shape, SHAPE);
        final PageTarget target = PageTarget.of(call);
        shape.requireSupported(kind, hasPerPage);
        return startAt(executor, codec, pagination, target, query, shape, next, factory);
    }

    /**
     * Requests the first page of the list that a call names, with the page that a service's request asks for. The call
     * is checked first, then the kind of the request, so a call that is refused is refused whatever the kind.
     *
     * @param executor sends the requests, with the credentials of the client
     * @param codec reads the body of each page
     * @param pagination the page size and the limit of pages
     * @param call the {@code GET} of the list, without a body; its query and headers apply to every page
     * @param request the page request the caller made
     * @param binding reads the kind, page size and page parameters of the request
     * @param shape what the list returns
     * @param next decides where the walk goes after a page
     * @param factory builds the page type of the service
     * @return the first page; the others are requested when they are asked for
     * @param <R> the page request type of the service
     * @param <K> the enum of page request kinds of the service
     * @param <T> type of an item
     * @param <D> type of the extra detail of a page
     * @param <P> the page type
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code call} has no API path (checked first), is not a {@code GET} or has a
     *     body; otherwise if the shape does not accept the kind of the request, or the request names a page size and
     *     the shape takes none; otherwise if the request names a page size above the maximum of the shape, starts below
     *     page one, or the query of the call already holds a parameter that the page query sets
     * @throws IOException if the request fails
     */
    public static <R, K extends Enum<K>, T, D, P extends AbstractPage<T, P>> P start(
            final HttpClientExecutor executor,
            final JsonCodec codec,
            final PaginationConfiguration pagination,
            final HttpCall call,
            final R request,
            final PageRequestBinding<R, K> binding,
            final ListShape<K, T, D> shape,
            final NextPage<PageBody<T, D>> next,
            final PageFactory<PageBody<T, D>, P> factory)
            throws IOException {
        requireNonNull(shape, SHAPE);
        final PageTarget target = PageTarget.of(call);
        requireNonNull(binding, BINDING);
        requireNonNull(request, REQUEST);
        shape.requireSupported(
                binding.kindOf(request), binding.pageSize(request).isPresent());
        return startAt(executor, codec, pagination, target, pageQuery(request, binding), shape, next, factory);
    }

    /**
     * The walk's view of a page request, with the parameters that name the page collected from a service's request.
     *
     * @param addQuery adds the query parameters that name the page, in the order they are sent
     * @param perPage the page size the request names, or empty if it names none
     * @param isNone whether the request asks for no paging, so that no page size is sent either
     * @param firstPage the number of the page the walk starts at, counted from one
     * @return the page query
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code firstPage} is below one
     */
    public static PageQuery pageQuery(
            final Consumer<Map<String, String>> addQuery,
            final OptionalInt perPage,
            final boolean isNone,
            final int firstPage) {
        requireNonNull(addQuery, "addQuery");
        final Map<String, String> parameters = new LinkedHashMap<>();
        addQuery.accept(parameters);
        return new PageQuery(parameters, perPage, isNone, firstPage);
    }

    /**
     * The walk's view of a service's page request.
     *
     * @param request the page request
     * @param binding reads the kind, page size, page parameters and first page of the request
     * @return the page query, which sends the page size under the parameter of the binding
     * @param <R> the page request type of the service
     * @param <K> the enum of page request kinds of the service
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the request starts below page one
     */
    public static <R, K extends Enum<K>> PageQuery pageQuery(final R request, final PageRequestBinding<R, K> binding) {
        requireNonNull(request, REQUEST);
        requireNonNull(binding, BINDING);
        final Map<String, String> parameters = new LinkedHashMap<>();
        binding.addQuery(request, parameters);
        return new PageQuery(
                parameters,
                binding.pageSize(request),
                binding.kindOf(request) == binding.none(),
                binding.firstPage(request),
                binding.pageSizeParameter());
    }

    /**
     * Checks the kind of a page request and adds its page parameters to a call that is sent once, not as a walk.
     *
     * @param call the call
     * @param kind the kind of the page request
     * @param none the kind of a request without paging, which every list accepts
     * @param kinds the kinds the endpoint accepts besides {@code none}
     * @param query the page to ask for
     * @param pagination the page size of a request that names none
     * @return new call
     * @param <K> the enum of page request kinds of the service
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the endpoint does not accept the kind, the request names a page size above
     *     {@value PaginationConfiguration#MAX_PER_PAGE}, or the query of the call already holds a parameter that the
     *     page query sets
     */
    public static <K extends Enum<K>> HttpCall pageParameters(
            final HttpCall call,
            final K kind,
            final K none,
            final Set<K> kinds,
            final PageQuery query,
            final PaginationConfiguration pagination) {
        requireNonNull(call, "call");
        ListShape.requireKind(kind, none, kinds);
        return withPageParameters(call, query, pagination);
    }

    /**
     * Checks the kind of a service's page request and adds its page parameters to a call that is sent once, not as a
     * walk.
     *
     * @param call the call
     * @param request the page request
     * @param binding reads the kind, page size and page parameters of the request
     * @param kinds the kinds the endpoint accepts besides the kind without paging
     * @param pagination the page size of a request that names none
     * @return new call
     * @param <R> the page request type of the service
     * @param <K> the enum of page request kinds of the service
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the endpoint does not accept the kind, the request names a page size above
     *     {@value PaginationConfiguration#MAX_PER_PAGE} or starts below page one, or the query of the call already
     *     holds a parameter that the page query sets
     */
    public static <R, K extends Enum<K>> HttpCall pageParameters(
            final HttpCall call,
            final R request,
            final PageRequestBinding<R, K> binding,
            final Set<K> kinds,
            final PaginationConfiguration pagination) {
        requireNonNull(request, REQUEST);
        requireNonNull(binding, BINDING);
        return pageParameters(
                call, binding.kindOf(request), binding.none(), kinds, pageQuery(request, binding), pagination);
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
    static HttpCall withPageParameters(
            final HttpCall call, final PageQuery query, final PaginationConfiguration pagination) {
        requireNonNull(call, "call");
        requireNonNull(query, "query");
        final int perPage = boundPerPage(query, pagination, PaginationConfiguration.MAX_PER_PAGE);
        return call.withQueryValues(queryValues(call.query(), query, perPage, true));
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
    static <T, D, P extends AbstractPage<T, P>> P startAt(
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
        requireNonNull(shape, SHAPE);
        requireNonNull(next, "next");
        requireNonNull(factory, "factory");
        return new Session<>(executor, codec, pagination, target, query, shape, next, factory).fetchFirst();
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
            parameters.put(query.pageSizeParameter(), String.valueOf(perPage));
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
        private final PageWalkGuard<URI> guard;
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
            this.guard = PageWalkGuard.forLinks(pagination.maxPages(), firstUri);
        }

        @Override
        public Optional<P> loadNext(final P current) throws IOException {
            return switch (nextPage.after(latest())) {
                case Next.End(final String reason) -> {
                    logEnd(reason);
                    yield Optional.empty();
                }
                case Next.At(final URI uri) -> Optional.of(loadPage(uri, current.pageCount()));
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
            final PageQuery pageQuery = new PageQuery(
                    pageParameters, query.perPage(), query.isNone(), query.firstPage(), query.pageSizeParameter());
            return HttpUris.resolveApiPath(
                    http.baseUri(), target.path(), queryValues(target.query(), pageQuery, perPage, isPerPageSent));
        }

        private PageRead<PageBody<T, D>> latest() {
            return requireNonNull(latest, "latest");
        }

        private String outsideBaseMessage(final URI link) {
            final String message = "The next page is outside the API base URI: " + HttpUris.describeSafe(link);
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
