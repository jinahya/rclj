package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclLayouts;
import com.github.jinahya.rclj.internal.RclNative;
import com.github.jinahya.rclj.internal.RclPublisher;
import com.github.jinahya.rclj.internal.RclRet;
import com.github.jinahya.rclj.internal.Rcutils;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.ref.Cleaner;
import java.lang.ref.Reference;
import java.util.Objects;
import java.util.concurrent.locks.Lock;

/**
 * A publisher ({@code rcl_publisher_t}) of messages of one {@link MessageType} on a topic.
 * {@snippet :
 * var type = MessageType.of("std_msgs/msg/String");
 * try (var publisher = Publisher.create(node, type, "chatter");
 *      var message = type.newMessage()) {
 *     publisher.publish(message.set("data", "hello"));
 * }
 *} A publisher that is not closed is freed when it becomes unreachable, or when its node is closed.
 * <p>
 * Instances are safe for use by multiple threads.
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/publisher.h">publisher.h</a>
 */
public final class Publisher
        implements AutoCloseable {

    /**
     * Creates a publisher with {@link QoS#DEFAULT}.
     *
     * @param node  the node.
     * @param type  the message type.
     * @param topic the topic name, such as {@code chatter} or {@code /chatter}.
     * @return the publisher.
     * @throws RclException          if {@code rcl_publisher_init} fails, for example on an invalid topic name.
     * @throws IllegalStateException if the node is closed, or the type support of {@code type} is not found.
     */
    public static Publisher create(final Node node, final MessageType type, final String topic) {
        return create(node, type, topic, QoS.DEFAULT);
    }

    /**
     * Creates a publisher ({@code rcl_publisher_init}).
     *
     * @param node  the node.
     * @param type  the message type.
     * @param topic the topic name, such as {@code chatter} or {@code /chatter}.
     * @param qos   the quality of service.
     * @return the publisher.
     * @throws RclException          if {@code rcl_publisher_init} fails, for example on an invalid topic name.
     * @throws IllegalStateException if the node is closed, or the type support of {@code type} is not found.
     */
    public static Publisher create(final Node node, final MessageType type, final String topic, final QoS qos) {
        Objects.requireNonNull(node, "node is null");
        Objects.requireNonNull(type, "type is null");
        Objects.requireNonNull(topic, "topic is null");
        Objects.requireNonNull(qos, "qos is null");
        final MemorySegment typeSupport = type.typeSupport();
        final State state = new State(node);
        final Lock lock = state.guard.shared();
        try {
            final MemorySegment publisher = RclPublisher.getZeroInitializedPublisher(state.arena);
            try (Arena temporary = Arena.ofConfined()) {
                final RclLayouts layouts = RclNative.layouts();
                final MemorySegment options = RclPublisher.publisherGetDefaultOptions(temporary);
                final StructLayout optionsLayout = layouts.publisherOptions();
                qos.write(layouts.qosProfile(),
                          options.asSlice(optionsLayout.byteOffset(PathElement.groupElement("qos")),
                                          layouts.qosProfile().byteSize()));
                // rcl_publisher_init copies the options
                RclRet.check(RclPublisher.publisherInit(publisher, node.state.node(), typeSupport,
                                                        temporary.allocateFrom(topic), options),
                             "rcl_publisher_init");
            }
            state.publisher = publisher;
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
        return new Publisher(node, type, state);
    }

    static final class State
            extends NativeState {

        private State(final Node node) {
            super("publisher", node.state.guard, node.state, node);
            this.node = node.state;
        }

        @Override
        @Nullable RclException fini() {
            if (publisher == null) {
                return null;
            }
            final int ret = RclPublisher.publisherFini(publisher, node.nodeForFini());
            return ret == RclRet.OK ? null : RclRet.exception(ret, "rcl_publisher_fini");
        }

        MemorySegment publisher() {
            checkOpen();
            return Objects.requireNonNull(publisher);
        }

        private final Node.State node;

        private @Nullable MemorySegment publisher;
    }

    private Publisher(final Node node, final MessageType type, final State state) {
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
     * Finalizes this publisher ({@code rcl_publisher_fini}); calling it again has no effect.
     *
     * @throws RclException if {@code rcl_publisher_fini} fails; the publisher is freed anyway.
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
     * Returns the node of this publisher.
     *
     * @return the node.
     */
    public Node node() {
        return node;
    }

    /**
     * Returns the message type of this publisher.
     *
     * @return the message type.
     */
    public MessageType type() {
        return type;
    }

    /**
     * Publishes a message ({@code rcl_publish}).
     *
     * @param message the message, of this publisher's type; it can be reused or closed afterwards.
     * @throws IllegalArgumentException if the message is of another type.
     * @throws RclException             if {@code rcl_publish} fails.
     * @throws IllegalStateException    if this publisher or the message is closed.
     */
    public void publish(final Message message) {
        Objects.requireNonNull(message, "message is null");
        if (message.type() != type) {
            throw new IllegalArgumentException("can not publish a " + message.type() + " on a " + type + " publisher");
        }
        final Lock lock = state.guard.shared();
        try {
            RclRet.check(RclPublisher.publish(state.publisher(), message.segment(), MemorySegment.NULL),
                         "rcl_publish");
        } finally {
            Reference.reachabilityFence(message); // its cleaner must not free it under rcl_publish
            lock.unlock();
        }
    }

    /**
     * Returns the fully qualified topic name ({@code rcl_publisher_get_topic_name}), such as {@code /chatter}.
     *
     * @return the topic name.
     * @throws IllegalStateException if this publisher is closed.
     */
    public String topicName() {
        final Lock lock = state.guard.shared();
        try {
            final String name = RclPublisher.publisherGetTopicName(state.publisher());
            if (name == null) {
                Rcutils.resetError();
                throw new IllegalStateException("publisher is invalid");
            }
            return name;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the quality of service in effect ({@code rcl_publisher_get_actual_qos}), with the middleware's values for
     * those left to it.
     *
     * @return the quality of service in effect.
     * @throws IllegalStateException if this publisher is closed.
     */
    public QoS actualQos() {
        final Lock lock = state.guard.shared();
        try {
            final MemorySegment qos = RclPublisher.publisherGetActualQos(state.publisher());
            if (qos.equals(MemorySegment.NULL)) {
                Rcutils.resetError();
                throw new IllegalStateException("publisher is invalid");
            }
            final StructLayout layout = RclNative.layouts().qosProfile();
            return QoS.read(layout, qos.reinterpret(layout.byteSize()));
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the number of subscriptions matched to this publisher ({@code rcl_publisher_get_subscription_count}).
     *
     * @return the number of matched subscriptions.
     * @throws RclException          if the call fails.
     * @throws IllegalStateException if this publisher is closed.
     */
    public long subscriptionCount() {
        final Lock lock = state.guard.shared();
        try (Arena arena = Arena.ofConfined()) {
            final MemorySegment count = arena.allocate(RclLayouts.SIZE_T);
            RclRet.check(RclPublisher.publisherGetSubscriptionCount(state.publisher(), count),
                         "rcl_publisher_get_subscription_count");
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
