package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclLayouts;
import com.github.jinahya.rclj.internal.RclNative;
import com.github.jinahya.rclj.internal.RclRet;
import com.github.jinahya.rclj.internal.RclSubscription;
import com.github.jinahya.rclj.internal.Rcutils;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.ref.Cleaner;
import java.lang.ref.Reference;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.Lock;

/**
 * A subscription ({@code rcl_subscription_t}) to messages of one {@link MessageType} on a topic.
 * <p>
 * Messages are taken with {@link #take()}, typically once a {@link WaitSet} or an {@link Executor} reports the
 * subscription ready. A subscription that is not closed is freed when it becomes unreachable, or when its node is
 * closed.
 * <p>
 * Instances are safe for use by multiple threads.
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/subscription.h">subscription.h</a>
 */
public final class Subscription
        implements AutoCloseable {

    /**
     * Creates a subscription with {@link QoS#DEFAULT}.
     *
     * @param node  the node.
     * @param type  the message type.
     * @param topic the topic name, such as {@code chatter} or {@code /chatter}.
     * @return the subscription.
     * @throws RclException          if {@code rcl_subscription_init} fails, for example on an invalid topic name.
     * @throws IllegalStateException if the node is closed, or the type support of {@code type} is not found.
     */
    public static Subscription create(final Node node, final MessageType type, final String topic) {
        return create(node, type, topic, QoS.DEFAULT);
    }

    /**
     * Creates a subscription ({@code rcl_subscription_init}).
     *
     * @param node  the node.
     * @param type  the message type.
     * @param topic the topic name, such as {@code chatter} or {@code /chatter}.
     * @param qos   the quality of service.
     * @return the subscription.
     * @throws RclException          if {@code rcl_subscription_init} fails, for example on an invalid topic name.
     * @throws IllegalStateException if the node is closed, or the type support of {@code type} is not found.
     */
    public static Subscription create(final Node node, final MessageType type, final String topic,
                                      final QoS qos) {
        Objects.requireNonNull(node, "node is null");
        Objects.requireNonNull(type, "type is null");
        Objects.requireNonNull(topic, "topic is null");
        Objects.requireNonNull(qos, "qos is null");
        final MemorySegment typeSupport = type.typeSupport();
        final State state = new State(node);
        final Lock lock = state.guard.shared();
        try {
            final MemorySegment subscription = RclSubscription.getZeroInitializedSubscription(state.arena);
            try (Arena temporary = Arena.ofConfined()) {
                final RclLayouts layouts = RclNative.layouts();
                final MemorySegment options = RclSubscription.subscriptionGetDefaultOptions(temporary);
                final StructLayout optionsLayout = layouts.subscriptionOptions();
                qos.write(layouts.qosProfile(),
                          options.asSlice(optionsLayout.byteOffset(PathElement.groupElement("qos")),
                                          layouts.qosProfile().byteSize()));
                try {
                    RclRet.check(RclSubscription.subscriptionInit(subscription, node.state.node(), typeSupport,
                                                                  temporary.allocateFrom(topic), options),
                                 "rcl_subscription_init");
                } finally {
                    // rcl_subscription_init copied the options
                    if (RclSubscription.subscriptionOptionsFini(options) != RclRet.OK) {
                        Rcutils.resetError();
                    }
                }
            }
            state.subscription = subscription;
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
        return new Subscription(node, type, state);
    }

    static final class State
            extends NativeState {

        private State(final Node node) {
            super("subscription", node.state.guard, node.state, node);
            this.node = node.state;
        }

        @Override
        @Nullable RclException fini() {
            if (subscription == null) {
                return null;
            }
            final int ret = RclSubscription.subscriptionFini(subscription, node.nodeForFini());
            return ret == RclRet.OK ? null : RclRet.exception(ret, "rcl_subscription_fini");
        }

        MemorySegment subscription() {
            checkOpen();
            return Objects.requireNonNull(subscription);
        }

        private final Node.State node;

        private @Nullable MemorySegment subscription;
    }

    private Subscription(final Node node, final MessageType type, final State state) {
        super();
        this.node = node;
        this.type = type;
        this.state = state;
        cleanable = NativeState.CLEANER.register(this, state);
    }

    @Override
    public String toString() {
        final Lock lock = state.guard.shared();
        try {
            return super.toString() + "{" + (state.isReleased() ? "closed" : topicName() + " " + type) + "}";
        } finally {
            lock.unlock();
        }
    }

    /**
     * Finalizes this subscription ({@code rcl_subscription_fini}); calling it again has no effect.
     *
     * @throws RclException if {@code rcl_subscription_fini} fails; the subscription is freed anyway.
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
     * Returns the node of this subscription.
     *
     * @return the node.
     */
    public Node node() {
        return node;
    }

    /**
     * Returns the message type of this subscription.
     *
     * @return the message type.
     */
    public MessageType type() {
        return type;
    }

    /**
     * Takes a message, if one is available ({@code rcl_take}).
     *
     * @return a new message, which must be {@linkplain Message#close() closed}; empty if none is available.
     * @throws RclException          if {@code rcl_take} fails.
     * @throws IllegalStateException if this subscription is closed.
     */
    public Optional<Message> take() {
        final Message message = type.newMessage();
        boolean taken = false;
        try {
            taken = takeInto(message);
            return taken ? Optional.of(message) : Optional.empty();
        } finally {
            if (!taken) {
                message.close();
            }
        }
    }

    /**
     * Takes a message into an existing one, if one is available ({@code rcl_take}); this saves allocating a message per
     * take.
     *
     * @param message the message to fill, of this subscription's type.
     * @return {@code true} if a message was taken; {@code false} if none is available.
     * @throws IllegalArgumentException if the message is of another type.
     * @throws RclException             if {@code rcl_take} fails.
     * @throws IllegalStateException    if this subscription or the message is closed.
     */
    public boolean takeInto(final Message message) {
        Objects.requireNonNull(message, "message is null");
        if (message.type() != type) {
            throw new IllegalArgumentException("can not take a " + type + " into a " + message.type());
        }
        final Lock lock = state.guard.shared();
        try {
            synchronized (state) { // rcl_take is not thread-safe for one subscription
                message.invalidateViews(); // rcl_take may reallocate the message's sequences
                final int ret = RclSubscription.take(state.subscription(), message.segment(), MemorySegment.NULL,
                                                     MemorySegment.NULL);
                if (ret == RET_SUBSCRIPTION_TAKE_FAILED) {
                    Rcutils.resetError();
                    return false;
                }
                RclRet.check(ret, "rcl_take");
                return true;
            }
        } finally {
            Reference.reachabilityFence(message); // its cleaner must not free it under rcl_take
            lock.unlock();
        }
    }

    // RCL_RET_SUBSCRIPTION_TAKE_FAILED: no message available
    private static final int RET_SUBSCRIPTION_TAKE_FAILED = 401;

    /**
     * Returns the fully qualified topic name ({@code rcl_subscription_get_topic_name}), such as {@code /chatter}.
     *
     * @return the topic name.
     * @throws IllegalStateException if this subscription is closed.
     */
    public String topicName() {
        final Lock lock = state.guard.shared();
        try {
            final String name = RclSubscription.subscriptionGetTopicName(state.subscription());
            if (name == null) {
                Rcutils.resetError();
                throw new IllegalStateException("subscription is invalid");
            }
            return name;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the quality of service in effect ({@code rcl_subscription_get_actual_qos}).
     *
     * @return the quality of service in effect.
     * @throws IllegalStateException if this subscription is closed.
     */
    public QoS actualQos() {
        final Lock lock = state.guard.shared();
        try {
            final MemorySegment qos = RclSubscription.subscriptionGetActualQos(state.subscription());
            if (qos.equals(MemorySegment.NULL)) {
                Rcutils.resetError();
                throw new IllegalStateException("subscription is invalid");
            }
            final StructLayout layout = RclNative.layouts().qosProfile();
            return QoS.read(layout, qos.reinterpret(layout.byteSize()));
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the number of publishers matched to this subscription ({@code rcl_subscription_get_publisher_count}).
     *
     * @return the number of matched publishers.
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this subscription is closed.
     */
    public long publisherCount() {
        final Lock lock = state.guard.shared();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment count = arena.allocate(RclLayouts.SIZE_T);
            RclRet.check(RclSubscription.subscriptionGetPublisherCount(state.subscription(), count),
                         "rcl_subscription_get_publisher_count");
            return count.get(RclLayouts.SIZE_T, 0L);
        } finally {
            lock.unlock();
        }
    }

    private final Node node;

    private final MessageType type;

    final State state;

    private final Cleaner.Cleanable cleanable;
}
