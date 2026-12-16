package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaderNames;
import io.github.piotr_janczukowicz.pagination.internal.NextPage.Next;
import java.net.URI;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The rules that decide where a walk goes after a page. */
public final class NextPages {

    private static final Logger LOG = LoggerFactory.getLogger(NextPages.class);

    private static final String NO_NEXT_LINK = "the Link header has no rel=\"next\"";

    private NextPages() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Follows the {@code Link} header: the {@code rel="next"} link of the response, resolved against the URI the page
     * was read from, and the end of the walk when the header is missing or has no such link.
     *
     * @return the rule
     * @param <B> the decoded body of a page
     */
    public static <B> NextPage<B> link() {
        return read -> read.response()
                .header(HttpHeaderNames.LINK)
                .map(header -> linkIn(header, read))
                .orElseGet(() -> Next.end("there is no Link header"));
    }

    /**
     * Follows the {@code Link} header as {@link #link()} does. A response with no {@code Link} header at all falls back
     * to a header that names the number of the next page, for a server that may leave the {@code Link} header out: the
     * next page is the URI of the page just read with the page parameter set to that number, so every other parameter
     * of that URI, including one that the server added to a followed link, is kept. A response with a {@code Link}
     * header and no {@code rel="next"} is the last page even if the number header names one, and that is logged as a
     * warning.
     *
     * @param header the name of the header that holds the number of the next page
     * @param pageParameter the name of the query parameter that holds the page number
     * @return the rule
     * @param <B> the decoded body of a page
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <B> NextPage<B> linkThenHeader(final String header, final String pageParameter) {
        requireNonNull(header, "header");
        requireNonNull(pageParameter, "pageParameter");
        return read -> {
            final OptionalInt page = read.response().headers().getInt(header);
            final boolean hasNextPage = page.isPresent() && page.getAsInt() > 0;
            final Optional<String> linkHeader = read.response().header(HttpHeaderNames.LINK);
            if (linkHeader.isPresent()) {
                final Next next = linkIn(linkHeader.get(), read);
                if (next instanceof Next.End && hasNextPage) {
                    warnNextPageIsNamed(read, header, page.getAsInt());
                }
                return next;
            }
            if (!hasNextPage) {
                return Next.end("there is no Link header and " + header + " names no page");
            }
            return Next.at(PageLinks.withQueryParameter(read.uri(), pageParameter, String.valueOf(page.getAsInt())));
        };
    }

    /**
     * Follows the next page that the decoded body names. The URI read from the body is resolved against the URI the
     * page was read from; the walk refuses it, as it refuses a {@code Link}, when it leaves the API base URI or names a
     * page that was already followed.
     *
     * @param next reads the URI of the next page from the body; {@code null} means the body names none and the walk
     *     ends
     * @return the rule
     * @param <B> the decoded body of a page
     * @throws NullPointerException if {@code next} is {@code null}
     */
    public static <B> NextPage<B> bodyLink(final Function<B, @Nullable URI> next) {
        requireNonNull(next, "next");
        return read -> {
            final URI uri = next.apply(read.body());
            return uri == null ? Next.end("the body names no next page") : Next.at(PageLinks.absolute(read.uri(), uri));
        };
    }

    /**
     * Follows the offset of the next page that the decoded body names: the next page is the URI of the page just read
     * with the offset parameter set to that offset, so every other parameter of that URI, the page size included, is
     * kept. The walk ends when the body marks the last page, and otherwise when it names no next offset.
     *
     * @param isLastPage whether the body marks the last page
     * @param nextOffset reads the offset of the next page from the body, or an empty value when it names none
     * @param offsetParameter the name of the query parameter that holds the offset
     * @return the rule
     * @param <B> the decoded body of a page
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <B> NextPage<B> bodyOffset(
            final Predicate<B> isLastPage, final Function<B, OptionalInt> nextOffset, final String offsetParameter) {
        requireNonNull(isLastPage, "isLastPage");
        requireNonNull(nextOffset, "nextOffset");
        requireNonNull(offsetParameter, "offsetParameter");
        return read -> {
            if (isLastPage.test(read.body())) {
                return Next.end("the body marks the last page");
            }
            final OptionalInt offset = nextOffset.apply(read.body());
            return offset.isPresent()
                    ? Next.at(PageLinks.withQueryParameter(
                            read.uri(), offsetParameter, String.valueOf(offset.getAsInt())))
                    : Next.end("the body names no next offset");
        };
    }

    /**
     * Ends the walk once the pages read, counted from the first page the walk started at, hold {@code maxResults}
     * results, and otherwise defers to {@code rule}.
     *
     * @param maxResults the number of results after which the service returns no more
     * @param rule decides while the cap is not reached
     * @return the rule
     * @param <B> the decoded body of a page
     * @throws NullPointerException if {@code rule} is {@code null}
     * @throws IllegalArgumentException if {@code maxResults} is below one
     */
    public static <B> NextPage<B> upTo(final int maxResults, final NextPage<B> rule) {
        requireAtLeast(maxResults, 1, "maxResults");
        requireNonNull(rule, "rule");
        return read -> {
            final long reached = (long) (read.firstPage() - 1) * read.perPage() + read.itemsSeen();
            return reached >= maxResults ? Next.end("the result cap is reached") : rule.after(read);
        };
    }

    private static <B> Next linkIn(final String header, final PageRead<B> read) {
        return LinkHeader.parse(header)
                .next()
                .map(link -> Next.at(PageLinks.absolute(read.uri(), link)))
                .orElseGet(() -> Next.end(NO_NEXT_LINK));
    }

    private static <B> void warnNextPageIsNamed(final PageRead<B> read, final String header, final int page) {
        LOG.atWarn()
                .setMessage(
                        "The Link header of page {} has no rel=\"next\" but {} names page {}: the list ends here, so"
                                + " check whether a proxy rewrote the Link header")
                .addArgument(read.pageCount())
                .addArgument(header)
                .addArgument(page)
                .log();
    }
}
