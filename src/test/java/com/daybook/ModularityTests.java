package com.daybook;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Fails if a module uses internal classes of another module or if there are cycles. */
class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(DaybookServiceApplication.class);

    @Test
    void verifiesModuleStructure() {
        modules.verify();
    }
}
