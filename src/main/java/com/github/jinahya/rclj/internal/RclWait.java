package com.github.jinahya.rclj.internal;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Downcalls into {@code rcl}'s {@code wait.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/wait.h">wait.h</a>
 */
public final class RclWait {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_wait_set_t rcl_get_zero_initialized_wait_set(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_WAIT_SET = RclNative.downcall(
            "rcl_get_zero_initialized_wait_set", FunctionDescriptor.of(L.waitSet()));

    // rcl_ret_t rcl_wait_set_init(rcl_wait_set_t *, size_t, size_t, size_t, size_t, size_t, size_t, rcl_context_t *,
    // rcl_allocator_t)
    private static final MethodHandle WAIT_SET_INIT = RclNative.downcall(
            "rcl_wait_set_init",
            FunctionDescriptor.of(RclLayouts.RET, ADDRESS, RclLayouts.SIZE_T, RclLayouts.SIZE_T, RclLayouts.SIZE_T,
                                  RclLayouts.SIZE_T, RclLayouts.SIZE_T, RclLayouts.SIZE_T, ADDRESS, L.allocator()));

    // rcl_ret_t rcl_wait_set_fini(rcl_wait_set_t *)
    private static final MethodHandle WAIT_SET_FINI = RclNative.downcall(
            "rcl_wait_set_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_wait_set_clear(rcl_wait_set_t *)
    private static final MethodHandle WAIT_SET_CLEAR = RclNative.downcall(
            "rcl_wait_set_clear", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_wait_set_resize(rcl_wait_set_t *, size_t, size_t, size_t, size_t, size_t, size_t)
    private static final MethodHandle WAIT_SET_RESIZE = RclNative.downcall(
            "rcl_wait_set_resize",
            FunctionDescriptor.of(RclLayouts.RET, ADDRESS, RclLayouts.SIZE_T, RclLayouts.SIZE_T, RclLayouts.SIZE_T,
                                  RclLayouts.SIZE_T, RclLayouts.SIZE_T, RclLayouts.SIZE_T));

    // rcl_ret_t rcl_wait_set_add_subscription(rcl_wait_set_t *, const rcl_subscription_t *, size_t *)
    private static final MethodHandle WAIT_SET_ADD_SUBSCRIPTION = RclNative.downcall(
            "rcl_wait_set_add_subscription", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_wait_set_add_guard_condition(rcl_wait_set_t *, const rcl_guard_condition_t *, size_t *)
    private static final MethodHandle WAIT_SET_ADD_GUARD_CONDITION = RclNative.downcall(
            "rcl_wait_set_add_guard_condition", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_wait_set_add_timer(rcl_wait_set_t *, const rcl_timer_t *, size_t *)
    private static final MethodHandle WAIT_SET_ADD_TIMER = RclNative.downcall(
            "rcl_wait_set_add_timer", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS));

    // bool rcl_wait_set_is_valid(const rcl_wait_set_t *)
    private static final MethodHandle WAIT_SET_IS_VALID = RclNative.downcall(
            "rcl_wait_set_is_valid", FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS));

    // rcl_ret_t rcl_wait(rcl_wait_set_t *, int64_t)
    private static final MethodHandle WAIT_SET_WAIT = RclNative.downcall(
            "rcl_wait", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, JAVA_LONG));

    /**
     * {@code rcl_get_zero_initialized_wait_set}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment getZeroInitializedWaitSet(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_WAIT_SET.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_init}.
     *
     * @param waitSet         the {@code rcl_wait_set_t *}.
     * @param subscriptions   the number of subscriptions.
     * @param guardConditions the number of guard conditions.
     * @param timers          the number of timers.
     * @param clients         the number of clients.
     * @param services        the number of services.
     * @param events          the number of events.
     * @param context         the {@code rcl_context_t *}.
     * @param allocator       the {@code rcl_allocator_t}.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetInit(final MemorySegment waitSet, final long subscriptions, final long guardConditions,
                                  final long timers, final long clients, final long services, final long events,
                                  final MemorySegment context, final MemorySegment allocator) {
        try {
            return (int) WAIT_SET_INIT.invokeExact(waitSet, subscriptions, guardConditions, timers, clients, services,
                                                   events, context, allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_fini}.
     *
     * @param waitSet the {@code rcl_wait_set_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetFini(final MemorySegment waitSet) {
        try {
            return (int) WAIT_SET_FINI.invokeExact(waitSet);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_clear}.
     *
     * @param waitSet the {@code rcl_wait_set_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetClear(final MemorySegment waitSet) {
        try {
            return (int) WAIT_SET_CLEAR.invokeExact(waitSet);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_resize}.
     *
     * @param waitSet         the {@code rcl_wait_set_t *}.
     * @param subscriptions   the number of subscriptions.
     * @param guardConditions the number of guard conditions.
     * @param timers          the number of timers.
     * @param clients         the number of clients.
     * @param services        the number of services.
     * @param events          the number of events.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetResize(final MemorySegment waitSet, final long subscriptions, final long guardConditions,
                                    final long timers, final long clients, final long services, final long events) {
        try {
            return (int) WAIT_SET_RESIZE.invokeExact(waitSet, subscriptions, guardConditions, timers, clients, services,
                                                     events);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_add_subscription}.
     *
     * @param waitSet      the {@code rcl_wait_set_t *}.
     * @param subscription the {@code rcl_subscription_t *}.
     * @param index        the {@code size_t *} to put the index in; may be {@code NULL}.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetAddSubscription(final MemorySegment waitSet, final MemorySegment subscription,
                                             final MemorySegment index) {
        try {
            return (int) WAIT_SET_ADD_SUBSCRIPTION.invokeExact(waitSet, subscription, index);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_add_guard_condition}.
     *
     * @param waitSet        the {@code rcl_wait_set_t *}.
     * @param guardCondition the {@code const rcl_guard_condition_t *}.
     * @param index          the {@code size_t *} to put the index in; may be {@code NULL}.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetAddGuardCondition(final MemorySegment waitSet, final MemorySegment guardCondition,
                                               final MemorySegment index) {
        try {
            return (int) WAIT_SET_ADD_GUARD_CONDITION.invokeExact(waitSet, guardCondition, index);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_add_timer}.
     *
     * @param waitSet the {@code rcl_wait_set_t *}.
     * @param timer   the {@code const rcl_timer_t *}.
     * @param index   the {@code size_t *} to put the index in; may be {@code NULL}.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetAddTimer(final MemorySegment waitSet, final MemorySegment timer,
                                      final MemorySegment index) {
        try {
            return (int) WAIT_SET_ADD_TIMER.invokeExact(waitSet, timer, index);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait_set_is_valid}.
     *
     * @param waitSet the {@code rcl_wait_set_t *}.
     * @return the returned value.
     */
    public static boolean waitSetIsValid(final MemorySegment waitSet) {
        try {
            return (boolean) WAIT_SET_IS_VALID.invokeExact(waitSet);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_wait}.
     *
     * @param waitSet the {@code rcl_wait_set_t *}.
     * @param timeout the timeout in nanoseconds; negative to block, {@code 0} not to.
     * @return the {@code rcl_ret_t}.
     */
    public static int waitSetWait(final MemorySegment waitSet, final long timeout) {
        try {
            return (int) WAIT_SET_WAIT.invokeExact(waitSet, timeout);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclWait() {
        throw new AssertionError("instantiation is not allowed");
    }
}
