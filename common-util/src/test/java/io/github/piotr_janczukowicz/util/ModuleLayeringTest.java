package io.github.piotr_janczukowicz.util;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

class ModuleLayeringTest {

    @Test
    void check_shouldPass_whenUtilAndAnnotationImportNoOtherModule() {
        final JavaClasses production = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("io.github.piotr_janczukowicz");
        final ArchRule rule = noClasses()
                .that()
                .resideInAnyPackage("io.github.piotr_janczukowicz.util..", "io.github.piotr_janczukowicz.annotation..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "io.github.piotr_janczukowicz.json..",
                        "io.github.piotr_janczukowicz.http..",
                        "io.github.piotr_janczukowicz.uri..",
                        "io.github.piotr_janczukowicz.pagination..",
                        "io.github.piotr_janczukowicz.graphql..",
                        "io.github.piotr_janczukowicz.webhook..");

        final Throwable thrown = catchThrowable(() -> rule.check(production));

        assertThat(thrown).isNull();
    }
}
