package com.meridian.server.architecture;

import java.util.Set;
import java.util.stream.Collectors;

import com.meridian.server.MeridianServerApplication;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(
    packages = {
        "com.meridian.platform",
        "com.meridian.modules",
        "com.meridian.server",
    },
    importOptions = ImportOption.DoNotIncludeTests.class
)
class BackendArchitectureTests {

    private static final Set<String> EXPECTED_MAPPER_SCAN_PACKAGES = Set.of(
        "com.meridian.modules.system.shared.mapper",
        "com.meridian.modules.system.user.mapper",
        "com.meridian.modules.system.role.mapper",
        "com.meridian.modules.system.dictionary.mapper",
        "com.meridian.modules.system.configuration.mapper",
        "com.meridian.modules.system.loginlog.mapper",
        "com.meridian.modules.system.operationlog.mapper",
        "com.meridian.modules.system.profile.mapper",
        "com.meridian.modules.auth.mapper"
    );

    @ArchTest
    static final ArchRule platformMustNotDependOnModules = noClasses()
        .that().resideInAPackage("com.meridian.platform..")
        .should().dependOnClassesThat().resideInAPackage("com.meridian.modules..");

    @ArchTest
    static final ArchRule systemMustNotDependOnAuth = noClasses()
        .that().resideInAPackage("com.meridian.modules.system..")
        .should().dependOnClassesThat().resideInAPackage("com.meridian.modules.auth..");

    @ArchTest
    static final ArchRule controllersMustNotDependOnMappers = noClasses()
        .that().areAnnotatedWith(Controller.class).or().areAnnotatedWith(RestController.class)
        .should().dependOnClassesThat().resideInAPackage("com.meridian..mapper..");

    @ArchTest
    static final ArchRule servicesMustNotDependOnControllers = noClasses()
        .that().areAnnotatedWith(Service.class)
        .should().dependOnClassesThat().areAnnotatedWith(Controller.class)
        .orShould().dependOnClassesThat().areAnnotatedWith(RestController.class);

    @ArchTest
    static final ArchRule projectMustBeFreeOfPackageCycles =
        SlicesRuleDefinition.slices().matching("com.meridian.(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule nestedModulePackagesMustBeFreeOfCycles =
        SlicesRuleDefinition.slices().matching("com.meridian.modules.(**)..").should().beFreeOfCycles();

    @Test
    void mapperScanningRecordsExactlyTheExpectedMeridianMapperPackages() {
        MapperScan mapperScan = MeridianServerApplication.class.getAnnotation(MapperScan.class);
        Set<String> scannedPackages = Set.of(mapperScan.value());

        Set<String> actualMapperPackages = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.meridian.modules")
                .stream()
                .filter(javaClass -> javaClass.isInterface() && javaClass.getSimpleName().endsWith("Mapper"))
                .map(JavaClass::getPackageName)
                .collect(Collectors.toUnmodifiableSet());

        assertThat(scannedPackages)
                .as("the explicit @MapperScan package inventory")
                .isEqualTo(EXPECTED_MAPPER_SCAN_PACKAGES);
        assertThat(actualMapperPackages)
                .as("every production Meridian mapper package")
                .isEqualTo(EXPECTED_MAPPER_SCAN_PACKAGES);
    }

    @Test
    void controllersMustNotDependOnlyOnMeridianMappers() {
        JavaClasses fixtureClasses = new ClassFileImporter()
                .importPackages(
                        "com.meridian.server.architecture.controllerfixture",
                        "org.example.architecture",
                        "org.example.mapper"
                );

        var result = controllersMustNotDependOnMappers.evaluate(fixtureClasses);

        var details = result.getFailureReport().getDetails();
        assertThat(details).hasSize(2);
        assertThat(details).allSatisfy(detail -> assertThat(detail)
                .contains("ControllerWithMapperDependencies")
                .contains("MeridianMapper"));
        assertThat(details).noneMatch(detail -> detail.endsWith("ThirdPartyMapper>"));
    }
}
