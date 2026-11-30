package io.github.piotr_janczukowicz.testsupport.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

@UnitTest
class ClientClosingTest {

    @Test
    void closeAll_shouldCloseEveryClientAndEmptyTheList_whenOneCloseFails() {
        final List<String> closed = new ArrayList<>();
        final List<AutoCloseable> clients = new ArrayList<>();
        clients.add(() -> {
            closed.add("first");
            throw new IOException("first failed");
        });
        clients.add(() -> closed.add("second"));
        clients.add(() -> {
            closed.add("third");
            throw new IOException("third failed");
        });

        final Throwable thrown = catchThrowable(() -> ClientClosing.closeAll(clients));

        assertThat(thrown).isInstanceOf(IOException.class).hasMessage("first failed");
        assertThat(thrown.getSuppressed()).hasSize(1);
        assertThat(thrown.getSuppressed()[0]).hasMessage("third failed");
        assertThat(closed).containsExactly("first", "second", "third");
        assertThat(clients).isEmpty();
    }

    @Test
    void closeAll_shouldEmptyTheList_whenEveryCloseSucceeds() throws Exception {
        final List<AutoCloseable> clients = new ArrayList<>();
        clients.add(() -> {});

        ClientClosing.closeAll(clients);

        assertThat(clients).isEmpty();
    }
}
