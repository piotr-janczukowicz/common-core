package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;

/**
 * Holds the factory that a page type registers when it is initialized. The initializer comes from the module that owns
 * the page type, because only that module can initialize it.
 *
 * @param <F> the type of the factory
 */
public final class PageFactoryHolder<F> {

    private final AtomicReference<@Nullable F> factory = new AtomicReference<>();
    private final Runnable initializePageType;

    /**
     * Creates an empty holder.
     *
     * @param initializePageType initializes the page type so that it registers its factory; run when {@link #get()}
     *     finds no factory
     * @throws NullPointerException if {@code initializePageType} is {@code null}
     */
    public PageFactoryHolder(final Runnable initializePageType) {
        this.initializePageType = requireNonNull(initializePageType, "initializePageType");
    }

    /**
     * Registers the factory, replacing an earlier one.
     *
     * @param factory builds a page
     * @throws NullPointerException if {@code factory} is {@code null}
     */
    public void register(final F factory) {
        this.factory.set(requireNonNull(factory, "factory"));
    }

    /**
     * Returns the registered factory; runs the initializer first when none is registered.
     *
     * @return the factory
     * @throws IllegalStateException if the initializer registers no factory
     */
    public F get() {
        if (factory.get() == null) {
            initializePageType.run();
        }
        final F registered = factory.get();
        if (registered == null) {
            throw new IllegalStateException("no page factory is registered");
        }
        return registered;
    }
}
