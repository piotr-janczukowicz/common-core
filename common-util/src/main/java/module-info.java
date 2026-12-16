// The modules that get the internal package are not on this module's path.
module common.util {
    requires static org.jspecify;

    exports io.github.piotr_janczukowicz.annotation;
    exports io.github.piotr_janczukowicz.util;
    exports io.github.piotr_janczukowicz.util.internal to
            common.graphql,
            common.http,
            common.webhook;
}
