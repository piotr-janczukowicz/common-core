package io.github.piotr_janczukowicz.testsupport.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import io.github.piotr_janczukowicz.testsupport.UnitTest;

@UnitTest
class SampleClientArchitectureTest extends AbstractClientArchitectureTest {

    @Override
    protected String servicePackage() {
        return ROOT + ".test.architecture.sample";
    }

    @Override
    protected String jsonCodecsClass() {
        return servicePackage() + ".json.SampleJsonCodecs";
    }

    @Override
    protected JavaClasses importProduction() {
        return new ClassFileImporter().importPackages(servicePackage());
    }

    @Override
    protected JavaClasses importAll() {
        return new ClassFileImporter().importPackages(ROOT + ".testsupport.architecture");
    }
}
