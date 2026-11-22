package com.meridian.server;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PackageMarkerTest {
    @Test
    void moduleUsesMeridianBasePackage() {
        assertThat(PackageMarkerTest.class.getPackageName()).isEqualTo("com.meridian.server");
    }
}
