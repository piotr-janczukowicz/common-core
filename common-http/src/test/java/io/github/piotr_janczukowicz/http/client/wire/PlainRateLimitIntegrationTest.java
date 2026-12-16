package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.http.testsupport.AbstractRateLimitIntegrationTest;
import io.github.piotr_janczukowicz.http.testsupport.WireVendor;

class PlainRateLimitIntegrationTest extends AbstractRateLimitIntegrationTest<PlainClient> {

    @Override
    protected WireVendor<PlainClient> vendor() {
        return PlainWireVendor.INSTANCE;
    }
}
