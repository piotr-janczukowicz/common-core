package io.github.piotr_janczukowicz.graphql.internal;

final class CursorPlanner {

    static final OperationPlanner<Cursor, Cursor> PLANNER = OperationPlanner.of(cursor -> cursor, cursor -> cursor);

    private CursorPlanner() {}
}
