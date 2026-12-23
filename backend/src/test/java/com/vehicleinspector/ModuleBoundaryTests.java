package com.vehicleinspector;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModuleBoundaryTests {

    @Test
    void modulesOnlyUseEachOthersPublicTypes() {
        ApplicationModules modules = ApplicationModules.of(Application.class);

        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "audit",
                        "claim",
                        "comparison",
                        "evidence",
                        "inspection",
                        "integration",
                        "report",
                        "tenancy");
        modules.verify();
    }

    @Test
    void reachingIntoAnotherModuleIsRejected() {
        ImportOption includeTestClasses = location -> true;

        ApplicationModules modules = ApplicationModules.of("example.boundary", includeTestClasses);

        assertThat(modules.detectViolations().getMessages())
                .isNotEmpty()
                .allSatisfy(message ->
                        assertThat(message)
                                .contains(
                                        "Module 'first' depends on non-exposed type",
                                        "second.internal.Hidden"));
    }
}
