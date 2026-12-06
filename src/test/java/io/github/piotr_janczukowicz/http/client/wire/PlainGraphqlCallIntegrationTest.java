package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.testsupport.client.AbstractGraphqlCallIntegrationTest;
import io.github.piotr_janczukowicz.testsupport.client.WireVendor;

class PlainGraphqlCallIntegrationTest extends AbstractGraphqlCallIntegrationTest<PlainClient> {

    @Override
    protected WireVendor<PlainClient> vendor() {
        return PlainWireVendor.INSTANCE;
    }
}
