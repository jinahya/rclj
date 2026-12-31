// Prints the sizes, alignments and field offsets of the rcl structs rclj lays out in Java, measured against the
// headers of the active ROS 2 install. Compare its output with the per-version table in
// com.github.jinahya.rclj.internal.RclLayouts (and RclLayoutsTest) when adding or updating a ROS 2 distro.
//
//   pixi run layout
//
// Output: one "name size align" line per struct, one "struct.field offset" line per field.

#include <stdalign.h>
#include <stddef.h>
#include <stdio.h>

#include <rcl/rcl.h>
#include <rcl/version.h>
#include <rcutils/allocator.h>
#include <rcutils/error_handling.h>
#include <rmw/qos_profiles.h>
#include <rosidl_runtime_c/message_type_support_struct.h>
#include <rosidl_runtime_c/string.h>
#include <rosidl_runtime_c/u16string.h>
#include <rosidl_typesupport_introspection_c/message_introspection.h>

#define TYPE(t) printf("%-50s %4zu %2zu\n", #t, sizeof(t), alignof(t))
#define FIELD(t, f) printf("  %-64s %4zu\n", #t "." #f, offsetof(t, f))

int main(void)
{
  printf("rcl %d.%d.%d\n", RCL_VERSION_MAJOR, RCL_VERSION_MINOR, RCL_VERSION_PATCH);

  TYPE(rcutils_allocator_t);
  TYPE(rcutils_error_string_t);

  TYPE(rcl_init_options_t);
  TYPE(rcl_context_t);
  FIELD(rcl_context_t, global_arguments);
  FIELD(rcl_context_t, impl);
  FIELD(rcl_context_t, instance_id_storage);

  TYPE(rcl_node_t);
  FIELD(rcl_node_t, context);
  FIELD(rcl_node_t, impl);
  TYPE(rcl_node_options_t);
  FIELD(rcl_node_options_t, allocator);
  FIELD(rcl_node_options_t, use_global_arguments);
  FIELD(rcl_node_options_t, arguments);
  FIELD(rcl_node_options_t, enable_rosout);
  FIELD(rcl_node_options_t, rosout_qos);
  TYPE(rcl_publisher_t);
  TYPE(rcl_publisher_options_t);
  FIELD(rcl_publisher_options_t, qos);
  FIELD(rcl_publisher_options_t, allocator);
  FIELD(rcl_publisher_options_t, rmw_publisher_options);
  FIELD(rcl_publisher_options_t, disable_loaned_message);
  TYPE(rmw_publisher_options_t);
  FIELD(rmw_publisher_options_t, rmw_specific_publisher_payload);
  FIELD(rmw_publisher_options_t, require_unique_network_flow_endpoints);
  TYPE(rcl_subscription_t);
  TYPE(rcl_subscription_options_t);
  FIELD(rcl_subscription_options_t, qos);
  FIELD(rcl_subscription_options_t, allocator);
  FIELD(rcl_subscription_options_t, rmw_subscription_options);
  FIELD(rcl_subscription_options_t, disable_loaned_message);
  TYPE(rmw_subscription_options_t);
  FIELD(rmw_subscription_options_t, rmw_specific_subscription_payload);
  FIELD(rmw_subscription_options_t, ignore_local_publications);
  FIELD(rmw_subscription_options_t, require_unique_network_flow_endpoints);
  FIELD(rmw_subscription_options_t, content_filter_options);
  FIELD(rmw_subscription_options_t, acceptable_buffer_backends);
  TYPE(rcl_guard_condition_t);
  FIELD(rcl_guard_condition_t, context);
  FIELD(rcl_guard_condition_t, impl);
  TYPE(rcl_guard_condition_options_t);
  TYPE(rcl_wait_set_t);
  FIELD(rcl_wait_set_t, subscriptions);
  FIELD(rcl_wait_set_t, size_of_subscriptions);
  FIELD(rcl_wait_set_t, guard_conditions);
  FIELD(rcl_wait_set_t, size_of_guard_conditions);
  FIELD(rcl_wait_set_t, timers);
  FIELD(rcl_wait_set_t, size_of_timers);
  FIELD(rcl_wait_set_t, clients);
  FIELD(rcl_wait_set_t, size_of_clients);
  FIELD(rcl_wait_set_t, services);
  FIELD(rcl_wait_set_t, size_of_services);
  FIELD(rcl_wait_set_t, events);
  FIELD(rcl_wait_set_t, size_of_events);
  FIELD(rcl_wait_set_t, impl);
  TYPE(rcl_timer_t);
  TYPE(rcl_clock_t);
  FIELD(rcl_clock_t, type);
  FIELD(rcl_clock_t, jump_callbacks);
  FIELD(rcl_clock_t, num_jump_callbacks);
  FIELD(rcl_clock_t, get_now);
  FIELD(rcl_clock_t, data);
  FIELD(rcl_clock_t, allocator);

  TYPE(rmw_time_t);
  FIELD(rmw_time_t, sec);
  FIELD(rmw_time_t, nsec);
  TYPE(rmw_qos_profile_t);
  FIELD(rmw_qos_profile_t, history);
  FIELD(rmw_qos_profile_t, depth);
  FIELD(rmw_qos_profile_t, reliability);
  FIELD(rmw_qos_profile_t, durability);
  FIELD(rmw_qos_profile_t, deadline);
  FIELD(rmw_qos_profile_t, lifespan);
  FIELD(rmw_qos_profile_t, liveliness);
  FIELD(rmw_qos_profile_t, liveliness_lease_duration);
  FIELD(rmw_qos_profile_t, avoid_ros_namespace_conventions);

  TYPE(rosidl_message_type_support_t);
  FIELD(rosidl_message_type_support_t, typesupport_identifier);
  FIELD(rosidl_message_type_support_t, data);
  FIELD(rosidl_message_type_support_t, func);
  FIELD(rosidl_message_type_support_t, get_type_hash_func);
  FIELD(rosidl_message_type_support_t, get_type_description_func);
  FIELD(rosidl_message_type_support_t, get_type_description_sources_func);
  TYPE(rosidl_runtime_c__String);
  FIELD(rosidl_runtime_c__String, data);
  FIELD(rosidl_runtime_c__String, size);
  FIELD(rosidl_runtime_c__String, capacity);
  TYPE(rosidl_runtime_c__U16String);
  FIELD(rosidl_runtime_c__U16String, data);
  FIELD(rosidl_runtime_c__U16String, size);
  FIELD(rosidl_runtime_c__U16String, capacity);
  TYPE(rosidl_typesupport_introspection_c__MessageMember);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, name_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, type_id_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, string_upper_bound_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, members_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, is_key_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, is_array_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, array_size_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, is_upper_bound_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, offset_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, default_value_);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, size_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, get_const_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, get_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, fetch_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, assign_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, resize_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMember, is_rosidl_buffer_);
  TYPE(rosidl_typesupport_introspection_c__MessageMembers);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, message_namespace_);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, message_name_);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, member_count_);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, size_of_);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, has_any_key_member_);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, members_);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, init_function);
  FIELD(rosidl_typesupport_introspection_c__MessageMembers, fini_function);
  return 0;
}
