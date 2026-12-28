// The modules that get the internal package are not on this module's path.
module common.webhook {
    requires transitive common.json;
    requires org.slf4j;
    requires static org.jspecify;

    exports io.github.piotr_janczukowicz.webhook.internal to
            io.github.piotr_janczukowicz.bitbucketcloudwebhook,
            io.github.piotr_janczukowicz.githubwebhook,
            io.github.piotr_janczukowicz.gitlabwebhook;
}
