package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.http.client.internal.FakeProfiles.NAME;
import static io.github.piotr_janczukowicz.http.client.internal.FakeProfiles.PARSER;
import static io.github.piotr_janczukowicz.http.client.internal.FakeProfiles.READER;
import static io.github.piotr_janczukowicz.http.client.internal.FakeProfiles.REMAINING;
import static io.github.piotr_janczukowicz.http.client.internal.FakeProfiles.profile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProviders;
import io.github.piotr_janczukowicz.http.client.internal.FakeProfiles.FakeSnapshot;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@UnitTest
class ServiceClientTest {

    private static final URI BASE = URI.create("https://api.example.test/v1/");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String PRIVATE_TOKEN = "PRIVATE-TOKEN";
    private static final String PING = "/ping";

    @Test
    void lastRateLimit_shouldBeEmpty_whenNoResponseCarriedAQuota() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok(""));

        final Optional<FakeSnapshot> last;
        try (FakeServiceClient client = client(scripted, profile(), null)) {
            client.execute(HttpCall.get(PING));
            last = client.lastRateLimit();
        }

        assertThat(last).isEmpty();
    }

    @Test
    void lastRateLimit_shouldReturnTheQuota_whenAResponseCarriedOne() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(200, "", REMAINING, "7"));

        final Optional<FakeSnapshot> last;
        try (FakeServiceClient client = client(scripted, profile(), null)) {
            client.execute(HttpCall.get(PING));
            last = client.lastRateLimit();
        }

        assertThat(last).hasValue(new FakeSnapshot("core", 7, NOW));
    }

    @Test
    void lastRateLimits_shouldKeepEachName_whenResponsesNameTwoQuotas() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                HttpResponses.response(200, "", NAME, "core", REMAINING, "5"),
                HttpResponses.response(200, "", NAME, "search", REMAINING, "3"));

        final Map<String, FakeSnapshot> all;
        final Optional<FakeSnapshot> search;
        try (FakeServiceClient client = client(scripted, profile(), null)) {
            client.execute(HttpCall.get(PING));
            client.execute(HttpCall.get(PING));
            all = client.lastRateLimits();
            search = client.lastRateLimit("search");
        }

        assertSoftly(softly -> {
            softly.assertThat(all).containsOnlyKeys("core", "search");
            softly.assertThat(search).hasValue(new FakeSnapshot("search", 3, NOW));
        });
    }

    @Test
    void pagination_shouldReturnTheGivenSettings_whenTheClientIsBuilt() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final PaginationConfiguration pagination;
        try (FakeServiceClient client = client(scripted, profile(), null)) {
            pagination = client.pagination();
        }

        assertThat(pagination).isEqualTo(PaginationConfiguration.defaults());
    }

    @Test
    void http_shouldNotifyTheListener_whenAResponseCarriesAQuota() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(200, "", REMAINING, "7"));
        final List<FakeSnapshot> notified = new CopyOnWriteArrayList<>();

        try (FakeServiceClient client = client(scripted, profile(), notified::add)) {
            client.execute(HttpCall.get(PING));
        }

        assertThat(notified).containsExactly(new FakeSnapshot("core", 7, NOW));
    }

    @Test
    void http_shouldRunTheExtraObserver_whenAResponseArrives() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(200, "", "X-Seen", "1"));
        final List<HttpHeaders> observed = new CopyOnWriteArrayList<>();

        try (FakeServiceClient client = client(scripted, profile(Set.of(), observed::add), null)) {
            client.execute(HttpCall.get(PING));
        }

        assertThat(observed)
                .singleElement()
                .satisfies(headers -> assertThat(headers.get("X-Seen")).hasValue("1"));
    }

    @Test
    void http_shouldDropCredentials_whenACallSetsAProfileCredentialHeader() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok(""));

        try (FakeServiceClient client = client(scripted, profile(Set.of(PRIVATE_TOKEN), headers -> {}), null)) {
            client.execute(HttpCall.get(PING).withHeader(PRIVATE_TOKEN, "other"));
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).headers().get(PRIVATE_TOKEN)).hasValue("other");
            softly.assertThat(scripted.request(0).headers().get("Authorization"))
                    .isEmpty();
        });
    }

    @Test
    void defaultHeaders_shouldLetConfiguredHeadersFollowTheClientHeaders_whenBothAreGiven() {
        final HttpHeaders headers = ServiceClient.defaultHeaders(
                "application/json", "a/1", HttpHeaders.of("X-Api-Version", "1"), HttpHeaders.of("X-Extra", "e"));

        assertThat(headers.asMap().keySet()).containsExactly("Accept", "User-Agent", "X-Api-Version", "X-Extra");
    }

    @Test
    void constructor_shouldRefuseNull_whenAProfileComponentIsNull() {
        final Set<String> names = Set.of();
        final Consumer<HttpHeaders> observer = headers -> {};

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(
                            () -> new ServiceClient.Profile<>(null, names, names, READER, PARSER, observer)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("vendor");
            softly.assertThat(catchThrowable(
                            () -> new ServiceClient.Profile<>("Fake", null, names, READER, PARSER, observer)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("credentialHeaders");
            softly.assertThat(catchThrowable(
                            () -> new ServiceClient.Profile<>("Fake", names, null, READER, PARSER, observer)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("cacheVaryingHeaders");
            softly.assertThat(catchThrowable(
                            () -> new ServiceClient.Profile<>("Fake", names, names, null, PARSER, observer)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("quotaReader");
            softly.assertThat(catchThrowable(
                            () -> new ServiceClient.Profile<>("Fake", names, names, READER, null, observer)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("quotaParser");
            softly.assertThat(catchThrowable(
                            () -> new ServiceClient.Profile<>("Fake", names, names, READER, PARSER, null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("extraHeadersObserver");
        });
    }

    private static FakeServiceClient client(
            final ScriptedTransport scripted,
            final ServiceClient.Profile<FakeSnapshot> profile,
            final @Nullable Consumer<FakeSnapshot> listener) {
        final RateLimitTracker<FakeSnapshot> tracker = ServiceClient.tracker(profile, CLOCK, listener);
        final HttpClient.Builder http = ServiceClient.http(
                scripted.transport(),
                BASE,
                HttpHeaders.empty(),
                new HttpOriginGuard(BASE),
                HttpException::from,
                AuthenticationProviders.bearer("token"),
                profile,
                tracker,
                null);
        return new FakeServiceClient(http, PaginationConfiguration.defaults(), tracker);
    }

    static final class FakeServiceClient extends ServiceClient<FakeSnapshot> {

        FakeServiceClient(
                final HttpClient.Builder http,
                final PaginationConfiguration pagination,
                final RateLimitTracker<FakeSnapshot> rateLimits) {
            super(http, pagination, rateLimits);
        }
    }
}
