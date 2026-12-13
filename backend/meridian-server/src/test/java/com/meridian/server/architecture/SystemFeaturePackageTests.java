package com.meridian.server.architecture;

import java.util.Optional;
import java.util.Set;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Service;

import static org.assertj.core.api.Assertions.assertThat;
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

    @ArchTest
    static final ArchRule systemFeaturesMustUseOnlyPublicServiceApisAcrossFeatures = classes()
        .that().resideInAPackage(SYSTEM_PACKAGE + "..")
        .should(useOnlyPublicServiceApisAcrossFeatures());

    @Test
    void crossFeatureRuleRejectsMappersAndInternalClassesButAllowsServiceAndPublicValueTypes() {
        JavaClasses fixtureClasses = new ClassFileImporter()
                .importPackages(
                        SYSTEM_PACKAGE + ".user.service",
                        SYSTEM_PACKAGE + ".profile"
                );

        EvaluationResult result =
                systemFeaturesMustUseOnlyPublicServiceApisAcrossFeatures.evaluate(fixtureClasses);
        var details = result.getFailureReport().getDetails();

        assertThat(details).anyMatch(detail -> detail.contains("ProfileProbeMapper"));
        assertThat(details).anyMatch(detail -> detail.contains("ProfileInternalComponent"));
        assertThat(details).noneMatch(detail -> detail.contains("ProfileApiService"));
        assertThat(details).noneMatch(detail -> detail.contains("ProfilePublicModel"));
    }

    private static ArchCondition<JavaClass> useOnlyPublicServiceApisAcrossFeatures() {
        return new ArchCondition<>("use only public service APIs across system features") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String sourceFeature = featureOf(javaClass.getPackageName()).orElse("");
                for (Dependency dependency : javaClass.getDirectDependenciesFromSelf()) {
                    JavaClass targetClass = dependency.getTargetClass();
                    String targetPackage = targetClass.getPackageName();
                    String targetFeature = featureOf(targetPackage).orElse("");
                    if (targetFeature.isEmpty()
                            || targetFeature.equals("shared")
                            || targetFeature.equals(sourceFeature)) {
                        continue;
                    }

                    String targetServicePackage =
                            SYSTEM_PACKAGE + "." + targetFeature + ".service";
                    boolean isPublic = targetClass.getModifiers().contains(JavaModifier.PUBLIC);
                    boolean isPublicServiceApi =
                            targetPackage.startsWith(targetServicePackage)
                                    && isPublic
                                    && targetClass.isAnnotatedWith(Service.class);
                    // Public DTO and model types are part of public service method signatures.
                    boolean isPublicValueType =
                            isPublic
                                    && (targetPackage.equals(SYSTEM_PACKAGE + "." + targetFeature + ".dto")
                                    || targetPackage.equals(SYSTEM_PACKAGE + "." + targetFeature + ".model"));
                    // OperationLog is the feature's public cross-cutting annotation API.
                    boolean isOperationLogAnnotationApi =
                            targetPackage.equals(SYSTEM_PACKAGE + ".operationlog.annotation")
                                    && targetClass.isAnnotation()
                                    && isPublic;
                    if (!(isPublicServiceApi || isPublicValueType || isOperationLogAnnotationApi)) {
                        events.add(SimpleConditionEvent.violated(
                                javaClass,
                                "%s depends on %s, which is not a public @Service API in %s's service package".formatted(
                                        javaClass.getName(),
                                        targetClass.getName(),
                                        targetFeature
                                )
                        ));
                    }
                }
            }
        };
    }

    private static Optional<String> featureOf(String packageName) {
        if (!packageName.startsWith(SYSTEM_PACKAGE + ".")) {
            return Optional.empty();
        }

        String suffix = packageName.substring(SYSTEM_PACKAGE.length() + 1);
        int separatorIndex = suffix.indexOf('.');
        return Optional.of(separatorIndex < 0
                ? suffix
                : suffix.substring(0, separatorIndex));
    }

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
