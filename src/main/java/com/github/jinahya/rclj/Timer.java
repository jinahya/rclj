package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclLayouts;
import com.github.jinahya.rclj.internal.RclNative;
import com.github.jinahya.rclj.internal.RclRet;
import com.github.jinahya.rclj.internal.RclTimer;
import com.github.jinahya.rclj.internal.Rcutils;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.locks.Lock;

import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * A periodic timer ({@code rcl_timer_t}) on a steady clock, in a {@link Context}.
 * <p>
 * A timer does not run code by itself: a {@link WaitSet} or an {@link Executor} reports it ready once a period has
 * elapsed, and {@link #call()} then marks the call and schedules the next one. A timer that is not closed is freed when
 * it becomes unreachable, or when its context is closed.
 * <p>
 * Instances are safe for use by multiple threads.
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/timer.h">timer.h</a>
 */
public final class Timer
        implements AutoCloseable {

    // rcl_clock_type_t
    private static final int RCL_STEADY_TIME = 3;

    // RCL_RET_TIMER_CANCELED
    private static final int RET_TIMER_CANCELED = 801;

    /**
     * Creates a started timer ({@code rcl_timer_init2}).
     *
     * @param context the context.
     * @param period  the period; positive.
     * @return the timer.
     * @throws IllegalArgumentException if {@code period} is not positive.
     * @throws RclException             if {@code rcl_timer_init2} fails.
     * @throws IllegalStateException    if the context is closed.
     */
    public static Timer create(final Context context, final Duration period) {
        Objects.requireNonNull(context, "context is null");
        Objects.requireNonNull(period, "period is null");
        if (period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("not positive period: " + period);
        }
        final long nanos = saturatedNanos(period);
        final State state = new State(context);
        final Lock lock = state.guard.shared();
        try {
            final RclLayouts layouts = RclNative.layouts();
            final MemorySegment allocator = Rcutils.getDefaultAllocator(state.arena);
            final MemorySegment clock = state.arena.allocate(layouts.clock());
            RclRet.check(RclTimer.clockInit(RCL_STEADY_TIME, clock, allocator), "rcl_clock_init");
            state.clock = clock;
            final MemorySegment timer = RclTimer.getZeroInitializedTimer(state.arena);
            RclRet.check(RclTimer.timerInit2(timer, clock, context.state.context(), nanos, MemorySegment.NULL,
                                             allocator, true),
                         "rcl_timer_init2");
            state.timer = timer;
            state.attach();
        } catch (final RuntimeException | Error e) {
            lock.unlock();
            final RclException failure = state.release();
            if (failure != null) {
                e.addSuppressed(failure);
            }
            throw e;
        }
        lock.unlock();
        return new Timer(context, state);
    }

    static long saturatedNanos(final Duration duration) {
        try {
            return duration.toNanos();
        } catch (final ArithmeticException ae) {
            return duration.isNegative() ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
    }

    static final class State
            extends NativeState {

        private State(final Context context) {
            super("timer", context.state.guard, context.state, context);
        }

        @Override
        @Nullable RclException fini() {
            RclException failure = null;
            if (timer != null) {
                final int ret = RclTimer.timerFini(timer);
                if (ret != RclRet.OK) {
                    failure = RclRet.exception(ret, "rcl_timer_fini");
                }
            }
            if (clock != null) {
                final int ret = RclTimer.clockFini(clock);
                if (ret != RclRet.OK) {
                    final RclException e = RclRet.exception(ret, "rcl_clock_fini");
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            }
            return failure;
        }

        MemorySegment timer() {
            checkOpen();
            return Objects.requireNonNull(timer);
        }

        private @Nullable MemorySegment clock;

        private @Nullable MemorySegment timer;
    }

    private Timer(final Context context, final State state) {
        super();
        this.context = context;
        this.state = state;
        cleanable = NativeState.CLEANER.register(this, state);
    }

    /**
     * Finalizes this timer ({@code rcl_timer_fini}); calling it again has no effect.
     *
     * @throws RclException if {@code rcl_timer_fini} fails; the timer is freed anyway.
     */
    @Override
    public void close() {
        final RclException failure = state.release();
        cleanable.clean();
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Returns the context of this timer.
     *
     * @return the context.
     */
    public Context context() {
        return context;
    }

    /**
     * Marks a call of this timer and schedules the next one ({@code rcl_timer_call}); call it when the timer is ready,
     * then run what the timer is for.
     *
     * @return {@code true} if called; {@code false} if this timer is canceled.
     * @throws RclException          if {@code rcl_timer_call} fails.
     * @throws IllegalStateException if this timer is closed.
     */
    public boolean call() {
        final Lock lock = state.guard.shared();
        try {
            synchronized (state) {
                final int ret = RclTimer.timerCall(state.timer());
                if (ret == RET_TIMER_CANCELED) {
                    Rcutils.resetError();
                    return false;
                }
                RclRet.check(ret, "rcl_timer_call");
                return true;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Tells whether a period has elapsed since the last call ({@code rcl_timer_is_ready}).
     *
     * @return {@code true} if ready; {@code false} if not, or canceled.
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this timer is closed.
     */
    public boolean isReady() {
        return flag(RclTimer::timerIsReady, "rcl_timer_is_ready");
    }

    /**
     * Tells whether this timer is canceled ({@code rcl_timer_is_canceled}).
     *
     * @return {@code true} if canceled; {@code false} otherwise.
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this timer is closed.
     */
    public boolean isCanceled() {
        return flag(RclTimer::timerIsCanceled, "rcl_timer_is_canceled");
    }

    /**
     * Cancels this timer ({@code rcl_timer_cancel}): it is no longer ready until {@link #reset() reset}.
     *
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this timer is closed.
     */
    public void cancel() {
        run(RclTimer::timerCancel, "rcl_timer_cancel");
    }

    /**
     * Resets this timer ({@code rcl_timer_reset}): uncancels it and starts a new period now.
     *
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this timer is closed.
     */
    public void reset() {
        run(RclTimer::timerReset, "rcl_timer_reset");
    }

    /**
     * Returns the period of this timer ({@code rcl_timer_get_period}).
     *
     * @return the period.
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this timer is closed.
     */
    public Duration period() {
        return Duration.ofNanos(value(RclTimer::timerGetPeriod, "rcl_timer_get_period"));
    }

    /**
     * Returns the time until the next call ({@code rcl_timer_get_time_until_next_call}); negative if overdue.
     *
     * @return the time until the next call.
     * @throws RclException          if the call fails, for example because this timer is canceled.
     * @throws IllegalStateException if this timer is closed.
     */
    public Duration timeUntilNextCall() {
        return Duration.ofNanos(value(RclTimer::timerGetTimeUntilNextCall, "rcl_timer_get_time_until_next_call"));
    }

    private interface Call {

        int call(MemorySegment timer, MemorySegment out);
    }

    private interface Action {

        int call(MemorySegment timer);
    }

    private boolean flag(final Call call, final String function) {
        final Lock lock = state.guard.shared();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment out = arena.allocate(RclLayouts.BOOL);
            RclRet.check(call.call(state.timer(), out), function);
            return out.get(RclLayouts.BOOL, 0L);
        } finally {
            lock.unlock();
        }
    }

    private long value(final Call call, final String function) {
        final Lock lock = state.guard.shared();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment out = arena.allocate(JAVA_LONG);
            RclRet.check(call.call(state.timer(), out), function);
            return out.get(JAVA_LONG, 0L);
        } finally {
            lock.unlock();
        }
    }

    private void run(final Action action, final String function) {
        final Lock lock = state.guard.shared();
        try {
            synchronized (state) {
                RclRet.check(action.call(state.timer()), function);
            }
        } finally {
            lock.unlock();
        }
    }

    private final Context context;

    final State state;

    private final Cleaner.Cleanable cleanable;
}
