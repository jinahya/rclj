package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclNative;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;

/**
 * Entry point of the {@code rclj} library: tells whether, and which, ROS 2 install is in use.
 * <p>
 * The install is found through the {@code rclj.ros.prefix} system property, or the {@code CONDA_PREFIX} or
 * {@code AMENT_PREFIX_PATH} environment variables, in that order.
 */
public final class Rclj {

    /**
     * Tells whether a supported ROS 2 install is loaded.
     *
     * @return {@code true} if one is; {@code false} otherwise.
     * @see #failure()
     */
    public static boolean isAvailable() {
        return RclNative.isAvailable();
    }

    /**
     * Returns why no supported ROS 2 install is loaded.
     *
     * @return a description of the problem, or {@code null} if one is loaded.
     */
    public static @Nullable String failure() {
        return RclNative.failure().map(Throwable::getMessage).orElse(null);
    }

    /**
     * Returns the version of the loaded {@code rcl}, such as {@code 10.4.5}.
     *
     * @return the {@code rcl} version.
     * @throws IllegalStateException if no supported ROS 2 install is loaded.
     */
    public static String rclVersion() {
        return RclNative.version().toString();
    }

    /**
     * Returns the root of the loaded ROS 2 install.
     *
     * @return the install root.
     * @throws IllegalStateException if no supported ROS 2 install is loaded.
     */
    public static Path prefix() {
        return RclNative.prefix();
    }

    private Rclj() {
        throw new AssertionError("instantiation is not allowed");
    }
}
