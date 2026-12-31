package com.github.jinahya.rclj.internal;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.StructLayout;
import java.lang.foreign.ValueLayout;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * The memory layouts of the C structs that rclj passes to, or gets from, {@code rcl}, for one {@code rcl}
 * {@code major.minor} version.
 * <p>
 * Structs can gain fields between {@code rcl} releases, so the layouts are kept per {@code major.minor} version, and an
 * unknown version is refused rather than guessed. Every entry is checked against sizes measured from the C headers
 * ({@code pixi run layout}); see {@code RclLayoutsTest}.
 * <p>
 * Handle structs are laid out field by field, not as plain padding, even where Java never reads a field: small structs
 * returned by value travel in registers chosen by field type.
 *
 * @param version               the {@code major.minor} version these layouts are for, such as {@code 10.4}.
 * @param allocator             {@code rcutils_allocator_t}.
 * @param errorString           {@code rcutils_error_string_t}.
 * @param initOptions           {@code rcl_init_options_t}.
 * @param context               {@code rcl_context_t}.
 * @param node                  {@code rcl_node_t}.
 * @param nodeOptions           {@code rcl_node_options_t}.
 * @param time                  {@code rmw_time_t}.
 * @param qosProfile            {@code rmw_qos_profile_t}.
 * @param publisher             {@code rcl_publisher_t}.
 * @param publisherOptions      {@code rcl_publisher_options_t}.
 * @param subscription          {@code rcl_subscription_t}.
 * @param subscriptionOptions   {@code rcl_subscription_options_t}.
 * @param guardCondition        {@code rcl_guard_condition_t}.
 * @param guardConditionOptions {@code rcl_guard_condition_options_t}.
 * @param waitSet               {@code rcl_wait_set_t}.
 * @param timer                 {@code rcl_timer_t}.
 * @param clock                 {@code rcl_clock_t}.
 * @param messageTypeSupport    {@code rosidl_message_type_support_t}.
 * @param string                {@code rosidl_runtime_c__String}.
 * @param u16String             {@code rosidl_runtime_c__U16String}.
 * @param messageMember         {@code rosidl_typesupport_introspection_c__MessageMember}.
 * @param messageMembers        {@code rosidl_typesupport_introspection_c__MessageMembers}.
 */
