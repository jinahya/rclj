package com.github.jinahya.rclj;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A single-threaded executor: runs callbacks for subscriptions with messages and timers that are ready, on the thread
 * that calls {@link #spinOnce(Duration)} or {@link #spin()}.
 * {@snippet :
 * try (var executor = Executor.create(context)) {
 *     executor.add(subscription, message -> System.out.println(message.getString("data")));
 *     executor.add(timer, () -> publisher.publish(message));
 *     executor.spin(); // until stop() or the context is shut down
 * }
 *} A callback gets a message that is closed after the callback returns; {@linkplain Message#copyFrom(Message) copy} it
 * to keep it. An exception thrown by a callback propagates out of {@code spinOnce} or {@code spin}.
 * <p>
 * {@link #add(Subscription, Consumer) add}, {@link #remove(Subscription) remove}, {@link #stop()} and {@link #close()}
 * are safe for use by multiple threads; spins run one at a time.
 */
public final class Executor
        implements AutoCloseable {

    /**
     * Creates an executor.
     *
     * @param context the context of the subscriptions and timers to add.
     * @return the executor.
     * @throws RclException          if creating its wait set fails.
     * @throws IllegalStateException if the context is closed.
     */
    public static Executor create(final Context context) {
        return new Executor(WaitSet.create(Objects.requireNonNull(context, "context is null")));
    }

    private Executor(final WaitSet waitSet) {
        super();
        this.waitSet = waitSet;
    }

    /**
     * Closes the wait set of this executor; the subscriptions and timers are not closed.
     */
    @Override
    public void close() {
        stopped = true;
        waitSet.close();
    }

    /**
     * Adds, or replaces, the callback of a subscription.
     *
     * @param subscription the subscription, of this executor's context.
     * @param callback     the callback, which gets each message taken.
     * @return this executor.
     * @throws IllegalArgumentException if the subscription is of another context.
     */
    public Executor add(final Subscription subscription, final Consumer<? super Message> callback) {
        Objects.requireNonNull(subscription, "subscription is null");
        Objects.requireNonNull(callback, "callback is null");
        if (subscription.node().context() != waitSet.context()) {
            throw new IllegalArgumentException(subscription + " is of another context");
        }
        synchronized (subscriptions) {
            subscriptions.put(subscription, callback);
        }
        waitSet.wakeup();
        return this;
    }

    /**
     * Adds, or replaces, the callback of a timer.
     *
     * @param timer    the timer, of this executor's context.
     * @param callback the callback, run on each call of the timer.
     * @return this executor.
     * @throws IllegalArgumentException if the timer is of another context.
     */
    public Executor add(final Timer timer, final Runnable callback) {
        Objects.requireNonNull(timer, "timer is null");
        Objects.requireNonNull(callback, "callback is null");
        if (timer.context() != waitSet.context()) {
            throw new IllegalArgumentException(timer + " is of another context");
        }
        synchronized (timers) {
            timers.put(timer, callback);
        }
        waitSet.wakeup();
        return this;
    }

    /**
     * Removes a subscription; do it before closing the subscription while spinning.
     *
     * @param subscription the subscription.
     * @return {@code true} if it was added; {@code false} otherwise.
     */
    public boolean remove(final Subscription subscription) {
        final boolean removed;
        synchronized (subscriptions) {
            removed = subscriptions.remove(subscription) != null;
        }
        waitSet.wakeup();
        return removed;
    }

    /**
     * Removes a timer; do it before closing the timer while spinning.
     *
     * @param timer the timer.
     * @return {@code true} if it was added; {@code false} otherwise.
     */
    public boolean remove(final Timer timer) {
        final boolean removed;
        synchronized (timers) {
            removed = timers.remove(timer) != null;
        }
        waitSet.wakeup();
        return removed;
    }

    /**
     * Waits for work, then runs the callbacks of what is ready: each ready timer once, and each ready subscription for
     * one message.
     *
     * @param timeout how long to wait at most; {@code null} to wait without limit, {@link Duration#ZERO} not to wait.
     * @return the number of callbacks run; {@code 0} after a timeout or a wake-up.
     * @throws RclException          if an {@code rcl} function fails.
     * @throws IllegalStateException if this executor, or an added subscription or timer, is closed.
     */
    public int spinOnce(final @Nullable Duration timeout) {
        return spinOnce(timeout, false);
    }

    // with ending, a wait that fails because this executor or the context was closed or shut down returns -1
    private int spinOnce(final @Nullable Duration timeout, final boolean ending) {
        synchronized (spinLock) {
            final Map<Subscription, Consumer<? super Message>> s;
            synchronized (subscriptions) {
                s = new LinkedHashMap<>(subscriptions);
            }
            final Map<Timer, Runnable> t;
            synchronized (timers) {
                t = new LinkedHashMap<>(timers);
            }
            final WaitSet.Ready ready;
            try {
                ready = waitSet.wait(s.keySet(), t.keySet(), timeout);
            } catch (final IllegalStateException | RclException e) {
                if (ending && (stopped || !waitSet.context().isValid())) {
                    return -1; // closed or shut down while waiting
                }
                throw e;
            }
            // callbacks run outside the catch above, so that their exceptions always propagate
            int count = 0;
            for (final Timer timer : ready.timers()) {
                if (timer.call()) {
                    t.get(timer).run();
                    count++;
                }
            }
            for (final Subscription subscription : ready.subscriptions()) {
                final Message message = subscription.take().orElse(null);
                if (message != null) {
                    try (message) {
                        s.get(subscription).accept(message);
                    }
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * Spins until {@link #stop()} is called, this executor is closed, or the context is shut down or closed.
     *
     * @throws RclException if an {@code rcl} function fails.
     */
    public void spin() {
        stopped = false;
        while (!stopped && waitSet.context().isValid()) {
            if (spinOnce(null, true) < 0) {
                return;
            }
        }
    }

    /**
     * Makes {@link #spin()} return; it is safe to call from any thread, including from a callback.
     */
    public void stop() {
        stopped = true;
        waitSet.wakeup();
    }

    /**
     * Returns the subscriptions added to this executor.
     *
     * @return a snapshot of the subscriptions.
     */
    public List<Subscription> subscriptions() {
        synchronized (subscriptions) {
            return List.copyOf(new ArrayList<>(subscriptions.keySet()));
        }
    }

    /**
     * Returns the timers added to this executor.
     *
     * @return a snapshot of the timers.
     */
    public List<Timer> timers() {
        synchronized (timers) {
            return List.copyOf(new ArrayList<>(timers.keySet()));
        }
    }

    private final WaitSet waitSet;

    private final Map<Subscription, Consumer<? super Message>> subscriptions = new LinkedHashMap<>();

    private final Map<Timer, Runnable> timers = new LinkedHashMap<>();

    private final Object spinLock = new Object();

    private volatile boolean stopped;
}
