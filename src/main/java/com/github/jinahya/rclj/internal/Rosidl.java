package com.github.jinahya.rclj.internal;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.Objects;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Downcalls into the {@code rosidl} runtime: message type supports, their introspection data, and the string functions
 * of {@code rosidl_runtime_c}.
 * <p>
 * A message type {@code pkg/msg/Name} has two type supports, each in a library of the package:
 * <ul>
 *   <li>{@code rosidl_typesupport_c}, which {@code rcl_publisher_init} and {@code rcl_subscription_init} take;</li>
 *   <li>{@code rosidl_typesupport_introspection_c}, whose {@code data} is a
 *       {@code rosidl_typesupport_introspection_c__MessageMembers} describing the C struct of the message.</li>
 * </ul>
 *
 * @see <a
 *         href="https://github.com/ros2/rosidl/tree/rolling/rosidl_typesupport_introspection_c
 *         ">rosidl_typesupport_introspection_c</a>
 */
public final class Rosidl {

    /**
     * {@code ROSIDL_RUNTIME_C_MSG_INIT_ALL}: initialize every field, with default values where the message defines
     * them.
     */
    public static final int MSG_INIT_ALL = 0;

    // bool rosidl_runtime_c__String__assignn(rosidl_runtime_c__String *, const char *, size_t)
    private static final MethodHandle STRING_ASSIGNN = RclNative.downcall(
            "rosidl_runtime_c", "rosidl_runtime_c__String__assignn",
            FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS, ADDRESS, RclLayouts.SIZE_T));

    // bool rosidl_runtime_c__U16String__assignn(rosidl_runtime_c__U16String *, const uint16_t *, size_t)
    private static final MethodHandle U16STRING_ASSIGNN = RclNative.downcall(
            "rosidl_runtime_c", "rosidl_runtime_c__U16String__assignn",
            FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS, ADDRESS, RclLayouts.SIZE_T));

    // const rosidl_message_type_support_t * (*)(void)
    private static final MethodHandle CALL_GET_TYPE_SUPPORT = RclNative.pointerCall(FunctionDescriptor.of(ADDRESS));

    // void (*init_function)(void *, enum rosidl_runtime_c__message_initialization)
    private static final MethodHandle CALL_INIT = RclNative.pointerCall(FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT));

    // void (*fini_function)(void *)
    private static final MethodHandle CALL_FINI = RclNative.pointerCall(FunctionDescriptor.ofVoid(ADDRESS));

    // size_t (*size_function)(const void *)
    private static final MethodHandle CALL_SIZE = RclNative.pointerCall(
            FunctionDescriptor.of(RclLayouts.SIZE_T, ADDRESS));

    // void * (*get_function)(void *, size_t index)
    private static final MethodHandle CALL_GET = RclNative.pointerCall(
            FunctionDescriptor.of(ADDRESS, ADDRESS, RclLayouts.SIZE_T));

    // bool (*resize_function)(void *, size_t size)
    private static final MethodHandle CALL_RESIZE = RclNative.pointerCall(
            FunctionDescriptor.of(RclLayouts.BOOL, ADDRESS, RclLayouts.SIZE_T));

    /**
     * Returns the type support of a message type, by calling its
     * {@code <typesupport>__get_message_type_support_handle__<pkg>__msg__<Name>} function.
     *
     * @param typesupport the type support, {@code rosidl_typesupport_c} or {@code rosidl_typesupport_introspection_c}.
     * @param pkg         the package, such as {@code std_msgs}.
     * @param subfolder   the interface folder, such as {@code msg}.
     * @param name        the message name, such as {@code String}.
     * @return the {@code const rosidl_message_type_support_t *}, sized to its layout.
     * @throws IllegalStateException if the library or function is not found.
     */
    public static MemorySegment getMessageTypeSupport(final String typesupport, final String pkg,
                                                      final String subfolder, final String name) {
        Objects.requireNonNull(typesupport, "typesupport is null");
        final String library = pkg + "__" + typesupport;
        final String function = typesupport + "__get_message_type_support_handle__" + pkg + "__" + subfolder + "__" +
                                name;
        final MemorySegment address = RclNative.library(library).find(function).orElseThrow(
                () -> new IllegalStateException("no " + function + " in " + System.mapLibraryName(library)));
        final MemorySegment typeSupport;
        try {
            typeSupport = (MemorySegment) CALL_GET_TYPE_SUPPORT.invokeExact(address);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
        if (typeSupport.equals(MemorySegment.NULL)) {
            throw new IllegalStateException(function + " returned NULL");
        }
        return typeSupport.reinterpret(RclNative.layouts().messageTypeSupport().byteSize());
    }

    /**
     * {@code rosidl_runtime_c__String__assignn}.
     *
     * @param string the {@code rosidl_runtime_c__String *}.
     * @param value  the {@code const char *}.
     * @param n      the number of bytes of {@code value}.
     * @return whether it succeeded.
     */
    public static boolean stringAssignn(final MemorySegment string, final MemorySegment value, final long n) {
        try {
            return (boolean) STRING_ASSIGNN.invokeExact(string, value, n);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * {@code rosidl_runtime_c__U16String__assignn}.
     *
     * @param string the {@code rosidl_runtime_c__U16String *}.
     * @param value  the {@code const uint16_t *}.
     * @param n      the number of code units of {@code value}.
     * @return whether it succeeded.
     */
    public static boolean u16StringAssignn(final MemorySegment string, final MemorySegment value, final long n) {
        try {
            return (boolean) U16STRING_ASSIGNN.invokeExact(string, value, n);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Calls a message's {@code init_function}.
     *
     * @param function       the function pointer.
     * @param message        the message.
     * @param initialization the {@code rosidl_runtime_c__message_initialization}, such as {@link #MSG_INIT_ALL}.
     */
    public static void callInit(final MemorySegment function, final MemorySegment message, final int initialization) {
        try {
            CALL_INIT.invokeExact(function, message, initialization);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Calls a message's {@code fini_function}.
     *
     * @param function the function pointer.
     * @param message  the message.
     */
    public static void callFini(final MemorySegment function, final MemorySegment message) {
        try {
            CALL_FINI.invokeExact(function, message);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Calls a member's {@code size_function}.
     *
     * @param function the function pointer.
     * @param member   the array or sequence member.
     * @return the number of elements.
     */
    public static long callSize(final MemorySegment function, final MemorySegment member) {
        try {
            return (long) CALL_SIZE.invokeExact(function, member);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Calls a member's {@code get_function}.
     *
     * @param function the function pointer.
     * @param member   the array or sequence member.
     * @param index    the index of the element.
     * @return the address of the element, zero-length.
     */
    public static MemorySegment callGet(final MemorySegment function, final MemorySegment member, final long index) {
        try {
            return (MemorySegment) CALL_GET.invokeExact(function, member, index);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    /**
     * Calls a member's {@code resize_function}.
     *
     * @param function the function pointer.
     * @param member   the sequence member.
     * @param size     the new number of elements.
     * @return whether it succeeded.
     */
    public static boolean callResize(final MemorySegment function, final MemorySegment member, final long size) {
        try {
            return (boolean) CALL_RESIZE.invokeExact(function, member, size);
        } catch (final Throwable t) {
            throw RclNative.rethrow(t);
        }
    }

    private Rosidl() {
        throw new AssertionError("instantiation is not allowed");
    }
}
