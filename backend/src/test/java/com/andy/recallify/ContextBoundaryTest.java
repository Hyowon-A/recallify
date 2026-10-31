package com.andy.recallify;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ContextBoundaryTest {
    @Test
    void contentUsesIdentityApplicationServicesInsteadOfItsInternals() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.andy.recallify");

        noClasses()
                .that().resideInAPackage("..content..")
                .should().dependOnClassesThat().resideInAPackage("..identity.repository..")
                .check(classes);

        noClasses()
                .that().resideInAPackage("..content..")
                .should().dependOnClassesThat().resideInAPackage("..identity.model..")
                .check(classes);
    }

    @Test
    void contextsDependOnOtherContextsOnlyThroughTheirPublicApiPackages() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.andy.recallify");
        String[] contexts = {"identity", "content", "study", "generation"};
        String[] internals = {"config", "model", "repository", "service", "controller", "dto"};

        for (String context : contexts) {
            for (String other : contexts) {
                if (context.equals(other)) continue;
                noClasses()
                        .that().resideInAPackage(".." + context + "..")
                        .should().dependOnClassesThat().resideInAPackage("com.andy.recallify." + other)
                        .check(classes);
                for (String internal : internals) {
                    noClasses()
                            .that().resideInAPackage(".." + context + "..")
                            .should().dependOnClassesThat().resideInAPackage(".." + other + "." + internal + "..")
                            .check(classes);
                }
            }
        }
    }

    @Test
    void studyDoesNotDependOnContentSoContextsStayAcyclic() {
        var classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.andy.recallify");

        // content -> study is allowed (StudyProgressApi, ScoreApi); the reverse would be a cycle.
        noClasses()
                .that().resideInAPackage("..study..")
                .should().dependOnClassesThat().resideInAPackage("..content..")
                .check(classes);
    }
}
