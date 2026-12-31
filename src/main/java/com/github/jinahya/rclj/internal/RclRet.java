package com.github.jinahya.rclj.internal;

import com.github.jinahya.rclj.RclException;

/**
 * Turns {@code rcl_ret_t} values into exceptions.
 */
public final class RclRet {

    /**
     * {@code RCL_RET_OK}.
     */
    public static final int OK = 0;

    /**
     * Throws if {@code ret} is not {@link #OK}, with the error message {@code rcl} set in the current thread, which is
     * then cleared. Call it on the thread that made the call, right after the call.
     *
     * @param ret      the value returned by {@code function}.
     * @param function the name of the {@code rcl} function that returned {@code ret}.
     * @throws RclException if {@code ret} is not {@link #OK}.
     */
    public static void check(final int ret, final String function) {
        if (ret == OK) {
            return;
        }
        throw exception(ret, function);
    }

    /**
     * Returns an exception for a failed call, with the error message {@code rcl} set in the current thread, which is
     * then cleared.
     *
     * @param ret      the value returned by {@code function}; not {@link #OK}.
     * @param function the name of the {@code rcl} function that returned {@code ret}.
     * @return the exception.
     */
    public static RclException exception(final int ret, final String function) {
        final String error = Rcutils.errorIsSet() ? Rcutils.getErrorString() : "";
        Rcutils.resetError();
        return new RclException(function, ret, error);
    }

    private RclRet() {
        throw new AssertionError("instantiation is not allowed");
    }
}
