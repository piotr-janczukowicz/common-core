package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.http.testsupport.AbstractGraphqlCallIntegrationTest;
import io.github.piotr_janczukowicz.http.testsupport.WireVendor;

class PlainGraphqlCallIntegrationTest extends AbstractGraphqlCallIntegrationTest<PlainClient> {

    @Override
    protected WireVendor<PlainClient> vendor() {
        return PlainWireVendor.INSTANCE;
    }
}
