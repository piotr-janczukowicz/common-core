package io.github.piotr_janczukowicz.testsupport.enums;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.function.Function;
import org.junit.jupiter.api.Test;

public abstract class AbstractClosedStringEnumTest<E extends Enum<E>> extends AbstractClosedEnumTest<E, String> {

    protected AbstractClosedStringEnumTest(
            final Class<E> type, final Function<String, E> of, final Function<E, String> value, final String unknown) {
        super(type, of, value, unknown);
    }

    @Test
    protected final void of_shouldRefuseNull_whenTheValueIsNull() {
        final Throwable thrown = catchThrowable(() -> resolve(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("value");
    }
}
