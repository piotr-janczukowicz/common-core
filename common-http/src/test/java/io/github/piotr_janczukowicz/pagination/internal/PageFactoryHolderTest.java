package io.github.piotr_janczukowicz.pagination.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

@UnitTest
class PageFactoryHolderTest {

    @Test
    void get_shouldReturnTheRegisteredFactory_whenOneIsRegistered() {
        final AtomicInteger initializations = new AtomicInteger();
        final PageFactoryHolder<String> holder = new PageFactoryHolder<>(initializations::incrementAndGet);
        holder.register("f");

        final String factory = holder.get();

        assertSoftly(softly -> {
            softly.assertThat(factory).isEqualTo("f");
            softly.assertThat(initializations).hasValue(0);
        });
    }

    @Test
    void get_shouldRunTheInitializer_whenNothingIsRegistered() {
        final AtomicInteger initializations = new AtomicInteger();
        final PageFactoryHolder<String>[] holder = newHolderArray();
        holder[0] = new PageFactoryHolder<>(() -> {
            initializations.incrementAndGet();
            holder[0].register("f");
        });

        final String factory = holder[0].get();

        assertSoftly(softly -> {
            softly.assertThat(factory).isEqualTo("f");
            softly.assertThat(initializations).hasValue(1);
        });
    }

    @Test
    void get_shouldRunTheInitializerOnce_whenCalledTwice() {
        final AtomicInteger initializations = new AtomicInteger();
        final PageFactoryHolder<String>[] holder = newHolderArray();
        holder[0] = new PageFactoryHolder<>(() -> {
            initializations.incrementAndGet();
            holder[0].register("f");
        });

        holder[0].get();
        holder[0].get();

        assertThat(initializations).hasValue(1);
    }

    @Test
    void get_shouldThrow_whenTheInitializerRegistersNothing() {
        final PageFactoryHolder<String> holder = new PageFactoryHolder<>(() -> {});

        final Throwable thrown = catchThrowable(holder::get);

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("no page factory is registered");
    }

    @Test
    void register_shouldRefuseNull_whenTheFactoryIsNull() {
        final PageFactoryHolder<String> holder = new PageFactoryHolder<>(() -> {});

        final Throwable thrown = catchThrowable(() -> holder.register(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("factory");
    }

    @Test
    void constructor_shouldRefuseNull_whenTheInitializerIsNull() {
        final Throwable thrown = catchThrowable(() -> new PageFactoryHolder<String>(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("initializePageType");
    }

    @SuppressWarnings("unchecked")
    private static PageFactoryHolder<String>[] newHolderArray() {
        return new PageFactoryHolder[1];
    }
}
