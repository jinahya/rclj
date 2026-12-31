package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclLayouts;

import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.time.Duration;
import java.util.Objects;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * A quality of service profile ({@code rmw_qos_profile_t}) for a {@link Publisher} or {@link Subscription}.
 * <p>
 * Durations of {@link Duration#ZERO} mean "unspecified" ({@code RMW_DURATION_UNSPECIFIED}), which leaves the value to
 * the middleware; {@link #INFINITE} is {@code RMW_DURATION_INFINITE}.
 *
 * @param history                      how many samples to keep.
 * @param depth                        the queue size, for {@link History#KEEP_LAST}.
 * @param reliability                  whether delivery is guaranteed.
 * @param durability                   whether late joiners get earlier samples.
 * @param deadline                     the expected maximum period between samples.
 * @param lifespan                     the age after which samples expire.
 * @param liveliness                   how a publisher shows it is alive.
 * @param livelinessLeaseDuration      the time within which a publisher must show it is alive.
 * @param avoidRosNamespaceConventions whether to bypass the ROS topic name mangling.
 * @see <a href="https://docs.ros.org/en/rolling/Concepts/Intermediate/About-Quality-of-Service-Settings.html">About
 *         Quality of Service settings</a>
 */
public record QoS(History history,
                  long depth,
                  Reliability reliability,
                  Durability durability,
                  Duration deadline,
                  Duration lifespan,
                  Liveliness liveliness,
                  Duration livelinessLeaseDuration,
                  boolean avoidRosNamespaceConventions) {

    /**
     * {@code rmw_qos_history_policy_t}.
     */
    public enum History {
        /**
         * {@code RMW_QOS_POLICY_HISTORY_SYSTEM_DEFAULT}.
         */
        SYSTEM_DEFAULT,
        /**
         * {@code RMW_QOS_POLICY_HISTORY_KEEP_LAST}.
         */
        KEEP_LAST,
        /**
         * {@code RMW_QOS_POLICY_HISTORY_KEEP_ALL}.
         */
        KEEP_ALL,
        /**
         * {@code RMW_QOS_POLICY_HISTORY_UNKNOWN}.
         */
        UNKNOWN
    }

    /**
     * {@code rmw_qos_reliability_policy_t}.
     */
    public enum Reliability {
        /**
         * {@code RMW_QOS_POLICY_RELIABILITY_SYSTEM_DEFAULT}.
         */
        SYSTEM_DEFAULT,
        /**
         * {@code RMW_QOS_POLICY_RELIABILITY_RELIABLE}.
         */
        RELIABLE,
        /**
         * {@code RMW_QOS_POLICY_RELIABILITY_BEST_EFFORT}.
         */
        BEST_EFFORT,
        /**
         * {@code RMW_QOS_POLICY_RELIABILITY_UNKNOWN}.
         */
        UNKNOWN,
        /**
         * {@code RMW_QOS_POLICY_RELIABILITY_BEST_AVAILABLE}; for subscriptions only.
         */
        BEST_AVAILABLE
    }

    /**
     * {@code rmw_qos_durability_policy_t}.
     */
    public enum Durability {
        /**
         * {@code RMW_QOS_POLICY_DURABILITY_SYSTEM_DEFAULT}.
         */
        SYSTEM_DEFAULT,
        /**
         * {@code RMW_QOS_POLICY_DURABILITY_TRANSIENT_LOCAL}.
         */
        TRANSIENT_LOCAL,
        /**
         * {@code RMW_QOS_POLICY_DURABILITY_VOLATILE}.
         */
        VOLATILE,
        /**
         * {@code RMW_QOS_POLICY_DURABILITY_UNKNOWN}.
         */
        UNKNOWN,
        /**
         * {@code RMW_QOS_POLICY_DURABILITY_BEST_AVAILABLE}; for subscriptions only.
         */
        BEST_AVAILABLE
    }

    /**
     * {@code rmw_qos_liveliness_policy_t}.
     */
    public enum Liveliness {
        /**
         * {@code RMW_QOS_POLICY_LIVELINESS_SYSTEM_DEFAULT}.
         */
        SYSTEM_DEFAULT(0),
        /**
         * {@code RMW_QOS_POLICY_LIVELINESS_AUTOMATIC}.
         */
        AUTOMATIC(1),
        /**
         * {@code RMW_QOS_POLICY_LIVELINESS_MANUAL_BY_TOPIC}.
         */
        MANUAL_BY_TOPIC(3),
        /**
         * {@code RMW_QOS_POLICY_LIVELINESS_UNKNOWN}.
         */
        UNKNOWN(4),
        /**
         * {@code RMW_QOS_POLICY_LIVELINESS_BEST_AVAILABLE}; for subscriptions only.
         */
        BEST_AVAILABLE(5);

        Liveliness(final int value) {
            this.value = value;
        }

        static Liveliness of(final int value) {
            for (final Liveliness liveliness : values()) {
                if (liveliness.value == value) {
                    return liveliness;
                }
            }
            return UNKNOWN;
        }

        final int value;
    }

    /**
     * {@code RMW_DURATION_INFINITE}.
     */
    public static final Duration INFINITE = Duration.ofSeconds(9223372036L, 854775807L);

    /**
     * {@code rmw_qos_profile_default}: keep last 10, reliable, volatile.
     */
    public static final QoS DEFAULT = new QoS(
            History.KEEP_LAST, 10L, Reliability.RELIABLE, Durability.VOLATILE, Duration.ZERO, Duration.ZERO,
            Liveliness.SYSTEM_DEFAULT, Duration.ZERO, false);

    /**
     * {@code rmw_qos_profile_sensor_data}: keep last 5, best effort, volatile.
     */
    public static final QoS SENSOR_DATA = new QoS(
            History.KEEP_LAST, 5L, Reliability.BEST_EFFORT, Durability.VOLATILE, Duration.ZERO, Duration.ZERO,
            Liveliness.SYSTEM_DEFAULT, Duration.ZERO, false);

    /**
     * Returns {@link #DEFAULT} with another queue depth.
     *
     * @param depth the queue depth; not negative.
     * @return the profile.
     */
    public static QoS keepLast(final long depth) {
        return DEFAULT.withDepth(depth);
    }

    /**
     * Creates a new instance.
     *
     * @param history                      how many samples to keep.
     * @param depth                        the queue size, for {@link History#KEEP_LAST}; not negative.
     * @param reliability                  whether delivery is guaranteed.
     * @param durability                   whether late joiners get earlier samples.
     * @param deadline                     the expected maximum period between samples; not negative.
     * @param lifespan                     the age after which samples expire; not negative.
     * @param liveliness                   how a publisher shows it is alive.
     * @param livelinessLeaseDuration      the time within which a publisher must show it is alive; not negative.
     * @param avoidRosNamespaceConventions whether to bypass the ROS topic name mangling.
     */
    public QoS {
        Objects.requireNonNull(history, "history is null");
        if (depth < 0L) {
            throw new IllegalArgumentException("negative depth: " + depth);
        }
        Objects.requireNonNull(reliability, "reliability is null");
        Objects.requireNonNull(durability, "durability is null");
        requireNotNegative(deadline, "deadline");
        requireNotNegative(lifespan, "lifespan");
        Objects.requireNonNull(liveliness, "liveliness is null");
        requireNotNegative(livelinessLeaseDuration, "livelinessLeaseDuration");
    }

    private static void requireNotNegative(final Duration duration, final String name) {
        Objects.requireNonNull(duration, () -> name + " is null");
        if (duration.isNegative()) {
            throw new IllegalArgumentException("negative " + name + ": " + duration);
        }
    }

    /**
     * Returns a copy with another history.
     *
     * @param history the history.
     * @return the copy.
     */
    public QoS withHistory(final History history) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    /**
     * Returns a copy with another depth.
     *
     * @param depth the depth; not negative.
     * @return the copy.
     */
    public QoS withDepth(final long depth) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    /**
     * Returns a copy with another reliability.
     *
     * @param reliability the reliability.
     * @return the copy.
     */
    public QoS withReliability(final Reliability reliability) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    /**
     * Returns a copy with another durability.
     *
     * @param durability the durability.
     * @return the copy.
     */
    public QoS withDurability(final Durability durability) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    /**
     * Returns a copy with another deadline.
     *
     * @param deadline the deadline.
     * @return the copy.
     */
    public QoS withDeadline(final Duration deadline) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    /**
     * Returns a copy with another lifespan.
     *
     * @param lifespan the lifespan.
     * @return the copy.
     */
    public QoS withLifespan(final Duration lifespan) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    /**
     * Returns a copy with another liveliness and lease duration.
     *
     * @param liveliness              the liveliness.
     * @param livelinessLeaseDuration the lease duration.
     * @return the copy.
     */
    public QoS withLiveliness(final Liveliness liveliness, final Duration livelinessLeaseDuration) {
        return new QoS(history, depth, reliability, durability, deadline, lifespan, liveliness,
                       livelinessLeaseDuration, avoidRosNamespaceConventions);
    }

    // ----------------------------------------------------------------------------------------------- rmw_qos_profile_t

    private static long offset(final StructLayout layout, final String name) {
        return layout.byteOffset(PathElement.groupElement(name));
    }

    static QoS read(final StructLayout layout, final MemorySegment profile) {
        return new QoS(
                enumOf(History.values(), profile.get(JAVA_INT, offset(layout, "history"))),
                profile.get(RclLayouts.SIZE_T, offset(layout, "depth")),
                enumOf(Reliability.values(), profile.get(JAVA_INT, offset(layout, "reliability"))),
                enumOf(Durability.values(), profile.get(JAVA_INT, offset(layout, "durability"))),
                readTime(profile, offset(layout, "deadline")),
                readTime(profile, offset(layout, "lifespan")),
                Liveliness.of(profile.get(JAVA_INT, offset(layout, "liveliness"))),
                readTime(profile, offset(layout, "liveliness_lease_duration")),
                profile.get(RclLayouts.BOOL, offset(layout, "avoid_ros_namespace_conventions")));
    }

    void write(final StructLayout layout, final MemorySegment profile) {
        profile.set(JAVA_INT, offset(layout, "history"), history.ordinal());
        profile.set(RclLayouts.SIZE_T, offset(layout, "depth"), depth);
        profile.set(JAVA_INT, offset(layout, "reliability"), reliability.ordinal());
        profile.set(JAVA_INT, offset(layout, "durability"), durability.ordinal());
        writeTime(profile, offset(layout, "deadline"), deadline);
        writeTime(profile, offset(layout, "lifespan"), lifespan);
        profile.set(JAVA_INT, offset(layout, "liveliness"), liveliness.value);
        writeTime(profile, offset(layout, "liveliness_lease_duration"), livelinessLeaseDuration);
        profile.set(RclLayouts.BOOL, offset(layout, "avoid_ros_namespace_conventions"), avoidRosNamespaceConventions);
    }

    private static <E extends Enum<E>> E enumOf(final E[] values, final int value) {
        if (value >= 0 && value < values.length) {
            return values[value];
        }
        return Enum.valueOf(values[0].getDeclaringClass(), "UNKNOWN");
    }

    // rmw_time_t: uint64_t sec, uint64_t nsec; rmw normalizes nsec, but it may exceed a second
    private static Duration readTime(final MemorySegment profile, final long offset) {
        final long sec = profile.get(JAVA_LONG, offset);
        final long nsec = profile.get(JAVA_LONG, offset + Long.BYTES);
        if (sec < 0L || nsec < 0L) { // beyond what Duration's seconds can hold as unsigned
            return INFINITE;
        }
        try {
            return Duration.ofSeconds(sec, nsec);
        } catch (final ArithmeticException ae) {
            return INFINITE;
        }
    }

    private static void writeTime(final MemorySegment profile, final long offset, final Duration duration) {
        profile.set(JAVA_LONG, offset, duration.getSeconds());
        profile.set(JAVA_LONG, offset + Long.BYTES, duration.getNano());
    }
}
