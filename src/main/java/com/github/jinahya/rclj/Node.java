package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclNode;
import com.github.jinahya.rclj.internal.RclRet;
import com.github.jinahya.rclj.internal.Rcutils;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import java.util.Objects;
import java.util.concurrent.locks.Lock;

/**
 * A ROS 2 node ({@code rcl_node_t}) in a {@link Context}, which creates {@link Publisher}s and {@link Subscription}s.
 * {@snippet :
 * try (var context = Context.init();
 *      var node = Node.create(context, "talker")) {
 *     // create publishers and subscriptions on the node
 * }
 *} Closing a node first closes its publishers and subscriptions. A node that is not closed is freed when it becomes
 * unreachable, or when its context is closed.
 * <p>
 * Instances are safe for use by multiple threads.
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/node.h">node.h</a>
 */
public final class Node
        implements AutoCloseable {

    /**
     * Creates a node in the root namespace ({@code rcl_node_init}).
     *
     * @param context the context.
     * @param name    the node name, such as {@code talker}.
     * @return the node.
     * @throws RclException          if {@code rcl_node_init} fails, for example on an invalid name.
     * @throws IllegalStateException if the context is closed.
     */
    public static Node create(final Context context, final String name) {
        return create(context, name, "");
    }

    /**
     * Creates a node ({@code rcl_node_init}).
     *
     * @param context    the context.
     * @param name       the node name, such as {@code talker}.
     * @param namespace_ the namespace, such as {@code /demo}; empty for the root namespace.
     * @return the node.
     * @throws RclException          if {@code rcl_node_init} fails, for example on an invalid name or namespace.
     * @throws IllegalStateException if the context is closed.
     */
    public static Node create(final Context context, final String name, final String namespace_) {
        Objects.requireNonNull(context, "context is null");
        Objects.requireNonNull(name, "name is null");
        Objects.requireNonNull(namespace_, "namespace_ is null");
        final State state = new State(context);
        final Lock lock = state.guard.shared();
        try {
            final MemorySegment node = RclNode.getZeroInitializedNode(state.arena);
            try (Arena temporary = Arena.ofConfined()) {
                final MemorySegment options = RclNode.nodeGetDefaultOptions(temporary);
                try {
                    RclRet.check(RclNode.nodeInit(node, temporary.allocateFrom(name),
                                                  temporary.allocateFrom(namespace_), context.state.context(),
                                                  options),
                                 "rcl_node_init");
                    state.node = node;
                } finally {
                    // rcl_node_init copied the options
                    if (RclNode.nodeOptionsFini(options) != RclRet.OK) {
                        Rcutils.resetError();
                    }
                }
            }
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
        return new Node(context, state);
    }

    static final class State
            extends NativeState {

        private State(final Context context) {
            super("node", context.state.guard, context.state, context);
        }

        @Override
        @Nullable RclException fini() {
            if (node == null) {
                return null;
            }
            final int ret = RclNode.nodeFini(node);
            return ret == RclRet.OK ? null : RclRet.exception(ret, "rcl_node_fini");
        }

        MemorySegment node() {
            checkOpen();
            return Objects.requireNonNull(node);
        }

        // for the fini of children, which runs after this is marked released and before it is finalized
        MemorySegment nodeForFini() {
            return Objects.requireNonNull(node);
        }

        private @Nullable MemorySegment node;
    }

    private Node(final Context context, final State state) {
        super();
        this.context = context;
        this.state = state;
        cleanable = NativeState.CLEANER.register(this, state);
    }

    @Override
    public String toString() {
        final Lock lock = state.guard.shared();
        try {
            return super.toString() + "{" +
                   (state.isReleased() ? "closed" : RclNode.nodeGetFullyQualifiedName(state.node())) + "}";
        } finally {
            lock.unlock();
        }
    }

    /**
     * Closes the publishers and subscriptions of this node, then finalizes it ({@code rcl_node_fini}). Calling it again
     * has no effect.
     *
     * @throws RclException if an {@code rcl} function fails while closing; everything is freed anyway.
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
     * Returns the context of this node.
     *
     * @return the context.
     */
    public Context context() {
        return context;
    }

    /**
     * Tells whether this node, and its context, are valid ({@code rcl_node_is_valid}).
     *
     * @return {@code true} if valid; {@code false} if this node is closed or its context is shut down.
     */
    public boolean isValid() {
        final Lock lock = state.guard.shared();
        try {
            if (state.isReleased()) {
                return false;
            }
            final boolean valid = RclNode.nodeIsValid(state.node());
            if (!valid) {
                Rcutils.resetError();
            }
            return valid;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the name of this node ({@code rcl_node_get_name}).
     *
     * @return the name.
     * @throws IllegalStateException if this node is closed, or its context is shut down.
     */
    public String name() {
        return string(RclNode::nodeGetName, "name");
    }

    /**
     * Returns the namespace of this node ({@code rcl_node_get_namespace}), such as {@code /} or {@code /demo}.
     *
     * @return the namespace.
     * @throws IllegalStateException if this node is closed, or its context is shut down.
     */
    public String namespace() {
        return string(RclNode::nodeGetNamespace, "namespace");
    }

    /**
     * Returns the fully qualified name of this node ({@code rcl_node_get_fully_qualified_name}), such as
     * {@code /demo/talker}.
     *
     * @return the fully qualified name.
     * @throws IllegalStateException if this node is closed, or its context is shut down.
     */
    public String fullyQualifiedName() {
        return string(RclNode::nodeGetFullyQualifiedName, "fully qualified name");
    }

    private interface StringGetter {

        @Nullable String get(MemorySegment node);
    }

    private String string(final StringGetter getter, final String what) {
        final Lock lock = state.guard.shared();
        try {
            final String value = getter.get(state.node());
            if (value == null) {
                Rcutils.resetError();
                throw new IllegalStateException("node is invalid; no " + what);
            }
            return value;
        } finally {
            lock.unlock();
        }
    }

    private final Context context;

    final State state;

    private final Cleaner.Cleanable cleanable;
}
