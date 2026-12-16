// The modules that get the internal package are not on this module's path.
module common.graphql {
    requires transitive common.http;
    requires org.slf4j;
    requires static org.jspecify;

    exports io.github.piotr_janczukowicz.graphql;
    exports io.github.piotr_janczukowicz.graphql.internal to
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubgraphqlclient,
            io.github.piotr_janczukowicz.gitlabgraphqlclient;
}
