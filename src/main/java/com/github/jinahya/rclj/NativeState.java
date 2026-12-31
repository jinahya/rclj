package com.github.jinahya.rclj;

import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.ref.Cleaner;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * The native state of an rclj object ({@link Context}, {@link Node}, {@link Publisher}, ...), kept apart from the
 * object so that a {@link Cleaner} can release it after the object becomes unreachable.
 * <p>
 * States form a tree rooted at a context: releasing a state releases its children first, in reverse order of creation,
 * so that, for example, a node is never finalized before its publishers. A child state holds its parent
 * <em>object</em>, which keeps the parent from being cleaned while the child is not released.
 * <p>
 * All states of a context share one {@link Guard}: operations run under its shared lock, and releasing runs under its
 * exclusive lock, so that nothing is released while another thread uses it (for example in {@code rcl_wait}).
 */
abstract class NativeState
        implements Runnable {

    static final Cleaner CLEANER = Cleaner.create();

    /**
     * The lock shared by the states of one context, and the wake-ups that make waits give it up.
     */
    static final class Guard {

        // fair, so that a waiting release is not starved by a stream of waits
        private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock(true);

        private final Set<Runnable> wakers = new LinkedHashSet<>();

        // releases waiting for the exclusive lock; waits do not block while there are any
        private final AtomicInteger pendingExclusive = new AtomicInteger();

        // the subscriptions and timers in a running wait; rcl forbids waiting on one in two wait sets at once
        private final Set<NativeState> reserved = new HashSet<>();

        /**
         * Locks for an operation; many may run at once.
         *
         * @return the lock to unlock.
         */
        Lock shared() {
            final Lock shared = lock.readLock();
            shared.lock();
            return shared;
        }

        /**
         * Wakes the waits of this context, then locks for a release, which waits for running operations to end.
         *
         * @return the lock to unlock.
         */
        Lock exclusive() {
            final Lock exclusive = lock.writeLock();
            if (lock.isWriteLockedByCurrentThread()) {
                exclusive.lock();
                return exclusive;
            }
            // count first, so that a wait starting after the wake-ups sees it and does not block
            pendingExclusive.incrementAndGet();
            try {
                wakeAll();
                exclusive.lock();
            } finally {
                pendingExclusive.decrementAndGet();
            }
            return exclusive;
        }

        /**
         * Tells whether a release is waiting for the exclusive lock; a wait must then return instead of blocking.
         *
         * @return {@code true} if a release is pending; {@code false} otherwise.
         */
        boolean isExclusivePending() {
            return pendingExclusive.get() > 0;
        }

        /**
         * Reserves states for a wait.
         *
         * @param states the states.
         * @throws IllegalArgumentException if one is already in another running wait.
         */
        void reserve(final List<? extends NativeState> states) {
            synchronized (reserved) {
                for (final NativeState state : states) {
                    if (reserved.contains(state)) {
                        throw new IllegalArgumentException(
                                "a " + state.kind + " is already being waited on in another wait set");
                    }
                }
                reserved.addAll(states);
            }
        }

        void unreserve(final List<? extends NativeState> states) {
            synchronized (reserved) {
                states.forEach(reserved::remove);
            }
        }

        void wakeAll() {
            synchronized (wakers) {
                for (final Runnable waker : wakers) {
                    waker.run();
                }
            }
        }

        void wakeOne(final Runnable waker) {
            synchronized (wakers) {
                if (wakers.contains(waker)) {
                    waker.run();
                }
            }
        }

        void addWaker(final Runnable waker) {
            synchronized (wakers) {
                wakers.add(waker);
            }
        }

        void removeWaker(final Runnable waker) {
            synchronized (wakers) {
                wakers.remove(waker);
            }
        }
    }

    /**
     * Creates a new instance.
     *
     * @param kind   what this is, for messages, such as {@code node}.
     * @param guard  the guard of the context.
     * @param parent the parent state; {@code null} for a context.
     * @param owner  the parent object, kept reachable while this state is not released; {@code null} for a context.
     */
    NativeState(final String kind, final Guard guard, final @Nullable NativeState parent,
                final @Nullable Object owner) {
        super();
        this.kind = Objects.requireNonNull(kind, "kind is null");
        this.guard = Objects.requireNonNull(guard, "guard is null");
        this.parent = parent;
        this.owner = owner;
    }

    /**
     * Finalizes the native object; called once, under the exclusive lock, after the children are released and before
     * the arena is closed.
     *
     * @return the failure, if any; {@code null} otherwise.
     */
    abstract @Nullable RclException fini();

    /**
     * Adds this state to its parent's children; call it once the native object is initialized, under the shared lock.
     *
     * @throws IllegalStateException if the parent is released.
     */
    final void attach() {
        if (parent == null) {
            return;
        }
        synchronized (parent.children) {
            parent.checkOpen();
            parent.children.add(this);
        }
    }

    // called by the cleaner
    @Override
    public final void run() {
        final RclException failure = release();
        if (failure != null) {
            System.getLogger(getClass().getName())
                    .log(System.Logger.Level.WARNING, "failed to release an unclosed " + kind, failure);
        }
    }

    /**
     * Releases this state and its children, if not already; the arena is closed in any case.
     *
     * @return the first failure, with the others suppressed; {@code null} if none.
     */
    final @Nullable RclException release() {
        final Lock lock = guard.exclusive();
        try {
            return releaseLocked();
        } finally {
            lock.unlock();
        }
    }

    private @Nullable RclException releaseLocked() {
        if (released) {
            return null;
        }
        released = true;
        RclException failure = null;
        try {
            final List<NativeState> list;
            synchronized (children) {
                list = new ArrayList<>(children);
                children.clear();
            }
            Collections.reverse(list);
            for (final NativeState child : list) {
                failure = merge(failure, child.releaseLocked());
            }
            failure = merge(failure, fini());
        } finally {
            if (parent != null) {
                synchronized (parent.children) {
                    parent.children.remove(this);
                }
            }
            arena.close();
        }
        return failure;
    }

    private static @Nullable RclException merge(final @Nullable RclException first,
                                                final @Nullable RclException next) {
        if (first == null) {
            return next;
        }
        if (next != null) {
            first.addSuppressed(next);
        }
        return first;
    }

    /**
     * Checks that this state is not released; call it under the shared lock.
     *
     * @throws IllegalStateException if it is released.
     */
    final void checkOpen() {
        if (released) {
            throw new IllegalStateException(kind + " is closed");
        }
    }

    /**
     * Tells whether this state is released; call it under the shared lock.
     *
     * @return {@code true} if released; {@code false} otherwise.
     */
    final boolean isReleased() {
        return released;
    }

    final String kind;

    final Guard guard;

    final @Nullable NativeState parent;

    // keeps the parent object reachable, so that it is not cleaned before this
    @SuppressWarnings({"unused", "FieldCanBeLocal"})
    private final @Nullable Object owner;

    final Arena arena = Arena.ofShared();

    private final Set<NativeState> children = new LinkedHashSet<>();

    private volatile boolean released;
}
