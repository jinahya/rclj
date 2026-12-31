package com.github.jinahya.rclj;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Calls {@code rcl}; skipped when no supported ROS 2 install is found (run through {@code pixi run test}).
 */
class ContextTest {

    @BeforeAll
    static void requireRcl() {
        Ros.require();
    }

    @Test
    void init_close() {
        final Context context = Context.init();
        assertTrue(context.isValid());
        assertNotEquals(0L, context.instanceId());
        context.close();
        assertFalse(context.isValid());
        assertDoesNotThrow(context::close, "close again");
        assertThrows(IllegalStateException.class, context::instanceId);
        assertThrows(IllegalStateException.class, context::domainId);
    }

    @Test
    void init_domainId() {
        try (Context context = Context.init(42L)) {
            assertEquals(42L, context.domainId());
        }
    }

    @Test
    void init_negativeDomainId() {
        assertThrows(IllegalArgumentException.class, () -> Context.init(-1L));
    }

    @Test
    void init_rosArguments() {
        try (Context context = Context.init("app", "--ros-args", "-r", "__ns:=/demo", "--", "rest")) {
            assertTrue(context.isValid());
        }
    }

    @Test
    void init_invalidRosArguments() {
        final RclException e = assertThrows(
                RclException.class, () -> Context.init("app", "--ros-args", "-r", "not a remap rule"));
        assertEquals("rcl_init", e.getFunction());
        assertEquals(RclException.RET_INVALID_ROS_ARGS, e.getCode());
        assertFalse(e.getError().isEmpty(), "rcl's error message");
    }

    @Test
    void instanceIds_areUnique() {
        try (Context a = Context.init(); Context b = Context.init()) {
            assertNotEquals(a.instanceId(), b.instanceId());
        }
    }

    @Test
    void shutdown() {
        try (Context context = Context.init()) {
            context.shutdown();
            assertFalse(context.isValid());
            assertEquals(0L, context.instanceId());
            final RclException e = assertThrows(RclException.class, context::shutdown);
            assertEquals("rcl_shutdown", e.getFunction());
        }
    }

    @Test
    void rcljReportsTheInstall() {
        assertTrue(Rclj.rclVersion().matches("\\d+\\.\\d+\\.\\d+"));
        assertTrue(Rclj.prefix().resolve("share/rcl/package.xml").toFile().isFile());
    }
}
