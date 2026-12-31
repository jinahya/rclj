package com.github.jinahya.rclj.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RclVersionTest {

    @Test
    void parse() {
        assertEquals(new RclVersion(10, 4, 5), RclVersion.parse("10.4.5"));
        assertEquals(new RclVersion(10, 4, 5), RclVersion.parse(" 10.4.5\n"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "10", "10.4", "10.4.5.1", "10.4.x", "v10.4.5", "-1.0.0"})
    void parse_invalid(final String text) {
        assertThrows(IllegalArgumentException.class, () -> RclVersion.parse(text));
    }

    @Test
    void fromPackageXml() {
        final String xml = """
                <?xml version="1.0"?>
                <package format="3">
                  <name>rcl</name>
                  <version>10.4.5</version>
                  <description>The ROS client library common implementation.</description>
                </package>
                """;
        assertEquals(new RclVersion(10, 4, 5), RclVersion.fromPackageXml(xml));
    }

    @Test
    void fromPackageXml_noVersion() {
        assertThrows(IllegalArgumentException.class, () -> RclVersion.fromPackageXml("<package/>"));
    }

    @Test
    void majorMinor() {
        assertEquals("10.4", new RclVersion(10, 4, 5).majorMinor());
    }

    @Test
    void compareTo() {
        assertTrue(RclVersion.parse("9.2.11").compareTo(RclVersion.parse("10.4.5")) < 0);
        assertTrue(RclVersion.parse("10.4.5").compareTo(RclVersion.parse("10.4.10")) < 0);
        assertEquals(0, RclVersion.parse("10.4.5").compareTo(new RclVersion(10, 4, 5)));
    }

    @Test
    void toString_() {
        assertEquals("10.4.5", new RclVersion(10, 4, 5).toString());
    }
}
