package com.github.jinahya.rclj.internal;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;

/**
 * Downcalls into {@code rcl}'s {@code guard_condition.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/guard_condition.h">guard_condition.h</a>
 */
public final class RclGuardCondition {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_guard_condition_t rcl_get_zero_initialized_guard_condition(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_GUARD_CONDITION = RclNative.downcall(
            "rcl_get_zero_initialized_guard_condition", FunctionDescriptor.of(L.guardCondition()));

    // rcl_guard_condition_options_t rcl_guard_condition_get_default_options(void)
    private static final MethodHandle GUARD_CONDITION_GET_DEFAULT_OPTIONS = RclNative.downcall(
            "rcl_guard_condition_get_default_options", FunctionDescriptor.of(L.guardConditionOptions()));

    // rcl_ret_t rcl_guard_condition_init(rcl_guard_condition_t *, rcl_context_t *, const rcl_guard_condition_options_t)
    private static final MethodHandle GUARD_CONDITION_INIT = RclNative.downcall(
            "rcl_guard_condition_init",
            FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, L.guardConditionOptions()));

    // rcl_ret_t rcl_guard_condition_fini(rcl_guard_condition_t *)
    private static final MethodHandle GUARD_CONDITION_FINI = RclNative.downcall(
            "rcl_guard_condition_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_trigger_guard_condition(rcl_guard_condition_t *)
    private static final MethodHandle TRIGGER_GUARD_CONDITION = RclNative.downcall(
            "rcl_trigger_guard_condition", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    /**
     * {@code rcl_get_zero_initialized_guard_condition}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment getZeroInitializedGuardCondition(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_GUARD_CONDITION.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_guard_condition_get_default_options}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment guardConditionGetDefaultOptions(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GUARD_CONDITION_GET_DEFAULT_OPTIONS.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_guard_condition_init}.
     *
     * @param guardCondition the {@code rcl_guard_condition_t *}.
     * @param context        the {@code rcl_context_t *}.
     * @param options        the {@code rcl_guard_condition_options_t}.
     * @return the {@code rcl_ret_t}.
     */
    public static int guardConditionInit(final MemorySegment guardCondition, final MemorySegment context,
                                         final MemorySegment options) {
        try {
            return (int) GUARD_CONDITION_INIT.invokeExact(guardCondition, context, options);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_guard_condition_fini}.
     *
     * @param guardCondition the {@code rcl_guard_condition_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int guardConditionFini(final MemorySegment guardCondition) {
        try {
            return (int) GUARD_CONDITION_FINI.invokeExact(guardCondition);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_trigger_guard_condition}.
     *
     * @param guardCondition the {@code rcl_guard_condition_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int triggerGuardCondition(final MemorySegment guardCondition) {
        try {
            return (int) TRIGGER_GUARD_CONDITION.invokeExact(guardCondition);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclGuardCondition() {
        throw new AssertionError("instantiation is not allowed");
    }
}
