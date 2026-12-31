package com.github.jinahya.rclj;

import java.io.Serial;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Thrown when an {@code rcl} function returns an error.
 *
 * @see <a href="https://github.com/ros2/rcl/blob/rolling/rcl/include/rcl/types.h">rcl/types.h</a>
 */
public class RclException
        extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * {@code RCL_RET_ERROR}: an unspecified error.
     */
    public static final int RET_ERROR = 1;

    /**
     * {@code RCL_RET_TIMEOUT}.
     */
    public static final int RET_TIMEOUT = 2;

    /**
     * {@code RCL_RET_BAD_ALLOC}.
     */
    public static final int RET_BAD_ALLOC = 10;

    /**
     * {@code RCL_RET_INVALID_ARGUMENT}.
     */
    public static final int RET_INVALID_ARGUMENT = 11;

    /**
     * {@code RCL_RET_ALREADY_INIT}.
     */
    public static final int RET_ALREADY_INIT = 100;

    /**
     * {@code RCL_RET_NOT_INIT}.
     */
    public static final int RET_NOT_INIT = 101;

    /**
     * {@code RCL_RET_ALREADY_SHUTDOWN}.
     */
    public static final int RET_ALREADY_SHUTDOWN = 106;

    /**
     * {@code RCL_RET_INVALID_ROS_ARGS}.
     */
    public static final int RET_INVALID_ROS_ARGS = 1003;

    private static final Map<Integer, String> NAMES = Map.ofEntries(
            Map.entry(1, "RCL_RET_ERROR"),
            Map.entry(2, "RCL_RET_TIMEOUT"),
            Map.entry(3, "RCL_RET_UNSUPPORTED"),
            Map.entry(10, "RCL_RET_BAD_ALLOC"),
            Map.entry(11, "RCL_RET_INVALID_ARGUMENT"),
            Map.entry(12, "RCL_RET_INCORRECT_RMW_IMPLEMENTATION"),
            Map.entry(100, "RCL_RET_ALREADY_INIT"),
            Map.entry(101, "RCL_RET_NOT_INIT"),
            Map.entry(102, "RCL_RET_MISMATCHED_RMW_ID"),
            Map.entry(103, "RCL_RET_TOPIC_NAME_INVALID"),
            Map.entry(104, "RCL_RET_SERVICE_NAME_INVALID"),
            Map.entry(105, "RCL_RET_UNKNOWN_SUBSTITUTION"),
            Map.entry(106, "RCL_RET_ALREADY_SHUTDOWN"),
            Map.entry(107, "RCL_RET_NOT_FOUND"),
            Map.entry(200, "RCL_RET_NODE_INVALID"),
            Map.entry(201, "RCL_RET_NODE_INVALID_NAME"),
            Map.entry(202, "RCL_RET_NODE_INVALID_NAMESPACE"),
            Map.entry(203, "RCL_RET_NODE_NAME_NON_EXISTENT"),
            Map.entry(300, "RCL_RET_PUBLISHER_INVALID"),
            Map.entry(400, "RCL_RET_SUBSCRIPTION_INVALID"),
            Map.entry(401, "RCL_RET_SUBSCRIPTION_TAKE_FAILED"),
            Map.entry(500, "RCL_RET_CLIENT_INVALID"),
            Map.entry(501, "RCL_RET_CLIENT_TAKE_FAILED"),
            Map.entry(600, "RCL_RET_SERVICE_INVALID"),
            Map.entry(601, "RCL_RET_SERVICE_TAKE_FAILED"),
            Map.entry(800, "RCL_RET_TIMER_INVALID"),
            Map.entry(801, "RCL_RET_TIMER_CANCELED"),
            Map.entry(900, "RCL_RET_WAIT_SET_INVALID"),
            Map.entry(901, "RCL_RET_WAIT_SET_EMPTY"),
            Map.entry(902, "RCL_RET_WAIT_SET_FULL"),
            Map.entry(1001, "RCL_RET_INVALID_REMAP_RULE"),
            Map.entry(1002, "RCL_RET_WRONG_LEXEME"),
            Map.entry(1003, "RCL_RET_INVALID_ROS_ARGS"),
            Map.entry(1010, "RCL_RET_INVALID_PARAM_RULE"),
            Map.entry(1020, "RCL_RET_INVALID_LOG_LEVEL_RULE"),
            Map.entry(2000, "RCL_RET_EVENT_INVALID"),
            Map.entry(2001, "RCL_RET_EVENT_TAKE_FAILED")
    );

    /**
     * Returns the name of an {@code rcl_ret_t} value, such as {@code RCL_RET_INVALID_ARGUMENT}.
     *
     * @param code the value.
     * @return the name, or empty if the value is unknown.
     */
    public static Optional<String> nameOf(final int code) {
        return Optional.ofNullable(NAMES.get(code));
    }

    private static String message(final String function, final int code, final String error) {
        final String name = nameOf(code).orElse("unknown");
        return function + " failed with " + name + " (" + code + ")" + (error.isEmpty() ? "" : ": " + error);
    }

    /**
     * Creates a new instance.
     *
     * @param function the {@code rcl} function that failed.
     * @param code     the {@code rcl_ret_t} it returned.
     * @param error    the error message {@code rcl} set; may be empty.
     */
    public RclException(final String function, final int code, final String error) {
        super(message(Objects.requireNonNull(function, "function is null"), code,
                      Objects.requireNonNull(error, "error is null")));
        this.function = function;
        this.code = code;
        this.error = error;
    }

    /**
     * Returns the {@code rcl} function that failed.
     *
     * @return the name of the function.
     */
    public String getFunction() {
        return function;
    }

    /**
     * Returns the {@code rcl_ret_t} the function returned.
     *
     * @return the {@code rcl_ret_t}.
     */
    public int getCode() {
        return code;
    }

    /**
     * Returns the error message {@code rcl} set.
     *
     * @return the error message; empty if none was set.
     */
    public String getError() {
        return error;
    }

    private final String function;

    private final int code;

    private final String error;
}
