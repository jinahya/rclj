package com.github.jinahya.rclj.internal;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Downcalls into {@code rcl}'s {@code timer.h} and {@code time.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/timer.h">timer.h</a>
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/time.h">time.h</a>
 */
public final class RclTimer {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_ret_t rcl_clock_init(rcl_clock_type_t, rcl_clock_t *, rcl_allocator_t *)
    private static final MethodHandle CLOCK_INIT = RclNative.downcall(
            "rcl_clock_init", FunctionDescriptor.of(RclLayouts.RET, JAVA_INT, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_clock_fini(rcl_clock_t *)
    private static final MethodHandle CLOCK_FINI = RclNative.downcall(
            "rcl_clock_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_clock_get_now(rcl_clock_t *, rcl_time_point_value_t *)
    private static final MethodHandle CLOCK_GET_NOW = RclNative.downcall(
            "rcl_clock_get_now", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_timer_t rcl_get_zero_initialized_timer(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_TIMER = RclNative.downcall(
            "rcl_get_zero_initialized_timer", FunctionDescriptor.of(L.timer()));

    // rcl_ret_t rcl_timer_init2(rcl_timer_t *, rcl_clock_t *, rcl_context_t *, int64_t, const rcl_timer_callback_t,
    // rcl_allocator_t, bool)
    private static final MethodHandle TIMER_INIT2 = RclNative.downcall(
            "rcl_timer_init2",
            FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS, JAVA_LONG, ADDRESS, L.allocator(),
                                  RclLayouts.BOOL));

    // rcl_ret_t rcl_timer_fini(rcl_timer_t *)
    private static final MethodHandle TIMER_FINI = RclNative.downcall(
            "rcl_timer_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_timer_call(rcl_timer_t *)
    private static final MethodHandle TIMER_CALL = RclNative.downcall(
            "rcl_timer_call", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_timer_is_ready(const rcl_timer_t *, bool *)
    private static final MethodHandle TIMER_IS_READY = RclNative.downcall(
            "rcl_timer_is_ready", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_timer_cancel(rcl_timer_t *)
    private static final MethodHandle TIMER_CANCEL = RclNative.downcall(
            "rcl_timer_cancel", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_timer_is_canceled(const rcl_timer_t *, bool *)
    private static final MethodHandle TIMER_IS_CANCELED = RclNative.downcall(
            "rcl_timer_is_canceled", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_timer_reset(rcl_timer_t *)
    private static final MethodHandle TIMER_RESET = RclNative.downcall(
            "rcl_timer_reset", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_timer_get_period(const rcl_timer_t *, int64_t *)
    private static final MethodHandle TIMER_GET_PERIOD = RclNative.downcall(
            "rcl_timer_get_period", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_timer_get_time_until_next_call(const rcl_timer_t *, int64_t *)
    private static final MethodHandle TIMER_GET_TIME_UNTIL_NEXT_CALL = RclNative.downcall(
            "rcl_timer_get_time_until_next_call", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    /**
     * {@code rcl_clock_init}.
     *
     * @param clockType the {@code rcl_clock_type_t}.
     * @param clock     the {@code rcl_clock_t *}.
     * @param allocator the {@code rcl_allocator_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int clockInit(final int clockType, final MemorySegment clock, final MemorySegment allocator) {
        try {
            return (int) CLOCK_INIT.invokeExact(clockType, clock, allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_clock_fini}.
     *
     * @param clock the {@code rcl_clock_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int clockFini(final MemorySegment clock) {
        try {
            return (int) CLOCK_FINI.invokeExact(clock);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_clock_get_now}.
     *
     * @param clock          the {@code rcl_clock_t *}.
     * @param timePointValue the {@code rcl_time_point_value_t *} (int64 nanoseconds) to put the time in.
     * @return the {@code rcl_ret_t}.
     */
    public static int clockGetNow(final MemorySegment clock, final MemorySegment timePointValue) {
        try {
            return (int) CLOCK_GET_NOW.invokeExact(clock, timePointValue);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_get_zero_initialized_timer}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment getZeroInitializedTimer(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_TIMER.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_init2}.
     *
     * @param timer     the {@code rcl_timer_t *}.
     * @param clock     the {@code rcl_clock_t *}.
     * @param context   the {@code rcl_context_t *}.
     * @param period    the period in nanoseconds.
     * @param callback  the {@code rcl_timer_callback_t}; may be {@code NULL}.
     * @param allocator the {@code rcl_allocator_t}.
     * @param autostart whether the timer starts right away.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerInit2(final MemorySegment timer, final MemorySegment clock, final MemorySegment context,
                                 final long period, final MemorySegment callback, final MemorySegment allocator,
                                 final boolean autostart) {
        try {
            return (int) TIMER_INIT2.invokeExact(timer, clock, context, period, callback, allocator, autostart);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_fini}.
     *
     * @param timer the {@code rcl_timer_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerFini(final MemorySegment timer) {
        try {
            return (int) TIMER_FINI.invokeExact(timer);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_call}.
     *
     * @param timer the {@code rcl_timer_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerCall(final MemorySegment timer) {
        try {
            return (int) TIMER_CALL.invokeExact(timer);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_is_ready}.
     *
     * @param timer   the {@code rcl_timer_t *}.
     * @param isReady the {@code bool *} to put the result in.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerIsReady(final MemorySegment timer, final MemorySegment isReady) {
        try {
            return (int) TIMER_IS_READY.invokeExact(timer, isReady);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_cancel}.
     *
     * @param timer the {@code rcl_timer_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerCancel(final MemorySegment timer) {
        try {
            return (int) TIMER_CANCEL.invokeExact(timer);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_is_canceled}.
     *
     * @param timer      the {@code rcl_timer_t *}.
     * @param isCanceled the {@code bool *} to put the result in.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerIsCanceled(final MemorySegment timer, final MemorySegment isCanceled) {
        try {
            return (int) TIMER_IS_CANCELED.invokeExact(timer, isCanceled);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_reset}.
     *
     * @param timer the {@code rcl_timer_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerReset(final MemorySegment timer) {
        try {
            return (int) TIMER_RESET.invokeExact(timer);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_get_period}.
     *
     * @param timer  the {@code rcl_timer_t *}.
     * @param period the {@code int64_t *} to put the period, in nanoseconds, in.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerGetPeriod(final MemorySegment timer, final MemorySegment period) {
        try {
            return (int) TIMER_GET_PERIOD.invokeExact(timer, period);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_timer_get_time_until_next_call}.
     *
     * @param timer             the {@code rcl_timer_t *}.
     * @param timeUntilNextCall the {@code int64_t *} to put the time, in nanoseconds, in.
     * @return the {@code rcl_ret_t}.
     */
    public static int timerGetTimeUntilNextCall(final MemorySegment timer, final MemorySegment timeUntilNextCall) {
        try {
            return (int) TIMER_GET_TIME_UNTIL_NEXT_CALL.invokeExact(timer, timeUntilNextCall);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclTimer() {
        throw new AssertionError("instantiation is not allowed");
    }
}
