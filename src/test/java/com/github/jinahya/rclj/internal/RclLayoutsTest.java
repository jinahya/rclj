package com.github.jinahya.rclj.internal;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.StructLayout;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks every {@link RclLayouts} entry against the sizes, alignments and offsets measured from the C headers of that
 * {@code rcl} version, stored as {@code layout-rcl-<major.minor>.txt} by {@code pixi run layout --write}.
 * <p>
 * Pure Java: needs no ROS 2 install.
 */
class RclLayoutsTest {

    // what layout.c measured for one rcl major.minor version
    private record Measured(String version, Map<String, long[]> types, Map<String, Long> fields) {

        static Measured load(final String majorMinor) throws IOException {
            final String name = "layout-rcl-" + majorMinor + ".txt";
            final String text;
            try (InputStream stream = RclLayoutsTest.class.getResourceAsStream(name)) {
                assertNotNull(stream, () -> "no measured layouts for rcl " + majorMinor + " (" + name + ");" +
                                            " run `pixi run layout --write` against that version");
                text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            final List<String> lines = text.lines().filter(l -> !l.isBlank()).toList();
            final String version = lines.getFirst().replaceFirst("^rcl ", "");
            final Map<String, long[]> types = new HashMap<>();
            final Map<String, Long> fields = new HashMap<>();
            for (final String line : lines.subList(1, lines.size())) {
                final String[] tokens = line.strip().split("\\s+");
                if (line.startsWith(" ")) {
                    fields.put(tokens[0], Long.parseLong(tokens[1]));
                } else {
                    types.put(tokens[0], new long[]{Long.parseLong(tokens[1]), Long.parseLong(tokens[2])});
                }
            }
            return new Measured(version, types, fields);
        }
    }

    @Test
    void supportedVersions_haveMeasurements() throws IOException {
        for (final String version : RclLayouts.supportedVersions()) {
            final Measured measured = Measured.load(version);
            assertEquals(version, RclVersion.parse(measured.version()).majorMinor());
        }
    }

    @TestFactory
    Stream<DynamicTest> structs_matchMeasurements() {
        final List<DynamicTest> tests = new ArrayList<>();
        for (final String version : RclLayouts.supportedVersions()) {
            final RclLayouts layouts = RclLayouts.of(version).orElseThrow();
            for (final StructLayout struct : layouts.structs()) {
                final String name = struct.name().orElseThrow();
                tests.add(DynamicTest.dynamicTest("rcl " + version + " " + name, () -> {
                    final Measured measured = Measured.load(version);
                    final long[] sizeAndAlignment = measured.types().get(name);
                    assertNotNull(sizeAndAlignment, () -> name + " is not measured; add it to src/test/c/layout.c");
                    assertEquals(sizeAndAlignment[0], struct.byteSize(), name + " size");
                    assertEquals(sizeAndAlignment[1], struct.byteAlignment(), name + " alignment");
                    long offset = 0L;
                    for (final MemoryLayout member : struct.memberLayouts()) {
                        final String field = name + "." + member.name().orElse("");
                        final Long expected = measured.fields().get(field);
                        if (expected != null) {
                            assertEquals(expected, offset, field + " offset");
                        }
                        offset += member.byteSize();
                    }
                }));
            }
        }
        return tests.stream();
    }

    // structs passed or returned by value must be accepted by the native linker
    @TestFactory
    Stream<DynamicTest> structs_areAcceptedByTheLinker() {
        final Linker linker = Linker.nativeLinker();
        return RclLayouts.supportedVersions().stream()
                .map(v -> RclLayouts.of(v).orElseThrow())
                .flatMap(l -> l.structs().stream().map(s -> DynamicTest.dynamicTest(
                        "rcl " + l.version() + " " + s.name().orElseThrow(), () -> {
                            linker.downcallHandle(FunctionDescriptor.of(s));
                            linker.downcallHandle(FunctionDescriptor.ofVoid(s));
                        })));
    }

    @Test
    void of_unsupported() {
        assertTrue(RclLayouts.of("0.0").isEmpty());
        assertTrue(RclLayouts.of(new RclVersion(9, 2, 11)).isEmpty());
    }
}
