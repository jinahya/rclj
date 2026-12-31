package com.github.jinahya.rclj;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Gates the tests that call {@code rcl}.
 */
final class Ros {

    /**
     * Skips the calling test class when no supported ROS 2 install is loaded; fails it instead when the
     * {@code RCLJ_REQUIRE_ROS} environment variable is {@code true}, as {@code pixi run} sets it, so that a ROS 2
     * install that fails to load does not pass as skipped tests.
     */
    static void require() {
        if ("true".equals(System.getenv("RCLJ_REQUIRE_ROS"))) {
            assertTrue(Rclj.isAvailable(), Rclj::failure);
        } else {
            assumeTrue(Rclj.isAvailable(), Rclj::failure);
        }
    }

    private Ros() {
        throw new AssertionError("instantiation is not allowed");
    }
}
