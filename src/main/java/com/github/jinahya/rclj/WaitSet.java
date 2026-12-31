package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclGuardCondition;
import com.github.jinahya.rclj.internal.RclNative;
import com.github.jinahya.rclj.internal.RclRet;
import com.github.jinahya.rclj.internal.RclWait;
import com.github.jinahya.rclj.internal.Rcutils;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.ref.Cleaner;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.Lock;

import static java.lang.foreign.ValueLayout.ADDRESS;

/**
 * A wait set ({@code rcl_wait_set_t}): waits until subscriptions have messages or timers are ready.
 * {@snippet :
 * try (var waitSet = WaitSet.create(context)) {
 *     var ready = waitSet.wait(List.of(subscription), List.of(timer), Duration.ofSeconds(1));
 *     for (var s : ready.subscriptions()) {
 *         s.take().ifPresent(m -> { try (m) { System.out.println(m); }});
 *     }
 * }
 *} A wait returns early, with nothing ready, when {@link #wakeup()} is called, or when something in the same context
 * is being closed (which waits for running waits to end). A subscription or timer can be in one running wait at a time,
 * as {@code rcl} requires.
 * <p>
 * {@link #wakeup()} and {@link #close()} are safe for use by multiple threads; waits on one wait set run one at a
 * time.
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/wait.h">wait.h</a>
 */
