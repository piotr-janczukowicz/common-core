package io.github.piotr_janczukowicz.graphql;

import io.github.piotr_janczukowicz.util.ListUtils;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One page of a GraphQL connection.
 *
 * <p>To read the next page, ask for the same connection with {@code Paging.first(n).after(page.endCursor())}.
 *
 * @param items the items of this page, without the {@code null} entries a server sends for items the caller may not
 *     see; an item can still be {@code null} when the caller's own selection returns {@code null} for it
 * @param hasNext whether more items follow this page
 * @param endCursor the cursor of the last item of this page, to continue after it; {@code null} when there is none
 * @param <R extends @Nullable Object> the item type the caller's selection builds
 */
public record Connection<R extends @Nullable Object>(
        List<R> items, boolean hasNext, @Nullable String endCursor) {

    public Connection {
        items = ListUtils.copyOf(items, "items");
    }
}
