package io.github.piotr_janczukowicz.testsupport.enums;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.function.Function;
import org.junit.jupiter.api.Test;

public abstract class AbstractClosedEnumTest<E extends Enum<E>, W> extends AbstractEnumTest<E, W> {

    private final W unknown;

    protected AbstractClosedEnumTest(
            final Class<E> type, final Function<W, E> of, final Function<E, W> value, final W unknown) {
        super(type, of, value, null);
        this.unknown = requireNonNull(unknown, "unknown");
    }

    @Test
    protected final void of_shouldRefuse_whenTheValueIsUnknown() {
        final Throwable thrown = catchThrowable(() -> resolve(unknown));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }
}
