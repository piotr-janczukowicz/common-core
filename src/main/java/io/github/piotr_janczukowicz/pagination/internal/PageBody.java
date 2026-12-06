package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.ListUtils;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What one page of a list decodes to.
 *
 * @param items the items of the page; a copy that cannot be changed
 * @param totalCount the total number of items the service reports, or {@code null} if it does not
 * @param detail what the service reports besides the items, or {@code null} if nothing
 * @param <T> type of an item
 * @param <D> type of the extra detail
 */
public record PageBody<T, D>(
        List<T> items,
        @Nullable Integer totalCount,
        @Nullable D detail) {

    public PageBody {
        items = ListUtils.copyOf(requireNonNull(items, "items"), "items");
    }

    /**
     * A body without items, total or detail.
     *
     * @return the empty body
     * @param <T> type of an item
     * @param <D> type of the extra detail
     */
    public static <T, D> PageBody<T, D> empty() {
        return new PageBody<>(List.of(), null, null);
    }
}
