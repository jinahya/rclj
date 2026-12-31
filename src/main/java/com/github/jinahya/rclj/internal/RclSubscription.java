package com.github.jinahya.rclj.internal;

import org.jspecify.annotations.Nullable;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;

/**
 * Downcalls into {@code rcl}'s {@code subscription.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/subscription.h">subscription.h</a>
 */
public final class RclSubscription {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_subscription_t rcl_get_zero_initialized_subscription(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_SUBSCRIPTION = RclNative.downcall(
            "rcl_get_zero_initialized_subscription", FunctionDescriptor.of(L.subscription()));

    // rcl_subscription_options_t rcl_subscription_get_default_options(void)
    private static final MethodHandle SUBSCRIPTION_GET_DEFAULT_OPTIONS = RclNative.downcall(
            "rcl_subscription_get_default_options", FunctionDescriptor.of(L.subscriptionOptions()));

    // rcl_ret_t rcl_subscription_options_fini(rcl_subscription_options_t *)
    private static final MethodHandle SUBSCRIPTION_OPTIONS_FINI = RclNative.downcall(
            "rcl_subscription_options_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_subscription_init(rcl_subscription_t *, const rcl_node_t *, const rosidl_message_type_support_t *,
    // const char *, const rcl_subscription_options_t *)
    private static final MethodHandle SUBSCRIPTION_INIT = RclNative.downcall(
            "rcl_subscription_init",
            FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_subscription_fini(rcl_subscription_t *, rcl_node_t *)
    private static final MethodHandle SUBSCRIPTION_FINI = RclNative.downcall(
            "rcl_subscription_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_take(const rcl_subscription_t *, void *, rmw_message_info_t *, rmw_subscription_allocation_t *)
    private static final MethodHandle TAKE = RclNative.downcall(
            "rcl_take", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

    // bool rcl_subscription_is_valid(const rcl_subscription_t *)
    private static final MethodHandle SUBSCRIPTION_IS_VALID = RclNative.downcall(
            "rcl_subscription_is_valid", FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS));

    // const char * rcl_subscription_get_topic_name(const rcl_subscription_t *)
    private static final MethodHandle SUBSCRIPTION_GET_TOPIC_NAME = RclNative.downcall(
            "rcl_subscription_get_topic_name", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // const rmw_qos_profile_t * rcl_subscription_get_actual_qos(const rcl_subscription_t *)
    private static final MethodHandle SUBSCRIPTION_GET_ACTUAL_QOS = RclNative.downcall(
            "rcl_subscription_get_actual_qos", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // rmw_ret_t rcl_subscription_get_publisher_count(const rcl_subscription_t *, size_t *)
    private static final MethodHandle SUBSCRIPTION_GET_PUBLISHER_COUNT = RclNative.downcall(
            "rcl_subscription_get_publisher_count", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    /**
     * {@code rcl_get_zero_initialized_subscription}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment getZeroInitializedSubscription(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_SUBSCRIPTION.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_get_default_options}.
     *
     * @param allocator where to put the returned struct.
     * @return the returned struct.
     */
    public static MemorySegment subscriptionGetDefaultOptions(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) SUBSCRIPTION_GET_DEFAULT_OPTIONS.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_options_fini}.
     *
     * @param options the {@code rcl_subscription_options_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int subscriptionOptionsFini(final MemorySegment options) {
        try {
            return (int) SUBSCRIPTION_OPTIONS_FINI.invokeExact(options);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_init}.
     *
     * @param subscription the {@code rcl_subscription_t *}.
     * @param node         the {@code rcl_node_t *}.
     * @param typeSupport  the {@code const rosidl_message_type_support_t *}.
     * @param topicName    the {@code const char *} topic name.
     * @param options      the {@code const rcl_subscription_options_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int subscriptionInit(final MemorySegment subscription, final MemorySegment node,
                                       final MemorySegment typeSupport, final MemorySegment topicName,
                                       final MemorySegment options) {
        try {
            return (int) SUBSCRIPTION_INIT.invokeExact(subscription, node, typeSupport, topicName, options);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_fini}.
     *
     * @param subscription the {@code rcl_subscription_t *}.
     * @param node         the {@code rcl_node_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int subscriptionFini(final MemorySegment subscription, final MemorySegment node) {
        try {
            return (int) SUBSCRIPTION_FINI.invokeExact(subscription, node);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_take}.
     *
     * @param subscription the {@code rcl_subscription_t *}.
     * @param rosMessage   the {@code void *} message to fill.
     * @param messageInfo  the {@code rmw_message_info_t *}; may be {@code NULL}.
     * @param allocation   the {@code rmw_subscription_allocation_t *}; may be {@code NULL}.
     * @return the {@code rcl_ret_t}.
     */
    public static int take(final MemorySegment subscription, final MemorySegment rosMessage,
                           final MemorySegment messageInfo, final MemorySegment allocation) {
        try {
            return (int) TAKE.invokeExact(subscription, rosMessage, messageInfo, allocation);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_is_valid}.
     *
     * @param subscription the {@code rcl_subscription_t *}.
     * @return the returned value.
     */
    public static boolean subscriptionIsValid(final MemorySegment subscription) {
        try {
            return (boolean) SUBSCRIPTION_IS_VALID.invokeExact(subscription);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_get_topic_name}.
     *
     * @param subscription the {@code rcl_subscription_t *}.
     * @return the string, or {@code null} if {@code NULL} was returned.
     */
    public static @Nullable String subscriptionGetTopicName(final MemorySegment subscription) {
        try {
            return RclNative.string((MemorySegment) SUBSCRIPTION_GET_TOPIC_NAME.invokeExact(subscription));
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_get_actual_qos}.
     *
     * @param subscription the {@code rcl_subscription_t *}.
     * @return the returned value.
     */
    public static MemorySegment subscriptionGetActualQos(final MemorySegment subscription) {
        try {
            return (MemorySegment) SUBSCRIPTION_GET_ACTUAL_QOS.invokeExact(subscription);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_subscription_get_publisher_count}.
     *
     * @param subscription   the {@code rcl_subscription_t *}.
     * @param publisherCount the {@code size_t *} to put the count in.
     * @return the {@code rcl_ret_t}.
     */
    public static int subscriptionGetPublisherCount(final MemorySegment subscription,
                                                    final MemorySegment publisherCount) {
        try {
            return (int) SUBSCRIPTION_GET_PUBLISHER_COUNT.invokeExact(subscription, publisherCount);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclSubscription() {
        throw new AssertionError("instantiation is not allowed");
    }
}
