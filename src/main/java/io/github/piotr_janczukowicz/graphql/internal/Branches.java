package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The concrete types that the interface and union selectors of one schema can branch to, read by the generated
 * {@code on(type, selection)} methods.
 */
public final class Branches {

    private final Map<Class<?>, Branch> branchByType;
    private final Map<Class<?>, Set<Class<?>>> possibleTypes;

    private Branches(final Map<Class<?>, Branch> branchByType, final Map<Class<?>, Set<Class<?>>> possibleTypes) {
        this.branchByType = branchByType;
        this.possibleTypes = possibleTypes;
    }

    /**
     * Creates the table of one schema.
     *
     * @param branches the branch of each concrete selector type
     * @param possibleTypes the concrete selector types of each interface or union selector type
     * @return the table; both maps are copied
     */
    public static Branches of(final Map<Class<?>, Branch> branches, final Map<Class<?>, Set<Class<?>>> possibleTypes) {
        return new Branches(
                Map.copyOf(requireNonNull(branches, "branches")),
                Map.copyOf(requireNonNull(possibleTypes, "possibleTypes")));
    }

    /**
     * Reads the {@code ... on Type} fragment of an interface or union selection.
     *
     * @param cursor the cursor of the interface or union object
     * @param abstractType the selector type of the interface or union
     * @param type the selector type of the concrete type to branch to
     * @param selection reads the fields of the fragment and builds the result
     * @param <S> the selector type of the concrete type
     * @param <R extends @Nullable Object> the result type of the selection
     * @return the result, or {@code null} when the object in the response is another type
     * @throws IllegalArgumentException when {@code type} is not a possible type of {@code abstractType}
     */
    public <S, R extends @Nullable Object> @Nullable R on(
            final Cursor cursor, final Class<?> abstractType, final Class<S> type, final Function<S, R> selection) {
        requireNonNull(type, "type");
        requireNonNull(selection, "selection");
        final Branch branch = branchByType.get(type);
        if (branch == null
                || !possibleTypes.getOrDefault(abstractType, Set.of()).contains(type)) {
            throw new IllegalArgumentException(
                    type.getSimpleName() + " is not a possible type of " + abstractType.getSimpleName());
        }
        return cursor.branch(
                branch.typeName(),
                child -> selection.apply(type.cast(branch.factory().apply(child))));
    }
}
