package io.github.piotr_janczukowicz.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@UnitTest
class AbstractPageTest {

    @Test
    void constructor_shouldExposeWhatItWasGiven_whenArgumentsAreValid() {
        final FakeWalk walk = new FakeWalk(List.of());

        final SamplePage page = walk.first(List.of("a", "b"), 7);

        assertSoftly(softly -> {
            softly.assertThat(page.items()).containsExactly("a", "b");
            softly.assertThat(page.totalCount()).isEqualTo(7);
            softly.assertThat(page.pageCount()).isEqualTo(1);
        });
    }

    @Test
    void constructor_shouldCopyTheItems_whenTheListIsChangedLater() {
        final List<String> source = new ArrayList<>(List.of("a"));
        final SamplePage page = new SamplePage(source, null, new FakeWalk(List.of()), 1);

        source.add("b");

        assertThat(page.items()).containsExactly("a");
    }

    @Test
    void constructor_shouldKeepNoTotal_whenTotalIsNull() {
        final SamplePage page = new FakeWalk(List.of()).first(List.of(), null);

        assertThat(page.totalCount()).isNull();
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenItemsAreNull() {
        final Throwable thrown = catchThrowable(() -> new SamplePage(null, null, new FakeWalk(List.of()), 1));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("items");
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenWalkIsNull() {
        final Throwable thrown = catchThrowable(() -> new SamplePage(List.of(), null, null, 1));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("walk");
    }

    @Test
    void constructor_shouldThrowIllegalArgumentException_whenPageCountIsBelowOne() {
        final Throwable thrown = catchThrowable(() -> new SamplePage(List.of(), null, new FakeWalk(List.of()), 0));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("pageCount");
    }

    @Test
    void next_shouldReturnTheFollowingPage_whenTheWalkHasOne() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("c")));
        final SamplePage first = walk.first(List.of("a"), null);

        final Optional<SamplePage> next = first.next();

        assertSoftly(softly -> {
            softly.assertThat(next).isPresent();
            softly.assertThat(next.orElseThrow().items()).containsExactly("c");
            softly.assertThat(next.orElseThrow().pageCount()).isEqualTo(2);
        });
    }

    @Test
    void next_shouldReturnEmpty_whenThisIsTheLastPage() throws IOException {
        final SamplePage first = new FakeWalk(List.of()).first(List.of("a"), null);

        assertThat(first.next()).isEmpty();
    }

    @Test
    void next_shouldThrowIllegalStateException_whenTheWalkMovedPastThePage() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));
        final SamplePage first = walk.first(List.of("a"), null);
        first.next();

        final Throwable thrown = catchThrowable(first::next);

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("latest");
    }

    @Test
    void all_shouldReadEveryPage_whenTheWalkHasMore() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b"), List.of("c")));

        final List<String> all = walk.first(List.of("a"), null).all();

        assertThat(all).containsExactly("a", "b", "c");
    }

    @Test
    void all_shouldThrowBeforeLoadingAnything_whenTheWalkMovedPastThePage() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b"), List.of("c")));
        final SamplePage first = walk.first(List.of("a"), null);
        first.all();
        final int loadsBefore = walk.loads.get();

        final Throwable thrown = catchThrowable(first::all);

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class);
            softly.assertThat(walk.loads).hasValue(loadsBefore);
        });
    }

    @Test
    void stream_shouldYieldTheItemsOfEveryPage_whenTheWalkHasMore() {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));

        final List<String> items = walk.first(List.of("a"), null).stream().toList();

        assertThat(items).containsExactly("a", "b");
    }

    @Test
    void stream_shouldThrowIllegalStateException_whenTheWalkMovedPastThePage() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));
        final SamplePage first = walk.first(List.of("a"), null);
        first.next();

        final Throwable thrown = catchThrowable(first::stream);

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void pages_shouldYieldEveryPageAsItsOwnType_whenTheWalkHasMore() {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));

        final List<SamplePage> pages = walk.first(List.of("a"), null).pages().toList();

        assertThat(pages).extracting(SamplePage::pageCount).containsExactly(1, 2);
    }

    @Test
    void pages_shouldThrowIllegalStateException_whenTheWalkMovedPastThePage() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));
        final SamplePage first = walk.first(List.of("a"), null);
        first.next();

        final Throwable thrown = catchThrowable(first::pages);

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void forEachPage_shouldVisitEveryPage_whenTheWalkHasMore() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));
        final List<Integer> counts = new ArrayList<>();

        walk.first(List.of("a"), null).forEachPage(page -> counts.add(page.pageCount()));

        assertThat(counts).containsExactly(1, 2);
    }

    @Test
    void forEachPage_shouldThrowIllegalStateException_whenTheWalkMovedPastThePage() throws IOException {
        final FakeWalk walk = new FakeWalk(List.of(List.of("b")));
        final SamplePage first = walk.first(List.of("a"), null);
        first.next();

        final Throwable thrown = catchThrowable(() -> first.forEachPage(page -> {}));

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void forEachPage_shouldThrowNullPointerException_whenConsumerIsNull() {
        final SamplePage first = new FakeWalk(List.of()).first(List.of("a"), null);

        final Throwable thrown = catchThrowable(() -> first.forEachPage(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("consumer");
    }

    private static final class SamplePage extends AbstractPage<String, SamplePage> {

        SamplePage(
                final List<String> items,
                final @Nullable Integer totalCount,
                final PageWalk<SamplePage> walk,
                final int pageCount) {
            super(items, totalCount, walk, pageCount);
        }

        @Override
        protected SamplePage self() {
            return this;
        }
    }

    private static final class FakeWalk implements PageWalk<SamplePage> {

        private final List<List<String>> following;
        private final AtomicInteger loads = new AtomicInteger();
        private int latest = 1;

        FakeWalk(final List<List<String>> following) {
            this.following = following;
        }

        SamplePage first(final List<String> items, final @Nullable Integer totalCount) {
            return new SamplePage(items, totalCount, this, 1);
        }

        @Override
        public Optional<SamplePage> loadNext(final SamplePage current) {
            if (current.pageCount() > following.size()) {
                return Optional.empty();
            }
            loads.incrementAndGet();
            latest = current.pageCount() + 1;
            return Optional.of(new SamplePage(following.get(current.pageCount() - 1), null, this, latest));
        }

        @Override
        public void requireLatest(final SamplePage page) {
            if (page.pageCount() != latest) {
                throw new IllegalStateException("this page is not the latest of its walk");
            }
        }
    }
}
