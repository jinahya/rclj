package com.github.jinahya.rclj.internal;

import org.jspecify.annotations.Nullable;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;

/**
 * Downcalls into {@code rcl}'s {@code publisher.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/publisher.h">publisher.h</a>
 */
public final class RclPublisher {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_publisher_t rcl_get_zero_initialized_publisher(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_PUBLISHER = RclNative.downcall(
            "rcl_get_zero_initialized_publisher", FunctionDescriptor.of(L.publisher()));

    // rcl_publisher_options_t rcl_publisher_get_default_options(void)
    private static final MethodHandle PUBLISHER_GET_DEFAULT_OPTIONS = RclNative.downcall(
            "rcl_publisher_get_default_options", FunctionDescriptor.of(L.publisherOptions()));

    // rcl_ret_t rcl_publisher_init(rcl_publisher_t *, const rcl_node_t *, const rosidl_message_type_support_t *, const
    // char *, const rcl_publisher_options_t *)
    private static final MethodHandle PUBLISHER_INIT = RclNative.downcall(
            "rcl_publisher_init", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_publisher_fini(rcl_publisher_t *, rcl_node_t *)
    private static final MethodHandle PUBLISHER_FINI = RclNative.downcall(
            "rcl_publisher_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_publish(const rcl_publisher_t *, const void *, rmw_publisher_allocation_t *)
    private static final MethodHandle PUBLISH = RclNative.downcall(
            "rcl_publish", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS));

    // bool rcl_publisher_is_valid(const rcl_publisher_t *)
    private static final MethodHandle PUBLISHER_IS_VALID = RclNative.downcall(
            "rcl_publisher_is_valid", FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS));

    // const char * rcl_publisher_get_topic_name(const rcl_publisher_t *)
    private static final MethodHandle PUBLISHER_GET_TOPIC_NAME = RclNative.downcall(
            "rcl_publisher_get_topic_name", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // const rmw_qos_profile_t * rcl_publisher_get_actual_qos(const rcl_publisher_t *)
    private static final MethodHandle PUBLISHER_GET_ACTUAL_QOS = RclNative.downcall(
            "rcl_publisher_get_actual_qos", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // rcl_ret_t rcl_publisher_get_subscription_count(const rcl_publisher_t *, size_t *)
    private static final MethodHandle PUBLISHER_GET_SUBSCRIPTION_COUNT = RclNative.downcall(
            "rcl_publisher_get_subscription_count", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    /**
     * {@code rcl_get_zero_initialized_publisher}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment getZeroInitializedPublisher(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_PUBLISHER.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_get_default_options}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment publisherGetDefaultOptions(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) PUBLISHER_GET_DEFAULT_OPTIONS.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_init}.
     *
     * @param publisher   the {@code rcl_publisher_t *}.
     * @param node        the {@code rcl_node_t *}.
     * @param typeSupport the {@code const rosidl_message_type_support_t *}.
     * @param topicName   the {@code const char *} topic name.
     * @param options     the {@code const rcl_publisher_options_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int publisherInit(final MemorySegment publisher, final MemorySegment node,
                                    final MemorySegment typeSupport, final MemorySegment topicName,
                                    final MemorySegment options) {
        try {
            return (int) PUBLISHER_INIT.invokeExact(publisher, node, typeSupport, topicName, options);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_fini}.
     *
     * @param publisher the {@code rcl_publisher_t *}.
     * @param node      the {@code rcl_node_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int publisherFini(final MemorySegment publisher, final MemorySegment node) {
        try {
            return (int) PUBLISHER_FINI.invokeExact(publisher, node);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publish}.
     *
     * @param publisher  the {@code rcl_publisher_t *}.
     * @param rosMessage the {@code const void *} message.
     * @param allocation the {@code rmw_publisher_allocation_t *}; may be {@code NULL}.
     * @return the {@code rcl_ret_t}.
     */
    public static int publish(final MemorySegment publisher, final MemorySegment rosMessage,
                              final MemorySegment allocation) {
        try {
            return (int) PUBLISH.invokeExact(publisher, rosMessage, allocation);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_is_valid}.
     *
     * @param publisher the {@code rcl_publisher_t *}.
     * @return the returned value.
     */
    public static boolean publisherIsValid(final MemorySegment publisher) {
        try {
            return (boolean) PUBLISHER_IS_VALID.invokeExact(publisher);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_get_topic_name}.
     *
     * @param publisher the {@code rcl_publisher_t *}.
     * @return the string, or {@code null} if {@code NULL} was returned.
     */
    public static @Nullable String publisherGetTopicName(final MemorySegment publisher) {
        try {
            return RclNative.string((MemorySegment) PUBLISHER_GET_TOPIC_NAME.invokeExact(publisher));
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_get_actual_qos}.
     *
     * @param publisher the {@code rcl_publisher_t *}.
     * @return the returned value.
     */
    public static MemorySegment publisherGetActualQos(final MemorySegment publisher) {
        try {
            return (MemorySegment) PUBLISHER_GET_ACTUAL_QOS.invokeExact(publisher);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_publisher_get_subscription_count}.
     *
     * @param publisher         the {@code rcl_publisher_t *}.
     * @param subscriptionCount the {@code size_t *} to put the count in.
     * @return the {@code rcl_ret_t}.
     */
    public static int publisherGetSubscriptionCount(final MemorySegment publisher,
                                                    final MemorySegment subscriptionCount) {
        try {
            return (int) PUBLISHER_GET_SUBSCRIPTION_COUNT.invokeExact(publisher, subscriptionCount);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclPublisher() {
        throw new AssertionError("instantiation is not allowed");
    }
}