public record RclLayouts(String version,
                         StructLayout allocator,
                         StructLayout errorString,
                         StructLayout initOptions,
                         StructLayout context,
                         StructLayout node,
                         StructLayout nodeOptions,
                         StructLayout time,
                         StructLayout qosProfile,
                         StructLayout publisher,
                         StructLayout publisherOptions,
                         StructLayout subscription,
                         StructLayout subscriptionOptions,
                         StructLayout guardCondition,
                         StructLayout guardConditionOptions,
                         StructLayout waitSet,
                         StructLayout timer,
                         StructLayout clock,
                         StructLayout messageTypeSupport,
                         StructLayout string,
                         StructLayout u16String,
                         StructLayout messageMember,
                         StructLayout messageMembers) {

    /**
     * The layout of {@code rcl_ret_t}, an {@code int32_t}.
     */
    public static final ValueLayout.OfInt RET = ValueLayout.JAVA_INT;

    /**
     * The layout of {@code size_t}; rclj supports 64-bit platforms only.
     */
    public static final ValueLayout.OfLong SIZE_T = ValueLayout.JAVA_LONG;

    /**
     * The layout of C {@code bool}.
     */
    public static final ValueLayout.OfBoolean BOOL = ValueLayout.JAVA_BOOLEAN;

    /**
     * {@code RCUTILS_ERROR_MESSAGE_MAX_LENGTH}.
     */
    static final int ERROR_MESSAGE_MAX_LENGTH = 1024;

    // Lyrical Luth (rcl 10.4)
    private static RclLayouts rcl_10_4() {
        final StructLayout allocator = MemoryLayout.structLayout(
                ADDRESS.withName("allocate"),
                ADDRESS.withName("deallocate"),
                ADDRESS.withName("reallocate"),
                ADDRESS.withName("zero_allocate"),
                ADDRESS.withName("state")
        ).withName("rcutils_allocator_t");
        final StructLayout errorString = MemoryLayout.structLayout(
                MemoryLayout.sequenceLayout(ERROR_MESSAGE_MAX_LENGTH, JAVA_BYTE).withName("str")
        ).withName("rcutils_error_string_t");
        final StructLayout initOptions = MemoryLayout.structLayout(
                ADDRESS.withName("impl")
        ).withName("rcl_init_options_t");
        final StructLayout context = MemoryLayout.structLayout(
                MemoryLayout.structLayout(ADDRESS.withName("impl")).withName("global_arguments"),
                ADDRESS.withName("impl"),
                // RCL_ALIGNAS(8) uint8_t[8]; the linker refuses over-aligned byte sequences, so an equivalent long
                JAVA_LONG.withName("instance_id_storage")
        ).withName("rcl_context_t");
        final StructLayout node = MemoryLayout.structLayout(
                ADDRESS.withName("context"),
                ADDRESS.withName("impl")
        ).withName("rcl_node_t");
        final StructLayout time = MemoryLayout.structLayout(
                JAVA_LONG.withName("sec"),
                JAVA_LONG.withName("nsec")
        ).withName("rmw_time_t");
        final StructLayout qosProfile = MemoryLayout.structLayout(
                JAVA_INT.withName("history"),
                MemoryLayout.paddingLayout(4L),
                SIZE_T.withName("depth"),
                JAVA_INT.withName("reliability"),
                JAVA_INT.withName("durability"),
                time.withName("deadline"),
                time.withName("lifespan"),
                JAVA_INT.withName("liveliness"),
                MemoryLayout.paddingLayout(4L),
                time.withName("liveliness_lease_duration"),
                BOOL.withName("avoid_ros_namespace_conventions"),
                MemoryLayout.paddingLayout(7L)
        ).withName("rmw_qos_profile_t");
        final StructLayout nodeOptions = MemoryLayout.structLayout(
                allocator.withName("allocator"),
                BOOL.withName("use_global_arguments"),
                MemoryLayout.paddingLayout(7L),
                MemoryLayout.structLayout(ADDRESS.withName("impl")).withName("arguments"),
                BOOL.withName("enable_rosout"),
                MemoryLayout.paddingLayout(7L),
                qosProfile.withName("rosout_qos")
        ).withName("rcl_node_options_t");
        final StructLayout publisher = MemoryLayout.structLayout(
                ADDRESS.withName("impl")
        ).withName("rcl_publisher_t");
        final StructLayout publisherOptions = MemoryLayout.structLayout(
                qosProfile.withName("qos"),
                allocator.withName("allocator"),
                MemoryLayout.structLayout(
                        ADDRESS.withName("rmw_specific_publisher_payload"),
                        JAVA_INT.withName("require_unique_network_flow_endpoints"),
                        MemoryLayout.paddingLayout(4L)
                ).withName("rmw_publisher_options"),
                BOOL.withName("disable_loaned_message"),
                MemoryLayout.paddingLayout(7L)
        ).withName("rcl_publisher_options_t");
        final StructLayout subscription = MemoryLayout.structLayout(
                ADDRESS.withName("impl")
        ).withName("rcl_subscription_t");
        final StructLayout subscriptionOptions = MemoryLayout.structLayout(
                qosProfile.withName("qos"),
                allocator.withName("allocator"),
                MemoryLayout.structLayout(
                        ADDRESS.withName("rmw_specific_subscription_payload"),
                        BOOL.withName("ignore_local_publications"),
                        MemoryLayout.paddingLayout(3L),
                        JAVA_INT.withName("require_unique_network_flow_endpoints"),
                        ADDRESS.withName("content_filter_options"),
                        ADDRESS.withName("acceptable_buffer_backends")
                ).withName("rmw_subscription_options"),
                BOOL.withName("disable_loaned_message"),
                MemoryLayout.paddingLayout(7L)
        ).withName("rcl_subscription_options_t");
        final StructLayout guardCondition = MemoryLayout.structLayout(
                ADDRESS.withName("context"),
                ADDRESS.withName("impl")
        ).withName("rcl_guard_condition_t");
        final StructLayout guardConditionOptions = MemoryLayout.structLayout(
                allocator.withName("allocator")
        ).withName("rcl_guard_condition_options_t");
        final StructLayout waitSet = MemoryLayout.structLayout(
                ADDRESS.withName("subscriptions"),
                SIZE_T.withName("size_of_subscriptions"),
                ADDRESS.withName("guard_conditions"),
                SIZE_T.withName("size_of_guard_conditions"),
                ADDRESS.withName("timers"),
                SIZE_T.withName("size_of_timers"),
                ADDRESS.withName("clients"),
                SIZE_T.withName("size_of_clients"),
                ADDRESS.withName("services"),
                SIZE_T.withName("size_of_services"),
                ADDRESS.withName("events"),
                SIZE_T.withName("size_of_events"),
                ADDRESS.withName("impl")
        ).withName("rcl_wait_set_t");
        final StructLayout timer = MemoryLayout.structLayout(
                ADDRESS.withName("impl")
        ).withName("rcl_timer_t");
        final StructLayout clock = MemoryLayout.structLayout(
                JAVA_INT.withName("type"),
                MemoryLayout.paddingLayout(4L),
                ADDRESS.withName("jump_callbacks"),
                SIZE_T.withName("num_jump_callbacks"),
                ADDRESS.withName("get_now"),
                ADDRESS.withName("data"),
                allocator.withName("allocator")
        ).withName("rcl_clock_t");
        final StructLayout messageTypeSupport = MemoryLayout.structLayout(
                ADDRESS.withName("typesupport_identifier"),
                ADDRESS.withName("data"),
                ADDRESS.withName("func"),
                ADDRESS.withName("get_type_hash_func"),
                ADDRESS.withName("get_type_description_func"),
                ADDRESS.withName("get_type_description_sources_func")
        ).withName("rosidl_message_type_support_t");
        final StructLayout string = MemoryLayout.structLayout(
                ADDRESS.withName("data"),
                SIZE_T.withName("size"),
                SIZE_T.withName("capacity")
        ).withName("rosidl_runtime_c__String");
        final StructLayout u16String = MemoryLayout.structLayout(
                ADDRESS.withName("data"),
                SIZE_T.withName("size"),
                SIZE_T.withName("capacity")
        ).withName("rosidl_runtime_c__U16String");
        final StructLayout messageMember = MemoryLayout.structLayout(
                ADDRESS.withName("name_"),
                JAVA_BYTE.withName("type_id_"),
                MemoryLayout.paddingLayout(7L),
                SIZE_T.withName("string_upper_bound_"),
                ADDRESS.withName("members_"),
                BOOL.withName("is_key_"),
                BOOL.withName("is_array_"),
                MemoryLayout.paddingLayout(6L),
                SIZE_T.withName("array_size_"),
                BOOL.withName("is_upper_bound_"),
                MemoryLayout.paddingLayout(3L),
                JAVA_INT.withName("offset_"),
                ADDRESS.withName("default_value_"),
                ADDRESS.withName("size_function"),
                ADDRESS.withName("get_const_function"),
                ADDRESS.withName("get_function"),
                ADDRESS.withName("fetch_function"),
                ADDRESS.withName("assign_function"),
                ADDRESS.withName("resize_function"),
                BOOL.withName("is_rosidl_buffer_"),
                MemoryLayout.paddingLayout(7L)
        ).withName("rosidl_typesupport_introspection_c__MessageMember");
        final StructLayout messageMembers = MemoryLayout.structLayout(
                ADDRESS.withName("message_namespace_"),
                ADDRESS.withName("message_name_"),
                JAVA_INT.withName("member_count_"),
                MemoryLayout.paddingLayout(4L),
                SIZE_T.withName("size_of_"),
                BOOL.withName("has_any_key_member_"),
                MemoryLayout.paddingLayout(7L),
                ADDRESS.withName("members_"),
                ADDRESS.withName("init_function"),
                ADDRESS.withName("fini_function")
        ).withName("rosidl_typesupport_introspection_c__MessageMembers");
        return new RclLayouts("10.4", allocator, errorString, initOptions, context, node, nodeOptions, time,
                              qosProfile, publisher, publisherOptions, subscription, subscriptionOptions,
                              guardCondition, guardConditionOptions, waitSet, timer, clock, messageTypeSupport,
                              string, u16String, messageMember, messageMembers);
    }

    private static final Map<String, RclLayouts> TABLE = Map.of(
            "10.4", rcl_10_4()
    );

    // the canonical constructor's javadoc is generated from the record components
    public RclLayouts {
        Objects.requireNonNull(version, "version is null");
        Objects.requireNonNull(allocator, "allocator is null");
        Objects.requireNonNull(errorString, "errorString is null");
        Objects.requireNonNull(initOptions, "initOptions is null");
        Objects.requireNonNull(context, "context is null");
        for (final StructLayout struct : List.of(node, nodeOptions, time, qosProfile, publisher, publisherOptions,
                                                 subscription, subscriptionOptions, guardCondition,
                                                 guardConditionOptions, waitSet, timer, clock, messageTypeSupport,
                                                 string, u16String, messageMember, messageMembers)) {
            Objects.requireNonNull(struct, "a struct layout is null");
        }
    }

    /**
     * Returns the {@code major.minor} versions that have layouts.
     *
     * @return the supported {@code major.minor} versions, sorted.
     */
    public static Set<String> supportedVersions() {
        return new TreeSet<>(TABLE.keySet());
    }

    /**
     * Returns the layouts of a {@code major.minor} version.
     *
     * @param majorMinor the {@code major.minor} version, such as {@code 10.4}.
     * @return the layouts, or empty if the version is not supported.
     */
    public static Optional<RclLayouts> of(final String majorMinor) {
        Objects.requireNonNull(majorMinor, "majorMinor is null");
        return Optional.ofNullable(TABLE.get(majorMinor));
    }

    /**
     * Returns the layouts for an {@code rcl} version.
     *
     * @param version the version.
     * @return the layouts, or empty if the version is not supported.
     */
    public static Optional<RclLayouts> of(final RclVersion version) {
        Objects.requireNonNull(version, "version is null");
        return of(version.majorMinor());
    }

    /**
     * Returns all layouts, for checking them against measured sizes.
     *
     * @return the struct layouts of this version.
     */
    public Set<StructLayout> structs() {
        return Set.of(allocator, errorString, initOptions, context, node, nodeOptions, time, qosProfile, publisher,
                      publisherOptions, subscription, subscriptionOptions, guardCondition, guardConditionOptions,
                      waitSet, timer, clock, messageTypeSupport, string, u16String, messageMember, messageMembers);
    }
}
