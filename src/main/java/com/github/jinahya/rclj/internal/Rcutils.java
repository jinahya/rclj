package com.github.jinahya.rclj.internal;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

/**
 * Downcalls into {@code rcutils}: the allocator and the thread-local error state.
 *
 * @see <a href="https://github.com/ros2/rcutils/blob/rolling/include/rcutils/allocator.h">allocator.h</a>
 * @see <a href="https://github.com/ros2/rcutils/blob/rolling/include/rcutils/error_handling.h">error_handling.h</a>
 */
public final class Rcutils {

    private static final RclLayouts L = RclNative.layouts();

    // rcutils_allocator_t rcutils_get_default_allocator(void)
    private static final MethodHandle GET_DEFAULT_ALLOCATOR = RclNative.downcall(
            "rcutils_get_default_allocator", FunctionDescriptor.of(L.allocator()));

    // bool rcutils_error_is_set(void)
    private static final MethodHandle ERROR_IS_SET = RclNative.downcall(
            "rcutils_error_is_set", FunctionDescriptor.of(RclLayouts.BOOL));

    // rcutils_error_string_t rcutils_get_error_string(void)
    private static final MethodHandle GET_ERROR_STRING = RclNative.downcall(
            "rcutils_get_error_string", FunctionDescriptor.of(L.errorString()));

    // void rcutils_reset_error(void)
    private static final MethodHandle RESET_ERROR = RclNative.downcall(
            "rcutils_reset_error", FunctionDescriptor.ofVoid());

    /**
     * Returns the default allocator, by value.
     *
     * @param allocator where to put the returned {@code rcutils_allocator_t}.
     * @return the {@code rcutils_allocator_t}.
     */
    public static MemorySegment getDefaultAllocator(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_DEFAULT_ALLOCATOR.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Tells whether an error is set in the current thread.
     *
     * @return {@code true} if an error is set; {@code false} otherwise.
     */
    public static boolean errorIsSet() {
        try {
            return (boolean) ERROR_IS_SET.invokeExact();
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Returns the error message set in the current thread.
     *
     * @return the error message; empty if none is set.
     */
    public static String getErrorString() {
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment string = (MemorySegment) GET_ERROR_STRING.invokeExact((SegmentAllocator) arena);
            return string.getString(0L);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Clears the error set in the current thread.
     */
    public static void resetError() {
        try {
            RESET_ERROR.invokeExact();
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private Rcutils() {
        throw new AssertionError("instantiation is not allowed");
    }
}
