// The modules that get the internal package are not on this module's path.
module common.json {
    requires transitive common.util;
    requires transitive tools.jackson.databind;
    requires org.slf4j;
    requires static org.jspecify;

    exports io.github.piotr_janczukowicz.json;
    exports io.github.piotr_janczukowicz.json.jackson;
    exports io.github.piotr_janczukowicz.json.jackson.internal to
            common.graphql,
            io.github.piotr_janczukowicz.bitbucketclient,
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubgraphqlclient,
            io.github.piotr_janczukowicz.githubwebhook,
            io.github.piotr_janczukowicz.gitlabclient;
    exports io.github.piotr_janczukowicz.json.jackson.module.datetime to
            common.webhook;
    exports io.github.piotr_janczukowicz.json.jackson.module.immutable;
    exports io.github.piotr_janczukowicz.json.jackson.module.optionalnull;
    exports io.github.piotr_janczukowicz.json.jackson.module.valueunion;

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
