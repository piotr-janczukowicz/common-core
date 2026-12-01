package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;
import java.security.Security;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.MacSpi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

@UnitTest
@Isolated
class HmacTest {

    private static final byte[] KEY = "It's a Secret to Everybody".getBytes(StandardCharsets.UTF_8);
    private static final byte[] MESSAGE = "Hello, World!".getBytes(StandardCharsets.UTF_8);
    private static final String DIGEST = "757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17";

    @Test
    void compute_shouldGiveTheHmacOfTheMessage_whenTheKeyIsGiven() {
        final Hmac hmac = Hmac.of(KEY, Hmac.SHA_256);

        assertThat(HexFormat.of().formatHex(hmac.compute(MESSAGE))).isEqualTo(DIGEST);
    }

    @Test
    void compute_shouldReadThePartsAsOneMessage_whenTheMessageIsSplit() {
        final Hmac hmac = Hmac.of(KEY, Hmac.SHA_256);

        final byte[] split =
                hmac.compute("Hello, ".getBytes(StandardCharsets.UTF_8), "World!".getBytes(StandardCharsets.UTF_8));

        assertThat(HexFormat.of().formatHex(split)).isEqualTo(DIGEST);
    }

    @Test
    void of_shouldCopyTheKey_whenTheArrayIsChangedAfterwards() {
        final byte[] key = KEY.clone();
        final Hmac hmac = Hmac.of(key, Hmac.SHA_256);
        Arrays.fill(key, (byte) 0);

        assertThat(HexFormat.of().formatHex(hmac.compute(MESSAGE))).isEqualTo(DIGEST);
    }

    @Test
    void of_shouldRefuse_whenTheKeyIsEmpty() {
        final Throwable thrown = catchThrowable(() -> Hmac.of(new byte[0], Hmac.SHA_256));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("key");
    }

    @Test
    void of_shouldRefuseNull_whenTheKeyIsNull() {
        final Throwable thrown = catchThrowable(() -> Hmac.of(null, Hmac.SHA_256));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("key");
    }

    @Test
    void of_shouldFailClearly_whenTheAlgorithmIsUnavailable() {
        final Throwable thrown = catchThrowable(() -> Hmac.of(KEY, "HmacNoSuchAlgo"));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("HmacNoSuchAlgo");
    }

    @Test
    void compute_shouldKeyAFreshMacPerCall_whenTheProviderMacCannotBeCloned() {
        final Provider provider = new NonCloneableMacProvider();
        Security.addProvider(provider);
        try {
            final Hmac hmac = Hmac.of(KEY, NonCloneableMacProvider.ALGORITHM);

            assertThat(HexFormat.of().formatHex(hmac.compute(MESSAGE))).isEqualTo(DIGEST);
        } finally {
            Security.removeProvider(provider.getName());
        }
    }

    @Test
    void compute_shouldFailClearly_whenAMacThatClonedOnceCannotBeClonedAgain() {
        final Provider provider = new NonCloneableMacProvider();
        Security.addProvider(provider);
        try {
            final Hmac hmac = Hmac.of(KEY, NonCloneableMacProvider.CLONE_ONCE_ALGORITHM);

            final Throwable thrown = catchThrowable(() -> hmac.compute(MESSAGE));

            assertThat(thrown)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(NonCloneableMacProvider.CLONE_ONCE_ALGORITHM);
        } finally {
            Security.removeProvider(provider.getName());
        }
    }

    private static final class NonCloneableMacProvider extends Provider {
        @Serial
        private static final long serialVersionUID = 1L;

        static final String ALGORITHM = "HmacSha256NoClone";
        static final String CLONE_ONCE_ALGORITHM = "HmacSha256CloneOnce";

        NonCloneableMacProvider() {
            super("NoCloneMacProvider", "1", "test provider with a Mac that cannot be cloned");
            put("Mac." + ALGORITHM, NonCloneableMac.class.getName());
            put("Mac." + CLONE_ONCE_ALGORITHM, CloneOnceMac.class.getName());
        }
    }

    public static final class NonCloneableMac extends MacSpi {
        private final Mac delegate;

        public NonCloneableMac() throws NoSuchAlgorithmException {
            delegate = Mac.getInstance("HmacSHA256");
        }

        @Override
        protected int engineGetMacLength() {
            return delegate.getMacLength();
        }

        @Override
        protected void engineInit(final Key key, final AlgorithmParameterSpec params) throws InvalidKeyException {
            delegate.init(key);
        }

        @Override
        protected void engineUpdate(final byte input) {
            delegate.update(input);
        }

        @Override
        protected void engineUpdate(final byte[] input, final int offset, final int len) {
            delegate.update(input, offset, len);
        }

        @Override
        protected byte[] engineDoFinal() {
            return delegate.doFinal();
        }

        @Override
        protected void engineReset() {
            delegate.reset();
        }
    }

    public static final class CloneOnceMac extends MacSpi implements Cloneable {
        private final NonCloneableMac delegate;
        private boolean cloned;

        public CloneOnceMac() throws NoSuchAlgorithmException {
            delegate = new NonCloneableMac();
        }

        @Override
        public CloneOnceMac clone() throws CloneNotSupportedException {
            if (cloned) {
                throw new CloneNotSupportedException("only the first clone is allowed");
            }
            cloned = true;
            return (CloneOnceMac) super.clone();
        }

        @Override
        protected int engineGetMacLength() {
            return delegate.engineGetMacLength();
        }

        @Override
        protected void engineInit(final Key key, final AlgorithmParameterSpec params) throws InvalidKeyException {
            delegate.engineInit(key, params);
        }

        @Override
        protected void engineUpdate(final byte input) {
            delegate.engineUpdate(input);
        }

        @Override
        protected void engineUpdate(final byte[] input, final int offset, final int len) {
            delegate.engineUpdate(input, offset, len);
        }

        @Override
        protected byte[] engineDoFinal() {
            return delegate.engineDoFinal();
        }

        @Override
        protected void engineReset() {
            delegate.engineReset();
        }
    }
}
