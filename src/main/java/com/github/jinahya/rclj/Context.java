package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclInit;
import com.github.jinahya.rclj.internal.RclLayouts;
import com.github.jinahya.rclj.internal.RclNative;
import com.github.jinahya.rclj.internal.RclRet;
import com.github.jinahya.rclj.internal.Rcutils;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.concurrent.locks.Lock;

import static java.lang.foreign.ValueLayout.ADDRESS;

/**
 * An initialized ROS 2 context ({@code rcl_context_t}): the state shared by the nodes created in it.
 * <p>
 * {@link #init(String...)} calls {@code rcl_init}; {@link #close()} shuts the context down, if not already, and frees
 * it. Use try-with-resources:
 * {@snippet :
 * try (var context = Context.init()) {
 *     // create nodes in the context
 * }
 *} A context that is not closed is freed when it becomes unreachable, but do not rely on that.
 * <p>
 * Closing a context first closes what was created in it ({@link Node}s, {@link Timer}s, {@link WaitSet}s), and wakes
 * the waits in it so that they return.
 * <p>
 * Instances are safe for use by multiple threads.
 */
public final class Context
        implements AutoCloseable {

    /**
     * Initializes a context with the default domain id ({@code ROS_DOMAIN_ID}, or {@code 0}).
     *
     * @param arguments the command line arguments, of which those between {@code --ros-args} and {@code --} (or the
     *                  end) are parsed by ROS 2, such as {@code --ros-args -r __ns:=/demo}.
     * @return the initialized context.
     * @throws RclException          if {@code rcl_init} fails, for example on invalid ROS arguments.
     * @throws IllegalStateException if the ROS 2 libraries are not available.
     */
    public static Context init(final String... arguments) {
        return init(OptionalLong.empty(), List.of(arguments));
    }

    /**
     * Initializes a context with a domain id.
     *
     * @param domainId  the domain id; not negative.
     * @param arguments the command line arguments; see {@link #init(String...)}.
     * @return the initialized context.
     * @throws RclException          if {@code rcl_init} fails, for example on an invalid domain id.
     * @throws IllegalStateException if the ROS 2 libraries are not available.
     */
    public static Context init(final long domainId, final String... arguments) {
        if (domainId < 0L) {
            throw new IllegalArgumentException("negative domainId: " + domainId);
        }
        return init(OptionalLong.of(domainId), List.of(arguments));
    }

    private static Context init(final OptionalLong domainId, final List<String> arguments) {
        RclNative.require();
        final State state = new State();
        try {
            final MemorySegment context = RclInit.getZeroInitializedContext(state.arena);
            try (Arena temporary = Arena.ofConfined()) {
                final MemorySegment options = RclInit.getZeroInitializedInitOptions(temporary);
                RclRet.check(RclInit.initOptionsInit(options, Rcutils.getDefaultAllocator(temporary)),
                             "rcl_init_options_init");
                try {
                    if (domainId.isPresent()) {
                        RclRet.check(RclInit.initOptionsSetDomainId(options, domainId.getAsLong()),
                                     "rcl_init_options_set_domain_id");
                    }
                    // rcl_init copies the arguments into the context
                    MemorySegment argv = MemorySegment.NULL;
                    if (!arguments.isEmpty()) {
                        argv = temporary.allocate(ADDRESS, arguments.size());
                        for (int i = 0; i < arguments.size(); i++) {
                            argv.setAtIndex(ADDRESS, i, temporary.allocateFrom(arguments.get(i)));
                        }
                    }
                    RclRet.check(RclInit.init(arguments.size(), argv, options, context), "rcl_init");
                    state.context = context;
                } finally {
                    // rcl_init copied the options into the context
                    final int ret = RclInit.initOptionsFini(options);
                    if (ret != RclRet.OK) {
                        Rcutils.resetError();
                    }
                }
            }
        } catch (final RuntimeException | Error e) {
            state.release();
            throw e;
        }
        return new Context(state);
    }

    // The native state, kept apart from Context so that the cleaner can free it after Context becomes unreachable.
    static final class State
            extends NativeState {

        private State() {
            super("context", new Guard(), null, null);
        }

        @Override
        @Nullable RclException fini() {
            if (context == null) {
                return null; // rcl_init failed
            }
            RclException failure = null;
            if (RclInit.contextIsValid(context)) {
                final int ret = RclInit.shutdown(context);
                if (ret != RclRet.OK) {
                    failure = RclRet.exception(ret, "rcl_shutdown");
                }
            }
            final int ret = RclInit.contextFini(context);
            if (ret != RclRet.OK) {
                final RclException e = RclRet.exception(ret, "rcl_context_fini");
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
            return failure;
        }

        /**
         * Returns the {@code rcl_context_t *}; call it under the shared lock.
         *
         * @return the {@code rcl_context_t *}.
         * @throws IllegalStateException if the context is closed.
         */
        MemorySegment context() {
            checkOpen();
            return Objects.requireNonNull(context);
        }

        private @Nullable MemorySegment context;
    }

    private Context(final State state) {
        super();
        this.state = Objects.requireNonNull(state);
        cleanable = NativeState.CLEANER.register(this, state);
    }

    @Override
    public String toString() {
        final Lock lock = state.guard.shared();
        try {
            return super.toString() + "{" + (state.isReleased() ? "closed" : "instanceId=" + instanceId()) + "}";
        } finally {
            lock.unlock();
        }
    }

    /**
     * Shuts this context down, if not already, and frees it, after closing what was created in it. Calling it again has
     * no effect.
     *
     * @throws RclException if an {@code rcl} function fails while closing; everything is freed anyway.
     */
    @Override
    public void close() {
        final RclException failure = state.release();
        cleanable.clean(); // deregisters; the state is already released
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Tells whether this context is initialized and not shut down ({@code rcl_context_is_valid}).
     *
     * @return {@code true} if this context is valid; {@code false} if it is shut down or closed.
     */
    public boolean isValid() {
        final Lock lock = state.guard.shared();
        try {
            return !state.isReleased() && RclInit.contextIsValid(state.context());
        } finally {
            lock.unlock();
        }
    }

    /**
     * Shuts this context down ({@code rcl_shutdown}), which invalidates the nodes created in it and wakes the waits in
     * it. The context must still be {@linkplain #close() closed} afterwards.
     *
     * @throws RclException          if {@code rcl_shutdown} fails, for example because this context is already shut
     *                               down.
     * @throws IllegalStateException if this context is closed.
     */
    public void shutdown() {
        final Lock lock = state.guard.exclusive();
        try {
            RclRet.check(RclInit.shutdown(state.context()), "rcl_shutdown");
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the domain id this context uses ({@code rcl_context_get_domain_id}).
     *
     * @return the domain id.
     * @throws RclException          if this context is shut down.
     * @throws IllegalStateException if this context is closed.
     */
    public long domainId() {
        final Lock lock = state.guard.shared();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment domainId = arena.allocate(RclLayouts.SIZE_T);
            RclRet.check(RclInit.contextGetDomainId(state.context(), domainId), "rcl_context_get_domain_id");
            return domainId.get(RclLayouts.SIZE_T, 0L);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the instance id of this context ({@code rcl_context_get_instance_id}), which is unique within the process
     * while the context is valid.
     *
     * @return the instance id; {@code 0} if this context is shut down.
     * @throws IllegalStateException if this context is closed.
     */
    public long instanceId() {
        final Lock lock = state.guard.shared();
        try {
            return RclInit.contextGetInstanceId(state.context());
        } finally {
            lock.unlock();
        }
    }

    final State state;

    private final Cleaner.Cleanable cleanable;
}
