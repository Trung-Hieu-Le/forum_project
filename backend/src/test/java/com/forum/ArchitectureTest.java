package com.forum;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/** Guards the package-by-feature layout: {@code shared} is a leaf and features do not form cycles. */
@AnalyzeClasses(packages = "com.forum", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String[] FEATURES = {
        "com.forum.auth..", "com.forum.user..", "com.forum.topic..", "com.forum.thread..", "com.forum.comment..",
        "com.forum.notification..", "com.forum.search..", "com.forum.admin..", "com.forum.moderation..",
        "com.forum.profile.."
    };

    @ArchTest
    static final ArchRule shared_does_not_depend_on_features =
        noClasses().that().resideInAPackage("com.forum.shared..")
            .should().dependOnClassesThat().resideInAnyPackage(FEATURES);

    @ArchTest
    static final ArchRule features_are_free_of_cycles =
        slices().matching("com.forum.(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule controllers_do_not_touch_repositories =
        noClasses().that().haveSimpleNameEndingWith("Controller")
            .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository");
}
