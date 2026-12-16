package io.github.piotr_janczukowicz.test.http;

import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.transport.ConcurrencyLimitingHttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import java.io.IOException;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

public final class HttpTransportMocks {

    private HttpTransportMocks() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static HttpTransport mock() {
        return mock(Answers.RETURNS_DEFAULTS);
    }

    public static HttpTransport mock(final Answer<?> answer) {
        return Mockito.mock(ConcurrencyLimitingHttpTransport.class, answer);
    }

    public static HttpTransport failingToClose(final RuntimeException closeFailure) {
        return mock(invocation -> {
            if ("close".equals(invocation.getMethod().getName())) {
                throw closeFailure;
            }
            return null;
        });
    }

    public static HttpRequest captureSingleRequest(final HttpTransport transport) throws IOException {
        final ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        Mockito.verify(transport).execute(captor.capture());
        return captor.getValue();
    }
}
