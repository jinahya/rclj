package com.github.jinahya.rclj.internal;

import org.jspecify.annotations.Nullable;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;

/**
 * Downcalls into {@code rcl}'s {@code node.h} and {@code node_options.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/node.h">node.h</a>
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/node_options.h">node_options.h</a>
 */
public final class RclNode {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_node_t rcl_get_zero_initialized_node(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_NODE = RclNative.downcall(
            "rcl_get_zero_initialized_node", FunctionDescriptor.of(L.node()));

    // rcl_ret_t rcl_node_init(rcl_node_t *, const char *, const char *, rcl_context_t *, const rcl_node_options_t *)
    private static final MethodHandle NODE_INIT = RclNative.downcall(
            "rcl_node_init", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_node_fini(rcl_node_t *)
    private static final MethodHandle NODE_FINI = RclNative.downcall(
            "rcl_node_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // bool rcl_node_is_valid(const rcl_node_t *)
    private static final MethodHandle NODE_IS_VALID = RclNative.downcall(
            "rcl_node_is_valid", FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS));

    // const char * rcl_node_get_name(const rcl_node_t *)
    private static final MethodHandle NODE_GET_NAME = RclNative.downcall(
            "rcl_node_get_name", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // const char * rcl_node_get_namespace(const rcl_node_t *)
    private static final MethodHandle NODE_GET_NAMESPACE = RclNative.downcall(
            "rcl_node_get_namespace", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // const char * rcl_node_get_fully_qualified_name(const rcl_node_t *)
    private static final MethodHandle NODE_GET_FULLY_QUALIFIED_NAME = RclNative.downcall(
            "rcl_node_get_fully_qualified_name", FunctionDescriptor.of(ADDRESS, ADDRESS));

    // rcl_node_options_t rcl_node_get_default_options(void)
    private static final MethodHandle NODE_GET_DEFAULT_OPTIONS = RclNative.downcall(
            "rcl_node_get_default_options", FunctionDescriptor.of(L.nodeOptions()));

    // rcl_ret_t rcl_node_options_fini(rcl_node_options_t *)
    private static final MethodHandle NODE_OPTIONS_FINI = RclNative.downcall(
            "rcl_node_options_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    /**
     * {@code rcl_get_zero_initialized_node}.
     *
     * @param allocator where to put the returned {@code rcl_node_t}.
     * @return the zero-initialized {@code rcl_node_t}.
     */
    public static MemorySegment getZeroInitializedNode(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_NODE.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_init}.
     *
     * @param node       the zero-initialized {@code rcl_node_t *}.
     * @param name       the {@code const char *} name.
     * @param namespace_ the {@code const char *} namespace.
     * @param context    the {@code rcl_context_t *}.
     * @param options    the {@code const rcl_node_options_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int nodeInit(final MemorySegment node, final MemorySegment name, final MemorySegment namespace_,
                               final MemorySegment context, final MemorySegment options) {
        try {
            return (int) NODE_INIT.invokeExact(node, name, namespace_, context, options);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_fini}.
     *
     * @param node the {@code rcl_node_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int nodeFini(final MemorySegment node) {
        try {
            return (int) NODE_FINI.invokeExact(node);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_is_valid}.
     *
     * @param node the {@code const rcl_node_t *}.
     * @return whether the node is valid.
     */
    public static boolean nodeIsValid(final MemorySegment node) {
        try {
            return (boolean) NODE_IS_VALID.invokeExact(node);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_get_name}.
     *
     * @param node the {@code const rcl_node_t *}.
     * @return the name, or {@code null} if the node is invalid.
     */
    public static @Nullable String nodeGetName(final MemorySegment node) {
        try {
            return RclNative.string((MemorySegment) NODE_GET_NAME.invokeExact(node));
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_get_namespace}.
     *
     * @param node the {@code const rcl_node_t *}.
     * @return the namespace, or {@code null} if the node is invalid.
     */
    public static @Nullable String nodeGetNamespace(final MemorySegment node) {
        try {
            return RclNative.string((MemorySegment) NODE_GET_NAMESPACE.invokeExact(node));
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_get_fully_qualified_name}.
     *
     * @param node the {@code const rcl_node_t *}.
     * @return the fully qualified name, or {@code null} if the node is invalid.
     */
    public static @Nullable String nodeGetFullyQualifiedName(final MemorySegment node) {
        try {
            return RclNative.string((MemorySegment) NODE_GET_FULLY_QUALIFIED_NAME.invokeExact(node));
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_get_default_options}.
     *
     * @param allocator where to put the returned {@code rcl_node_options_t}.
     * @return the default {@code rcl_node_options_t}.
     */
    public static MemorySegment nodeGetDefaultOptions(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) NODE_GET_DEFAULT_OPTIONS.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_node_options_fini}.
     *
     * @param options the {@code rcl_node_options_t *}.
     * @return the {@code rcl_ret_t}.
     */
    public static int nodeOptionsFini(final MemorySegment options) {
        try {
            return (int) NODE_OPTIONS_FINI.invokeExact(options);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclNode() {
        throw new AssertionError("instantiation is not allowed");
    }
}
