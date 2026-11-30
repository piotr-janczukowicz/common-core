package io.github.piotr_janczukowicz.testsupport.client;

import java.util.List;

/** Closes the clients a test opened. */
final class ClientClosing {

    private ClientClosing() {}

    /**
     * Closes every client, then empties the list.
     *
     * <p>A client whose close fails does not keep the others open: each is closed, the list is emptied in any case, and
     * the first failure is rethrown with the later ones as suppressed exceptions.
     *
     * @param clients the clients to close; emptied by this call
     * @throws Exception the first failure of a close
     */
    static void closeAll(final List<? extends AutoCloseable> clients) throws Exception {
        Exception first = null;
        try {
            for (final AutoCloseable client : clients) {
                try {
                    client.close();
                } catch (Exception e) {
                    if (first == null) {
                        first = e;
                    } else {
                        first.addSuppressed(e);
                    }
                }
            }
        } finally {
            clients.clear();
        }
        if (first != null) {
            throw first;
        }
    }
}
