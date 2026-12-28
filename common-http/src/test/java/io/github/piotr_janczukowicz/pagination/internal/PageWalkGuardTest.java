package io.github.piotr_janczukowicz.pagination.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.net.URI;
import org.junit.jupiter.api.Test;

@UnitTest
class PageWalkGuardTest {

    private static final URI FIRST = URI.create("https://api.example.test/items?per_page=20&page=1");
    private static final URI SECOND = URI.create("https://api.example.test/items?per_page=20&page=2");

    @Test
    void requireNext_shouldAccept_whenLinkIsNew() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, FIRST);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(SECOND, 1));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNext_shouldThrowLoop_whenLinkPointsBackAtTheFirstRequest() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, FIRST);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(FIRST, 1));

        assertThat(thrown).isInstanceOf(PaginationLoopException.class).hasMessageContaining("1 page(s)");
    }

    @Test
    void requireNext_shouldThrowLoop_whenLinkWasFollowedBefore() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, FIRST);
        guard.markFollowed(SECOND);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(SECOND, 2));

        assertThat(thrown).isInstanceOf(PaginationLoopException.class);
    }

    @Test
    void requireNext_shouldTreatQueryParametersInAnotherOrderAsTheSamePage_whenTheQueryIsInAnotherOrder() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, FIRST);
        final URI reordered = URI.create("https://api.example.test/items?page=1&per_page=20");

        final Throwable thrown = catchThrowable(() -> guard.requireNext(reordered, 1));

        assertThat(thrown).isInstanceOf(PaginationLoopException.class);
    }

    @Test
    void requireNext_shouldNotCountALinkAsFollowed_whenItWasOnlyChecked() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, FIRST);
        guard.requireNext(SECOND, 1);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(SECOND, 1));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNext_shouldThrowLimit_whenMaxPagesWereRead() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(2, FIRST);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(SECOND, 2));

        assertThat(thrown)
                .isInstanceOfSatisfying(
                        PaginationLimitExceededException.class,
                        limit -> assertSoftly(softly -> {
                            softly.assertThat(limit.maxPages()).isEqualTo(2);
                            softly.assertThat(limit.pageCount()).isEqualTo(2);
                        }));
    }

    @Test
    void requireNext_shouldAccept_whenFewerThanMaxPagesWereRead() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(2, FIRST);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(SECOND, 1));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNext_shouldCheckTheLimitBeforeTheLoop_whenBothApply() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(1, FIRST);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(FIRST, 1));

        assertThat(thrown).isInstanceOf(PaginationLimitExceededException.class);
    }

    @Test
    void requireNext_shouldNotQuoteTheQuery_whenLoopIsReported() {
        final URI link = URI.create("https://api.example.test/items?token=secret");
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, link);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(link, 1));

        assertThat(thrown).isInstanceOf(PaginationLoopException.class).hasMessageNotContaining("secret");
    }

    @Test
    void requireNext_shouldThrowLoop_whenLinkWithoutQueryRepeats() {
        final URI link = URI.create("https://api.example.test/items/next");
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, FIRST);
        guard.markFollowed(link);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(link, 2));

        assertThat(thrown).isInstanceOf(PaginationLoopException.class);
    }

    @Test
    void requireNext_shouldNotConfuseLinksThatDifferOnlyByQuery_whenOneHasNone() {
        final PageWalkGuard<URI> guard = PageWalkGuard.forLinks(null, URI.create("https://api.example.test/items"));

        final Throwable thrown = catchThrowable(() -> guard.requireNext(SECOND, 1));

        assertThat(thrown).isNull();
    }

    @Test
    void constructor_shouldRefuse_whenMaxPagesBelowOne() {
        final Throwable thrown = catchThrowable(() -> PageWalkGuard.forLinks(0, FIRST));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requireNext_shouldThrowLoopWithGivenMessage_whenKeyIdentityWasFollowed() {
        final PageWalkGuard<String> guard =
                PageWalkGuard.of(null, String::toLowerCase, (cursor, pageCount) -> cursor + " after " + pageCount);
        guard.markFollowed("ABC");

        final Throwable thrown = catchThrowable(() -> guard.requireNext("abc", 3));

        assertThat(thrown).isInstanceOf(PaginationLoopException.class).hasMessage("abc after 3");
    }

    @Test
    void requireNext_shouldAcceptKey_whenIdentityWasNotFollowed() {
        final PageWalkGuard<String> guard = PageWalkGuard.of(null, String::toLowerCase, (cursor, pageCount) -> cursor);
        guard.markFollowed("abc");

        final Throwable thrown = catchThrowable(() -> guard.requireNext("def", 1));

        assertThat(thrown).isNull();
    }

    @Test
    void of_shouldThrowNullPointerException_whenIdentityIsNull() {
        final Throwable thrown = catchThrowable(() -> PageWalkGuard.<String>of(null, null, (cursor, count) -> cursor));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("identity");
    }

    @Test
    void of_shouldThrowNullPointerException_whenLoopMessageIsNull() {
        final Throwable thrown = catchThrowable(() -> PageWalkGuard.<String>of(null, key -> key, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("loopMessage");
    }

    @Test
    void of_shouldThrowIllegalArgumentException_whenMaxPagesBelowOne() {
        final Throwable thrown =
                catchThrowable(() -> PageWalkGuard.<String>of(0, key -> key, (cursor, count) -> cursor));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requireWithinLimit_shouldThrowLimit_whenMaxPagesWereRead() {
        final PageWalkGuard<String> guard = PageWalkGuard.of(2, key -> key, (cursor, count) -> cursor);

        final Throwable thrown = catchThrowable(() -> guard.requireWithinLimit(2));

        assertThat(thrown).isInstanceOf(PaginationLimitExceededException.class);
    }

    @Test
    void requireWithinLimit_shouldAccept_whenThereIsNoLimit() {
        final PageWalkGuard<String> guard = PageWalkGuard.of(null, key -> key, (cursor, count) -> cursor);

        final Throwable thrown = catchThrowable(() -> guard.requireWithinLimit(1_000));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNext_shouldThrowNullPointerException_whenKeyIsNull() {
        final PageWalkGuard<String> guard = PageWalkGuard.of(null, key -> key, (cursor, count) -> cursor);

        final Throwable thrown = catchThrowable(() -> guard.requireNext(null, 1));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("key");
    }

    @Test
    void markFollowed_shouldThrowNullPointerException_whenKeyIsNull() {
        final PageWalkGuard<String> guard = PageWalkGuard.of(null, key -> key, (cursor, count) -> cursor);

        final Throwable thrown = catchThrowable(() -> guard.markFollowed(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("key");
    }

    @Test
    void forLinks_shouldThrowNullPointerException_whenFirstRequestIsNull() {
        final Throwable thrown = catchThrowable(() -> PageWalkGuard.forLinks(null, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("firstRequest");
    }
}