public final class WaitSet
        implements AutoCloseable {

    /**
     * What a wait found ready.
     *
     * @param subscriptions the subscriptions that have messages.
     * @param timers        the timers that are ready.
     */
    public record Ready(List<Subscription> subscriptions, List<Timer> timers) {

        /**
         * Creates a new instance.
         *
         * @param subscriptions the subscriptions that have messages.
         * @param timers        the timers that are ready.
         */
        public Ready {
            subscriptions = List.copyOf(subscriptions);
            timers = List.copyOf(timers);
        }

        /**
         * Tells whether nothing is ready, as after a timeout or a wake-up.
         *
         * @return {@code true} if nothing is ready; {@code false} otherwise.
         */
        public boolean isEmpty() {
            return subscriptions.isEmpty() && timers.isEmpty();
        }
    }

    // RCL_RET_TIMEOUT
    private static final int RET_TIMEOUT = 2;

    /**
     * Creates a wait set ({@code rcl_wait_set_init}).
     *
     * @param context the context of what will be waited on.
     * @return the wait set.
     * @throws RclException          if {@code rcl_wait_set_init} fails.
     * @throws IllegalStateException if the context is closed.
     */
    public static WaitSet create(final Context context) {
        Objects.requireNonNull(context, "context is null");
        final State state = new State(context);
        final Lock lock = state.guard.shared();
        try {
            final MemorySegment guardCondition = RclGuardCondition.getZeroInitializedGuardCondition(state.arena);
            RclRet.check(RclGuardCondition.guardConditionInit(
                                 guardCondition, context.state.context(),
                                 RclGuardCondition.guardConditionGetDefaultOptions(state.arena)),
                         "rcl_guard_condition_init");
            state.guardCondition = guardCondition;
            final MemorySegment waitSet = RclWait.getZeroInitializedWaitSet(state.arena);
            RclRet.check(RclWait.waitSetInit(waitSet, 0L, 1L, 0L, 0L, 0L, 0L, context.state.context(),
                                             Rcutils.getDefaultAllocator(state.arena)),
                         "rcl_wait_set_init");
            state.waitSet = waitSet;
            state.attach();
            state.guard.addWaker(state.waker);
        } catch (final RuntimeException | Error e) {
            lock.unlock();
            final RclException failure = state.release();
            if (failure != null) {
                e.addSuppressed(failure);
            }
            throw e;
        }
        lock.unlock();
        return new WaitSet(context, state);
    }

    static final class State
            extends NativeState {

        private State(final Context context) {
            super("wait set", context.state.guard, context.state, context);
        }

        @Override
        @Nullable RclException fini() {
            guard.removeWaker(waker); // before the guard condition goes
            RclException failure = null;
            if (waitSet != null) {
                final int ret = RclWait.waitSetFini(waitSet);
                if (ret != RclRet.OK) {
                    failure = RclRet.exception(ret, "rcl_wait_set_fini");
                }
            }
            if (guardCondition != null) {
                final int ret = RclGuardCondition.guardConditionFini(guardCondition);
                if (ret != RclRet.OK) {
                    final RclException e = RclRet.exception(ret, "rcl_guard_condition_fini");
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            }
            return failure;
        }

        // called under the waker lock of the guard, so never after fini
        private void trigger() {
            if (guardCondition != null && RclGuardCondition.triggerGuardCondition(guardCondition) != RclRet.OK) {
                Rcutils.resetError();
            }
        }

        private final Runnable waker = this::trigger;

        private @Nullable MemorySegment guardCondition;

        private @Nullable MemorySegment waitSet;
    }

    private WaitSet(final Context context, final State state) {
        super();
        this.context = context;
        this.state = state;
        cleanable = NativeState.CLEANER.register(this, state);
    }

    /**
     * Finalizes this wait set ({@code rcl_wait_set_fini}); calling it again has no effect. A running wait is woken
     * first.
     *
     * @throws RclException if an {@code rcl} function fails; the wait set is freed anyway.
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
     * Returns the context of this wait set.
     *
     * @return the context.
     */
    public Context context() {
        return context;
    }

    /**
     * Makes the running wait, or else the next one, return with nothing ready ({@code rcl_trigger_guard_condition}).
     */
    public void wakeup() {
        state.guard.wakeOne(state.waker);
    }

    /**
     * Waits until a subscription has a message, a timer is ready, the timeout elapses, or a wake-up
     * ({@code rcl_wait}).
     *
     * @param subscriptions the subscriptions to wait on, of this wait set's context.
     * @param timers        the timers to wait on, of this wait set's context.
     * @param timeout       how long to wait at most; {@code null} to wait without limit, {@link Duration#ZERO} not to
     *                      wait.
     * @return what is ready; empty after a timeout or a wake-up.
     * @throws IllegalArgumentException if a subscription or timer is of another context, or is in a running wait of
     *                                  another wait set.
     * @throws RclException             if {@code rcl_wait} fails, for example because the context is shut down.
     * @throws IllegalStateException    if this wait set, a subscription or a timer is closed.
     */
    public Ready wait(final Collection<Subscription> subscriptions, final Collection<Timer> timers,
                      final @Nullable Duration timeout) {
        final List<Subscription> s = List.copyOf(new LinkedHashSet<>(subscriptions));
        final List<Timer> t = List.copyOf(new LinkedHashSet<>(timers));
        for (final Subscription subscription : s) {
            if (subscription.state.guard != state.guard) {
                throw new IllegalArgumentException(subscription + " is of another context");
            }
        }
        for (final Timer timer : t) {
            if (timer.state.guard != state.guard) {
                throw new IllegalArgumentException(timer + " is of another context");
            }
        }
        final long nanos = timeout == null ? -1L : Math.max(0L, Timer.saturatedNanos(timeout));
        final List<NativeState> entities = new ArrayList<>(s.size() + t.size());
        s.forEach(subscription -> entities.add(subscription.state));
        t.forEach(timer -> entities.add(timer.state));
        // one wait at a time on this wait set; taken before the shared lock, so that a wait queued here does not hold
        // the shared lock while it waits for the running one, which would block a release
        synchronized (state) {
            final Lock lock = state.guard.shared();
            try {
                final MemorySegment waitSet = waitSet();
                if (state.guard.isExclusivePending()) {
                    return new Ready(List.of(), List.of()); // something is being closed; let it
                }
                state.guard.reserve(entities);
                try {
                    RclRet.check(RclWait.waitSetClear(waitSet), "rcl_wait_set_clear");
                    RclRet.check(RclWait.waitSetResize(waitSet, s.size(), 1L, t.size(), 0L, 0L, 0L),
                                 "rcl_wait_set_resize");
                    for (final Subscription subscription : s) {
                        RclRet.check(RclWait.waitSetAddSubscription(waitSet, subscription.state.subscription(),
                                                                    MemorySegment.NULL),
                                     "rcl_wait_set_add_subscription");
                    }
                    for (final Timer timer : t) {
                        RclRet.check(RclWait.waitSetAddTimer(waitSet, timer.state.timer(), MemorySegment.NULL),
                                     "rcl_wait_set_add_timer");
                    }
                    RclRet.check(RclWait.waitSetAddGuardCondition(
                                         waitSet, Objects.requireNonNull(state.guardCondition), MemorySegment.NULL),
                                 "rcl_wait_set_add_guard_condition");
                    final int ret = RclWait.waitSetWait(waitSet, nanos);
                    if (ret == RET_TIMEOUT) {
                        Rcutils.resetError();
                        return new Ready(List.of(), List.of());
                    }
                    RclRet.check(ret, "rcl_wait");
                    // rcl_wait sets the entries that are not ready to NULL
                    return new Ready(ready(waitSet, "subscriptions", s), ready(waitSet, "timers", t));
                } finally {
                    state.guard.unreserve(entities);
                }
            } finally {
                lock.unlock();
            }
        }
    }

    private MemorySegment waitSet() {
        state.checkOpen();
        return Objects.requireNonNull(state.waitSet);
    }

    private static <T> List<T> ready(final MemorySegment waitSet, final String array, final List<T> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        final StructLayout layout = RclNative.layouts().waitSet();
        final MemorySegment pointers = waitSet.reinterpret(layout.byteSize())
                .get(ADDRESS, layout.byteOffset(PathElement.groupElement(array)))
                .reinterpret(ADDRESS.byteSize() * entities.size());
        final List<T> ready = new ArrayList<>();
        for (int i = 0; i < entities.size(); i++) {
            if (!pointers.getAtIndex(ADDRESS, i).equals(MemorySegment.NULL)) {
                ready.add(entities.get(i));
            }
        }
        return ready;
    }

    private final Context context;

    final State state;

    private final Cleaner.Cleanable cleanable;
}
