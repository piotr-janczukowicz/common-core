package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.http.testsupport.AbstractConditionalCacheIntegrationTest;
import io.github.piotr_janczukowicz.http.testsupport.WireVendor;

class PlainConditionalCacheIntegrationTest extends AbstractConditionalCacheIntegrationTest<PlainClient> {

    @Override
    protected WireVendor<PlainClient> vendor() {
        return PlainWireVendor.INSTANCE;
    }
}
