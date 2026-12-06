// The modules that get the internal package are not on this module's path.
module common.core {
    requires transitive tools.jackson.databind;
    requires okhttp3;
    requires okio;
    requires org.slf4j;
    requires static org.jspecify;

    exports io.github.piotr_janczukowicz.annotation;
    exports io.github.piotr_janczukowicz.graphql;
    exports io.github.piotr_janczukowicz.graphql.internal to
            io.github.piotr_janczukowicz.githubgraphqlclient,
            io.github.piotr_janczukowicz.gitlabgraphqlclient;
    exports io.github.piotr_janczukowicz.pagination;
    exports io.github.piotr_janczukowicz.pagination.internal to
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.gitlabclient;
    exports io.github.piotr_janczukowicz.util;
    exports io.github.piotr_janczukowicz.json;
    exports io.github.piotr_janczukowicz.json.jackson;
    exports io.github.piotr_janczukowicz.json.jackson.internal to
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubgraphqlclient,
            io.github.piotr_janczukowicz.githubwebhook,
            io.github.piotr_janczukowicz.gitlabclient;
    exports io.github.piotr_janczukowicz.json.jackson.module.immutable;
    exports io.github.piotr_janczukowicz.json.jackson.module.optionalnull;
    exports io.github.piotr_janczukowicz.json.jackson.module.valueunion;
    exports io.github.piotr_janczukowicz.http;
    exports io.github.piotr_janczukowicz.http.client;
    exports io.github.piotr_janczukowicz.http.client.authentication;
    exports io.github.piotr_janczukowicz.http.client.internal to
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubrestclient,
            io.github.piotr_janczukowicz.gitlabclient,
            io.github.piotr_janczukowicz.gitlabrestclient;
    exports io.github.piotr_janczukowicz.http.internal to
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubrestclient,
            io.github.piotr_janczukowicz.gitlabclient,
            io.github.piotr_janczukowicz.gitlabrestclient;
    exports io.github.piotr_janczukowicz.http.transport;
    exports io.github.piotr_janczukowicz.http.uri;
    exports io.github.piotr_janczukowicz.uri to
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubrestclient,
            io.github.piotr_janczukowicz.gitlabclient,
            io.github.piotr_janczukowicz.gitlabrestclient;
    exports io.github.piotr_janczukowicz.webhook.internal to
            io.github.piotr_janczukowicz.githubwebhook,
            io.github.piotr_janczukowicz.gitlabwebhook;

    opens io.github.piotr_janczukowicz.json to
            tools.jackson.databind;
    opens io.github.piotr_janczukowicz.json.jackson to
            tools.jackson.databind;
    opens io.github.piotr_janczukowicz.json.jackson.module.immutable to
            tools.jackson.databind;
    opens io.github.piotr_janczukowicz.json.jackson.module.optionalnull to
            tools.jackson.databind;
    opens io.github.piotr_janczukowicz.json.jackson.module.valueunion to
            tools.jackson.databind;
}
