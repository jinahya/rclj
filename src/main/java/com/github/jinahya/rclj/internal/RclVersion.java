package com.github.jinahya.rclj.internal;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The version of an installed {@code rcl} package, such as {@code 10.4.5}.
 * <p>
 * {@code rcl} has no function that reports its version at runtime, so the version is read from the {@code package.xml}
 * that every ROS 2 install keeps at {@code share/rcl/package.xml}.
 *
 * @param major the major version.
 * @param minor the minor version.
 * @param patch the patch version.
 */
public record RclVersion(int major, int minor, int patch)
        implements Comparable<RclVersion> {

    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)");

    private static final Pattern PACKAGE_XML_VERSION = Pattern.compile("<version>\\s*([^<]*?)\\s*</version>");

    /**
     * Creates a new instance.
     *
     * @param major the major version.
     * @param minor the minor version.
     * @param patch the patch version.
     */
    public RclVersion {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("negative version component: " + major + "." + minor + "." + patch);
        }
    }

    /**
     * Parses a version such as {@code 10.4.5}.
     *
     * @param text the text to parse.
     * @return the version.
     * @throws IllegalArgumentException if {@code text} is not a {@code major.minor.patch} version.
     */
    public static RclVersion parse(final String text) {
        Objects.requireNonNull(text, "text is null");
        final Matcher matcher = VERSION.matcher(text.strip());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("not a major.minor.patch version: '" + text + "'");
        }
        return new RclVersion(Integer.parseInt(matcher.group(1)),
                              Integer.parseInt(matcher.group(2)),
                              Integer.parseInt(matcher.group(3)));
    }

    /**
     * Reads the version from the content of a ROS 2 {@code package.xml}.
     *
     * @param content the content of the {@code package.xml}.
     * @return the version.
     * @throws IllegalArgumentException if {@code content} has no parsable {@code <version>} element.
     */
    public static RclVersion fromPackageXml(final String content) {
        Objects.requireNonNull(content, "content is null");
        final Matcher matcher = PACKAGE_XML_VERSION.matcher(content);
        if (!matcher.find()) {
            throw new IllegalArgumentException("no <version> element in package.xml");
        }
        return parse(matcher.group(1));
    }

    /**
     * Returns the {@code major.minor} part of this version, such as {@code 10.4}, which selects the struct layouts.
     *
     * @return the {@code major.minor} part of this version.
     */
    public String majorMinor() {
        return major + "." + minor;
    }

    @Override
    public int compareTo(final RclVersion o) {
        int c = Integer.compare(major, o.major);
        if (c == 0) {
            c = Integer.compare(minor, o.minor);
        }
        if (c == 0) {
            c = Integer.compare(patch, o.patch);
        }
        return c;
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
