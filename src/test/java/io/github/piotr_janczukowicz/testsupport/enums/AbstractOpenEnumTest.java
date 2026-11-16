package io.github.piotr_janczukowicz.testsupport.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.function.Function;
import org.junit.jupiter.api.Test;

public abstract class AbstractOpenEnumTest<E extends Enum<E>, W> extends AbstractEnumTest<E, W> {

    private final W unknown;
    private final E unrecognized;

    protected AbstractOpenEnumTest(
            final Class<E> type,
            final Function<W, E> of,
            final Function<E, W> value,
            final W unknown,
            final E unrecognized) {
        super(type, of, value, unrecognized);
        this.unknown = unknown;
        this.unrecognized = unrecognized;
    }

    @Test
    protected final void of_shouldReturnUnrecognized_whenTheValueIsUnknown() {
        final E decoded = resolve(unknown);

        assertThat(decoded).isEqualTo(unrecognized);
    }
}
