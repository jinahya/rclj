package com.github.jinahya.rclj.internal;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Downcalls into {@code rcl}'s {@code init_options.h}, {@code init.h} and {@code context.h}.
 * <p>
 * Each method mirrors one C function; return codes are returned, not checked (see {@link RclRet}).
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/init_options.h">init_options.h</a>
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/init.h">init.h</a>
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/context.h">context.h</a>
 */
public final class RclInit {

    private static final RclLayouts L = RclNative.layouts();

    // rcl_init_options_t rcl_get_zero_initialized_init_options(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_INIT_OPTIONS = RclNative.downcall(
            "rcl_get_zero_initialized_init_options", FunctionDescriptor.of(L.initOptions()));

    // rcl_ret_t rcl_init_options_init(rcl_init_options_t *, rcl_allocator_t)
    private static final MethodHandle INIT_OPTIONS_INIT = RclNative.downcall(
            "rcl_init_options_init", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, L.allocator()));

    // rcl_ret_t rcl_init_options_set_domain_id(rcl_init_options_t *, size_t)
    private static final MethodHandle INIT_OPTIONS_SET_DOMAIN_ID = RclNative.downcall(
            "rcl_init_options_set_domain_id", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, RclLayouts.SIZE_T));

    // rcl_ret_t rcl_init_options_fini(rcl_init_options_t *)
    private static final MethodHandle INIT_OPTIONS_FINI = RclNative.downcall(
            "rcl_init_options_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_context_t rcl_get_zero_initialized_context(void)
    private static final MethodHandle GET_ZERO_INITIALIZED_CONTEXT = RclNative.downcall(
            "rcl_get_zero_initialized_context", FunctionDescriptor.of(L.context()));

    // rcl_ret_t rcl_init(int, char const * const *, const rcl_init_options_t *, rcl_context_t *)
    private static final MethodHandle INIT = RclNative.downcall(
            "rcl_init", FunctionDescriptor.of(RclLayouts.RET, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));

    // rcl_ret_t rcl_shutdown(rcl_context_t *)
    private static final MethodHandle SHUTDOWN = RclNative.downcall(
            "rcl_shutdown", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // rcl_ret_t rcl_context_fini(rcl_context_t *)
    private static final MethodHandle CONTEXT_FINI = RclNative.downcall(
            "rcl_context_fini", FunctionDescriptor.of(RclLayouts.RET, ADDRESS));

    // bool rcl_context_is_valid(const rcl_context_t *)
    private static final MethodHandle CONTEXT_IS_VALID = RclNative.downcall(
            "rcl_context_is_valid", FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS));

    // rcl_ret_t rcl_context_get_domain_id(rcl_context_t *, size_t *)
    private static final MethodHandle CONTEXT_GET_DOMAIN_ID = RclNative.downcall(
            "rcl_context_get_domain_id", FunctionDescriptor.of(RclLayouts.RET, ADDRESS, ADDRESS));

    // rcl_context_instance_id_t rcl_context_get_instance_id(const rcl_context_t *)
    private static final MethodHandle CONTEXT_GET_INSTANCE_ID = RclNative.downcall(
            "rcl_context_get_instance_id", FunctionDescriptor.of(JAVA_LONG, ADDRESS));

    /**
     * {@code rcl_get_zero_initialized_init_options}.
     *
     * @param allocator where to put the returned {@code rcl_init_options_t}.
     * @return the zero-initialized {@code rcl_init_options_t}.
     */
    public static MemorySegment getZeroInitializedInitOptions(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_INIT_OPTIONS.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_init_options_init}.
     *
     * @param initOptions a zero-initialized {@code rcl_init_options_t}.
     * @param allocator   an {@code rcutils_allocator_t}, passed by value.
     * @return the {@code rcl_ret_t}.
     */
    public static int initOptionsInit(final MemorySegment initOptions, final MemorySegment allocator) {
        try {
            return (int) INIT_OPTIONS_INIT.invokeExact(initOptions, allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_init_options_set_domain_id}.
     *
     * @param initOptions an initialized {@code rcl_init_options_t}.
     * @param domainId    the domain id.
     * @return the {@code rcl_ret_t}.
     */
    public static int initOptionsSetDomainId(final MemorySegment initOptions, final long domainId) {
        try {
            return (int) INIT_OPTIONS_SET_DOMAIN_ID.invokeExact(initOptions, domainId);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_init_options_fini}.
     *
     * @param initOptions an initialized {@code rcl_init_options_t}.
     * @return the {@code rcl_ret_t}.
     */
    public static int initOptionsFini(final MemorySegment initOptions) {
        try {
            return (int) INIT_OPTIONS_FINI.invokeExact(initOptions);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_get_zero_initialized_context}.
     *
     * @param allocator where to put the returned {@code rcl_context_t}; it is used in place, so it must outlive the
     *                  context.
     * @return the zero-initialized {@code rcl_context_t}.
     */
    public static MemorySegment getZeroInitializedContext(final SegmentAllocator allocator) {
        try {
            return (MemorySegment) GET_ZERO_INITIALIZED_CONTEXT.invokeExact(allocator);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_init}.
     *
     * @param argc        the number of arguments.
     * @param argv        the arguments ({@code char const * const *}), or {@link MemorySegment#NULL} if {@code argc} is
     *                    {@code 0}.
     * @param initOptions an initialized {@code rcl_init_options_t}.
     * @param context     a zero-initialized {@code rcl_context_t}.
     * @return the {@code rcl_ret_t}.
     */
    public static int init(final int argc, final MemorySegment argv, final MemorySegment initOptions,
                           final MemorySegment context) {
        try {
            return (int) INIT.invokeExact(argc, argv, initOptions, context);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_shutdown}.
     *
     * @param context an initialized {@code rcl_context_t}.
     * @return the {@code rcl_ret_t}.
     */
    public static int shutdown(final MemorySegment context) {
        try {
            return (int) SHUTDOWN.invokeExact(context);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_context_fini}.
     *
     * @param context a shut-down, or zero-initialized, {@code rcl_context_t}.
     * @return the {@code rcl_ret_t}.
     */
    public static int contextFini(final MemorySegment context) {
        try {
            return (int) CONTEXT_FINI.invokeExact(context);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_context_is_valid}.
     *
     * @param context an {@code rcl_context_t}.
     * @return {@code true} if {@code context} is initialized and not shut down; {@code false} otherwise.
     */
    public static boolean contextIsValid(final MemorySegment context) {
        try {
            return (boolean) CONTEXT_IS_VALID.invokeExact(context);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_context_get_domain_id}.
     *
     * @param context  an initialized {@code rcl_context_t}.
     * @param domainId a {@code size_t} to store the domain id in.
     * @return the {@code rcl_ret_t}.
     */
    public static int contextGetDomainId(final MemorySegment context, final MemorySegment domainId) {
        try {
            return (int) CONTEXT_GET_DOMAIN_ID.invokeExact(context, domainId);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rcl_context_get_instance_id}.
     *
     * @param context an {@code rcl_context_t}.
     * @return the instance id; {@code 0} if {@code context} is not valid.
     */
    public static long contextGetInstanceId(final MemorySegment context) {
        try {
            return (long) CONTEXT_GET_INSTANCE_ID.invokeExact(context);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private RclInit() {
        throw new AssertionError("instantiation is not allowed");
    }
}
