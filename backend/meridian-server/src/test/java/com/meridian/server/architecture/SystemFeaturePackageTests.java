package com.meridian.server.architecture;

import java.util.Set;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

@AnalyzeClasses(
    packages = "com.meridian.modules.system",
    importOptions = ImportOption.DoNotIncludeTests.class
)
class SystemFeaturePackageTests {

    private static final String SYSTEM_PACKAGE = "com.meridian.modules.system";

    private static final Set<String> FEATURE_PACKAGES = Set.of(
        "user",
        "role",
        "menu",
        "organization",
        "dictionary",
        "configuration",
        "loginlog",
        "operationlog",
        "profile",
        "datascope",
        "shared"
    );

    @ArchTest
    static final ArchRule systemClassesMustResideInFeaturePackages = classes()
        .that().resideInAPackage(SYSTEM_PACKAGE + "..")
        .should(resideInAFeaturePackage());

    private static ArchCondition<JavaClass> resideInAFeaturePackage() {
        return new ArchCondition<>("reside in a system feature package") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String packageName = javaClass.getPackageName();
                if (isInFeaturePackage(packageName)) {
                    events.add(SimpleConditionEvent.satisfied(
                        javaClass,
                        "%s is in feature package %s".formatted(javaClass.getName(), packageName)
                    ));
                    return;
                }

                events.add(SimpleConditionEvent.violated(
                    javaClass,
                    "%s is in %s; expected a package under %s.<feature>".formatted(
                        javaClass.getName(),
                        packageName,
                        SYSTEM_PACKAGE
                    )
                ));
            }

            private boolean isInFeaturePackage(String packageName) {
                return FEATURE_PACKAGES.stream()
                    .map(feature -> SYSTEM_PACKAGE + "." + feature)
                    .anyMatch(featurePackage ->
                        packageName.equals(featurePackage) || packageName.startsWith(featurePackage + ".")
                    );
            }
        };
    }
}
