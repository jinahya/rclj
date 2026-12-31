import org.jspecify.annotations.NullMarked;

/**
 * Java bindings for the ROS 2 C client library ({@code rcl}), implemented with the Foreign Function &amp; Memory API.
 * <p>
 * Applications must grant native access to this module, e.g. {@code --enable-native-access=rclj}.
 */
@NullMarked
module rclj {
    requires static transitive org.jspecify;

    exports com.github.jinahya.rclj;
}
