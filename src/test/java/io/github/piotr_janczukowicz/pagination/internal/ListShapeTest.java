package io.github.piotr_janczukowicz.pagination.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.Kind;
import io.github.piotr_janczukowicz.test.model.TestItem;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

@UnitTest
class ListShapeTest {

    @Test
    void of_shouldKeepTheKindsAsGivenWithoutNone_whenCreated() {
        final ListShape<Kind, TestItem, Void> shape = WalkFixtures.shape();

        assertSoftly(softly -> {
            softly.assertThat(shape.allowedKinds()).containsExactly(Kind.PAGE);
            softly.assertThat(shape.isPerPageSent()).isTrue();
            softly.assertThat(shape.maxPerPage()).isEqualTo(PaginationConfiguration.MAX_PER_PAGE);
            softly.assertThat(shape.decoder()).isNotNull();
        });
    }

    @Test
    void of_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final PageDecoder<TestItem, Void> decoder = WalkFixtures.shape().decoder();

        final Throwable none = catchThrowable(() -> ListShape.of(null, Set.<Kind>of(), decoder, 10));
        final Throwable decoderless = catchThrowable(() -> ListShape.of(Kind.NONE, Set.<Kind>of(), null, 10));

        assertSoftly(softly -> {
            softly.assertThat(none).isInstanceOf(NullPointerException.class).hasMessageContaining("none");
            softly.assertThat(decoderless)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("decoder");
        });
    }

    @Test
    void of_shouldRefuse_whenTheMaximumPageSizeIsOutsideTheRange() {
        final PageDecoder<TestItem, Void> decoder = WalkFixtures.shape().decoder();

        final Throwable thrown = catchThrowable(() -> ListShape.of(Kind.NONE, Set.<Kind>of(), decoder, 101));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxPerPage");
    }

    @Test
    void requireSupported_shouldAccept_whenTheKindIsAllowedOrNone() {
        final ListShape<Kind, TestItem, Void> shape = WalkFixtures.shape();

        final Throwable allowed = catchThrowable(() -> shape.requireSupported(Kind.PAGE, true));
        final Throwable none = catchThrowable(() -> shape.requireSupported(Kind.NONE, false));

        assertSoftly(softly -> {
            softly.assertThat(allowed).isNull();
            softly.assertThat(none).isNull();
        });
    }

    @Test
    void requireSupported_shouldNameTheKindAndTheAcceptedOnes_whenTheKindIsNotAllowed() {
        final ListShape<Kind, TestItem, Void> shape = WalkFixtures.shape();

        final Throwable thrown = catchThrowable(() -> shape.requireSupported(Kind.CURSOR, false));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("unsupported pagination request: this list does not accept a CURSOR page request;"
                        + " it accepts [NONE, PAGE]");
    }

    @Test
    void requireSupported_shouldRefuseAPageSize_whenTheShapeSendsNone() {
        final ListShape<Kind, TestItem, Void> shape = WalkFixtures.shape().withoutPerPage();

        final Throwable thrown = catchThrowable(() -> shape.requireSupported(Kind.PAGE, true));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("unsupported pagination request: this list does not accept a page size");
    }

    @Test
    void requireSupported_shouldAccept_whenTheShapeSendsNoPageSizeAndTheRequestNamesNone() {
        final ListShape<Kind, TestItem, Void> shape = WalkFixtures.shape().withoutPerPage();

        final Throwable thrown = catchThrowable(() -> shape.requireSupported(Kind.PAGE, false));

        assertThat(thrown).isNull();
    }

    @Test
    void withoutPerPage_shouldKeepTheOtherSettings_whenCalled() {
        final ListShape<Kind, TestItem, Void> shape =
                WalkFixtures.shape().withMaxPerPage(20).withoutPerPage();

        assertSoftly(softly -> {
            softly.assertThat(shape.isPerPageSent()).isFalse();
            softly.assertThat(shape.maxPerPage()).isEqualTo(20);
            softly.assertThat(shape.allowedKinds()).containsExactly(Kind.PAGE);
        });
    }

    @Test
    void withMaxPerPage_shouldRefuse_whenTheMaximumIsBelowOne() {
        final ListShape<Kind, TestItem, Void> shape = WalkFixtures.shape();

        final Throwable thrown = catchThrowable(() -> shape.withMaxPerPage(0));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxPerPage");
    }

    @Test
    void requireKind_shouldRefuse_whenTheKindIsNotAllowed() {
        final Set<Kind> allowed = EnumSet.of(Kind.PAGE);

        final Throwable thrown = catchThrowable(() -> ListShape.requireKind(Kind.CURSOR, Kind.NONE, allowed));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("CURSOR");
    }

    @Test
    void requireKind_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final Set<Kind> allowed = Set.of();

        final Throwable kind = catchThrowable(() -> ListShape.requireKind(null, Kind.NONE, allowed));
        final Throwable none = catchThrowable(() -> ListShape.requireKind(Kind.PAGE, null, allowed));
        final Throwable set = catchThrowable(() -> ListShape.requireKind(Kind.PAGE, Kind.NONE, null));

        assertSoftly(softly -> {
            softly.assertThat(kind).isInstanceOf(NullPointerException.class).hasMessageContaining("kind");
            softly.assertThat(none).isInstanceOf(NullPointerException.class).hasMessageContaining("none");
            softly.assertThat(set).isInstanceOf(NullPointerException.class).hasMessageContaining("allowed");
        });
    }
}
