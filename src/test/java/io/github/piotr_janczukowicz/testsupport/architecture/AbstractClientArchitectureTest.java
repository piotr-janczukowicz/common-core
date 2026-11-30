package io.github.piotr_janczukowicz.testsupport.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

/**
 * The structure rules every service client keeps. A client's architecture test extends it, names the package of the
 * service and the class of its JSON codecs, and runs the rules over the compiled classes of the client.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractClientArchitectureTest {

    protected static final String ROOT = "io.github.piotr_janczukowicz";

    private static final String UNIT_TEST = ROOT + ".testsupport.UnitTest";
    private static final String INTEGRATION_TEST = ROOT + ".testsupport.IntegrationTest";
    private static final String MAPPING_TEST = ROOT + ".testsupport.mapping.AbstractMappingTest";
    private static final String TESTABLE = "org.junit.platform.commons.annotation.Testable";

    private @Nullable JavaClasses production;
    private @Nullable JavaClasses all;

    /**
     * The package of the service, for example {@code io.github.piotr_janczukowicz.github}.
     *
     * @return the package name
     */
    protected abstract String servicePackage();

    /**
     * The class of the JSON codecs of the service, which unit tests must not use.
     *
     * @return the fully qualified class name
     */
    protected abstract String jsonCodecsClass();

    /**
     * Imports the production classes of the service.
     *
     * @return the classes, without test classes
     */
    protected JavaClasses importProduction() {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(servicePackage());
    }

    /**
     * Imports every class under {@link #ROOT}, tests included.
     *
     * @return the classes
     */
    protected JavaClasses importAll() {
        return new ClassFileImporter().importPackages(ROOT);
    }

    @BeforeAll
    void importClasses() {
        production = importProduction();
        all = importAll();
    }

    @Test
    void clientPackages_shouldHaveNoCycles_whenTheClientIsBuilt() {
        slices().matching(servicePackage() + ".client.(*)..")
                .should()
                .beFreeOfCycles()
                .check(production());
    }

    @Test
    void exceptions_shouldLiveInTheExceptionPackage_whenTheyAreDeclared() {
        classes()
                .that()
                .areAssignableTo(Throwable.class)
                .and()
                .resideInAPackage(servicePackage() + "..")
                .should()
                .resideInAPackage(servicePackage() + ".client.exception")
                .check(production());
    }

    @Test
    void productionPackages_shouldBeNullMarked_whenTheyAreChecked() {
        final Set<JavaPackage> packages = new LinkedHashSet<>();
        production().forEach(clazz -> packages.add(clazz.getPackage()));

        final List<String> unmarked = packages.stream()
                .filter(pkg -> !pkg.isAnnotatedWith(NullMarked.class))
                .map(JavaPackage::getName)
                .toList();

        assertThat(unmarked).as("packages without @NullMarked").isEmpty();
    }

    @Test
    void unitTests_shouldNotUseTheJsonCodecs_whenTheyRun() {
        final String codecs = jsonCodecsClass();
        final String codecsTest = codecs.substring(codecs.lastIndexOf('.') + 1) + "Test";

        noClasses()
                .that()
                .areAnnotatedWith(UNIT_TEST)
                .and()
                .doNotHaveSimpleName(codecsTest)
                .should()
                .dependOnClassesThat()
                .haveFullyQualifiedName(codecs)
                .as("a unit test calls the methods of its class; JSON is read in the mapping tests")
                .check(all());
    }

    @Test
    void testClasses_shouldCarryATagThatMavenRuns_whenTheyAreDeclared() {
        final List<String> untagged = all().stream()
                .filter(clazz -> !clazz.getModifiers().contains(JavaModifier.ABSTRACT))
                .filter(clazz ->
                        clazz.getAllMethods().stream().anyMatch(method -> method.isMetaAnnotatedWith(TESTABLE)))
                .filter(clazz -> !clazz.isAnnotatedWith(UNIT_TEST)
                        && !clazz.isAnnotatedWith(INTEGRATION_TEST)
                        && !clazz.isAnnotatedWith("org.junit.jupiter.api.Tag"))
                .filter(clazz -> clazz.getAllRawSuperclasses().stream()
                        .noneMatch(type -> type.isAnnotatedWith(UNIT_TEST) || type.isAnnotatedWith(INTEGRATION_TEST)))
                .filter(clazz ->
                        clazz.getAllRawSuperclasses().stream().noneMatch(type -> MAPPING_TEST.equals(type.getName())))
                .map(JavaClass::getName)
                .toList();

        assertThat(untagged)
                .as(
                        "test classes without @UnitTest, @IntegrationTest, @Tag, the mapping test base or a tagged superclass")
                .isEmpty();
    }

    private JavaClasses production() {
        return requireImported(production);
    }

    private JavaClasses all() {
        return requireImported(all);
    }

    private static JavaClasses requireImported(final @Nullable JavaClasses classes) {
        if (classes == null) {
            throw new IllegalStateException("the classes are imported before the rules run");
        }
        return classes;
    }
}
