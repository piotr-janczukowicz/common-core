package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.testsupport.client.AbstractListWalkIntegrationTest;
import io.github.piotr_janczukowicz.testsupport.client.WireVendor;

class PlainListWalkIntegrationTest extends AbstractListWalkIntegrationTest<PlainClient> {

    @Override
    protected WireVendor<PlainClient> vendor() {
        return PlainWireVendor.INSTANCE;
    }
}
