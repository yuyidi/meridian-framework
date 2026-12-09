package com.meridian.server.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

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
        .should().dependOnClassesThat().resideInAPackage("..mapper..");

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
}
