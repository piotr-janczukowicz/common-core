// The modules that get the internal package are not on this module's path.
module common.http {
    requires transitive common.json;
    requires okhttp3;
    requires okio;
    requires org.slf4j;
    requires static org.jspecify;

    exports io.github.piotr_janczukowicz.http;
    exports io.github.piotr_janczukowicz.http.client;
    exports io.github.piotr_janczukowicz.http.client.authentication;
    exports io.github.piotr_janczukowicz.http.client.internal to
            io.github.piotr_janczukowicz.bitbucketclient,
            io.github.piotr_janczukowicz.bitbucketcloudrestclient,
            io.github.piotr_janczukowicz.bitbucketdatacenterrestclient,
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubrestclient,
            io.github.piotr_janczukowicz.gitlabclient,
            io.github.piotr_janczukowicz.gitlabrestclient;
    exports io.github.piotr_janczukowicz.http.internal to
            io.github.piotr_janczukowicz.bitbucketclient,
            io.github.piotr_janczukowicz.bitbucketcloudrestclient,
            io.github.piotr_janczukowicz.bitbucketdatacenterrestclient,
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubrestclient,
            io.github.piotr_janczukowicz.gitlabclient,
            io.github.piotr_janczukowicz.gitlabrestclient;
    exports io.github.piotr_janczukowicz.http.transport;
    exports io.github.piotr_janczukowicz.http.uri;
    exports io.github.piotr_janczukowicz.pagination;
    exports io.github.piotr_janczukowicz.pagination.internal to
            common.graphql,
            io.github.piotr_janczukowicz.bitbucketclient,
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.gitlabclient;
    exports io.github.piotr_janczukowicz.uri to
            io.github.piotr_janczukowicz.bitbucketclient,
            io.github.piotr_janczukowicz.bitbucketcloudrestclient,
            io.github.piotr_janczukowicz.bitbucketdatacenterrestclient,
            io.github.piotr_janczukowicz.githubclient,
            io.github.piotr_janczukowicz.githubrestclient,
            io.github.piotr_janczukowicz.gitlabclient,
            io.github.piotr_janczukowicz.gitlabrestclient;
}
