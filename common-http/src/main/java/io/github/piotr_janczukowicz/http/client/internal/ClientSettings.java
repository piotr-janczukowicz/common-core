package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaderNames;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Builds the shared settings of a service client and makes the checks of them that every service client makes. Exported
 * only to the modules that build service clients; it is not part of the API.
 */
public final class ClientSettings {

    private static final String DEFAULT_HEADERS = "defaultHeaders";

    private static @Nullable BiFunction<ServiceClientSettings.Builder, Function<URI, Duration>, ServiceClientSettings>
            settingsBuild;

    private ClientSettings() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Hands out a build of a {@link ServiceClientSettings.Builder} with another default mutation interval, which the
     * builder does not offer itself. {@link ServiceClientSettings} calls it when it is loaded, so every builder is made
     * after it.
     *
     * @param build builds the settings of a builder, taking the default mutation interval for the builder's base URI
     *     when no interval was set
     * @throws NullPointerException if {@code build} is {@code null}
     */
    public static void registerBuild(
            final BiFunction<ServiceClientSettings.Builder, Function<URI, Duration>, ServiceClientSettings> build) {
        settingsBuild = requireNonNull(build, "build");
    }

    /**
     * Builds settings whose default mutation interval depends on the base URI. An interval set on {@code builder} is
     * kept; otherwise the interval is {@code defaultMutationInterval} applied to the base URI of {@code builder}, in
     * place of the interval of its defaults.
     *
     * @param builder the settings to build
     * @param defaultMutationInterval the mutation interval for a base URI when none was set
     * @return the settings
     * @throws NullPointerException if an argument is {@code null}, or {@code defaultMutationInterval} returns
     *     {@code null}
     * @throws IllegalArgumentException if a check of the settings fails; see
     *     {@link ServiceClientSettings.Builder#build()}
     */
    public static ServiceClientSettings build(
            final ServiceClientSettings.Builder builder, final Function<URI, Duration> defaultMutationInterval) {
        requireNonNull(builder, "builder");
        requireNonNull(defaultMutationInterval, "defaultMutationInterval");
        return requireNonNull(settingsBuild, "settingsBuild").apply(builder, defaultMutationInterval);
    }

    /**
     * Refuses settings whose default headers set any of the given headers, such as credential headers or headers the
     * client sets itself.
     *
     * @param settings the settings of a client
     * @param names the header names, each compared without regard to case
     * @param reason why the client refuses them, the end of the message
     * @throws NullPointerException if an argument or a name is {@code null}
     * @throws IllegalArgumentException if the default headers hold one of {@code names}; the message is
     *     {@code defaultHeaders must not set <name>: <reason>} and names one of them when several are set
     */
    public static void requireNoHeaders(
            final ServiceClientSettings settings, final Set<String> names, final String reason) {
        requireNonNull(settings, "settings");
        requireNonNull(names, "names");
        requireNonNull(reason, "reason");
        for (final String name : names) {
            requireNoHeader(settings.defaultHeaders(), name, reason);
        }
    }

    /**
     * Refuses settings whose mutation interval is below the minimum of a service.
     *
     * @param settings the settings of a client
     * @param minimum the least mutation interval the service accepts
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the mutation interval of {@code settings} is below {@code minimum}
     */
    public static void requireMinimum(final ServiceClientSettings settings, final Duration minimum) {
        requireNonNull(settings, "settings");
        requireNonNull(minimum, "minimum");
        requireAtLeast(settings.mutationInterval(), minimum, "mutationInterval");
    }

    /**
     * Refuses default headers that set {@code User-Agent}, which is an argument of the client.
     *
     * @param defaultHeaders the default headers of a client
     * @throws NullPointerException if {@code defaultHeaders} is {@code null}
     * @throws IllegalArgumentException if {@code defaultHeaders} holds {@code User-Agent}, in any case
     */
    public static void requireNoUserAgent(final HttpHeaders defaultHeaders) {
        requireNoHeader(defaultHeaders, HttpHeaderNames.USER_AGENT, "it is an argument of the client");
    }

    /**
     * Refuses default headers that set a header which the client sets itself.
     *
     * @param defaultHeaders the default headers of a client
     * @param name the header name, compared without regard to case
     * @param reason why the client refuses it, the end of the message
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code defaultHeaders} holds {@code name}; the message is
     *     {@code defaultHeaders must not set <name>: <reason>}
     */
    public static void requireNoHeader(final HttpHeaders defaultHeaders, final String name, final String reason) {
        requireNonNull(defaultHeaders, DEFAULT_HEADERS);
        requireNonNull(name, "name");
        requireNonNull(reason, "reason");
        if (defaultHeaders.get(name).isPresent()) {
            throw new IllegalArgumentException(DEFAULT_HEADERS + " must not set " + name + ": " + reason);
        }
    }
}
