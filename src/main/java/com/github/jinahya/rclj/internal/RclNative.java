package com.github.jinahya.rclj.internal;

import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Finds and loads the native ROS 2 libraries ({@code rcl}, {@code rcutils}) and links functions from them.
 * <p>
 * The ROS 2 install is looked up, in order, at
 * <ol>
 *   <li>the {@value #PREFIX_PROPERTY} system property, if set (and nothing else then);</li>
 *   <li>the {@code CONDA_PREFIX} environment variable, which {@code pixi run} and {@code pixi shell} set;</li>
 *   <li>each entry of the {@code AMENT_PREFIX_PATH} environment variable, which a ROS 2 {@code setup} script sets.</li>
 * </ol>
 * A prefix qualifies if it, or its {@code Library} folder (conda on Windows), has {@code share/rcl/package.xml} and the
 * {@code rcl} library in {@code lib} or {@code bin}.
 * <p>
 * The installed {@code rcl} version must have layouts in {@link RclLayouts}; the {@value #LAYOUTS_PROPERTY} system
 * property names a {@code major.minor} version whose layouts to use instead, at your own risk, such as for a Rolling
 * build that is ABI-compatible with a supported release.
 */
public final class RclNative {

    /**
     * The system property that names the ROS 2 install prefix to use.
     */
    public static final String PREFIX_PROPERTY = "rclj.ros.prefix";

    /**
     * The system property that names the {@code major.minor} version whose layouts to use, instead of those of the
     * installed {@code rcl} version.
     */
    public static final String LAYOUTS_PROPERTY = "rclj.rcl.layouts";

    /**
     * A loaded ROS 2 install.
     *
     * @param prefix           the install root (where {@code share/rcl/package.xml} is).
     * @param libraryDirectory the folder the libraries were loaded from.
     * @param version          the installed {@code rcl} version.
     * @param layouts          the struct layouts in use.
     * @param lookup           the symbols of {@code rcl} and {@code rcutils}.
     */
    record Installation(Path prefix, Path libraryDirectory, RclVersion version, RclLayouts layouts,
                        SymbolLookup lookup) {

    }

    private static final Linker LINKER = Linker.nativeLinker();

    private static final Installation INSTALLATION;

    private static final RuntimeException FAILURE;

    static {
        Installation installation = null;
        RuntimeException failure = null;
        try {
            installation = load();
        } catch (final RuntimeException e) {
            failure = e;
        }
        INSTALLATION = installation;
        FAILURE = failure;
    }

    private static List<Path> candidatePrefixes() {
        final String property = System.getProperty(PREFIX_PROPERTY);
        if (property != null && !property.isBlank()) {
            return List.of(Path.of(property));
        }
        final List<Path> prefixes = new ArrayList<>();
        final String conda = System.getenv("CONDA_PREFIX");
        if (conda != null && !conda.isBlank()) {
            prefixes.add(Path.of(conda));
        }
        final String ament = System.getenv("AMENT_PREFIX_PATH");
        if (ament != null) {
            for (final String entry : ament.split(File.pathSeparator)) {
                if (!entry.isBlank()) {
                    prefixes.add(Path.of(entry));
                }
            }
        }
        return prefixes;
    }

    private static Installation load() {
        if (ValueLayout.ADDRESS.byteSize() != Long.BYTES) {
            throw new IllegalStateException("rclj supports 64-bit platforms only");
        }
        final String rcl = System.mapLibraryName("rcl");
        final String rcutils = System.mapLibraryName("rcutils");
        final List<Path> prefixes = candidatePrefixes();
        if (prefixes.isEmpty()) {
            throw new IllegalStateException(
                    "no ROS 2 install found: set -D" + PREFIX_PROPERTY + "=<prefix>, run through pixi, or source a" +
                    " ROS 2 setup script (CONDA_PREFIX and AMENT_PREFIX_PATH are both unset)");
        }
        for (final Path prefix : prefixes) {
            for (final Path root : List.of(prefix, prefix.resolve("Library"))) {
                final Path packageXml = root.resolve("share").resolve("rcl").resolve("package.xml");
                if (!Files.isRegularFile(packageXml)) {
                    continue;
                }
                for (final String folder : List.of("lib", "bin")) {
                    final Path directory = root.resolve(folder);
                    if (Files.isRegularFile(directory.resolve(rcl))) {
                        return load(root, directory, packageXml, rcl, rcutils);
                    }
                }
            }
        }
        throw new IllegalStateException("no ROS 2 install with " + rcl + " found in " + prefixes);
    }

    private static Installation load(final Path root, final Path directory, final Path packageXml, final String rcl,
                                     final String rcutils) {
        final RclVersion version;
        try {
            version = RclVersion.fromPackageXml(Files.readString(packageXml, StandardCharsets.UTF_8));
        } catch (final IOException ioe) {
            throw new UncheckedIOException("failed to read " + packageXml, ioe);
        }
        final String override = System.getProperty(LAYOUTS_PROPERTY);
        final String key = override == null || override.isBlank() ? version.majorMinor() : override.strip();
        final RclLayouts layouts = RclLayouts.of(key).orElseThrow(() -> new IllegalStateException(
                "rcl " + version + " (" + root + ") is not supported by this rclj; supported: " +
                RclLayouts.supportedVersions() +
                (override == null ? "" : " (-D" + LAYOUTS_PROPERTY + "=" + key + ")")));
        final Arena arena = Arena.global();
        final SymbolLookup lookup = SymbolLookup.libraryLookup(directory.resolve(rcl), arena)
                .or(SymbolLookup.libraryLookup(directory.resolve(rcutils), arena));
        return new Installation(root, directory, version, layouts, lookup);
    }

    /**
     * Tells whether the ROS 2 libraries are loaded and supported.
     *
     * @return {@code true} if they are; {@code false} otherwise.
     * @see #failure()
     */
    public static boolean isAvailable() {
        return INSTALLATION != null;
    }

    /**
     * Returns why the ROS 2 libraries are not available.
     *
     * @return the failure, or empty if they are available.
     */
    public static Optional<RuntimeException> failure() {
        return Optional.ofNullable(FAILURE);
    }

    private static Installation installation() {
        if (INSTALLATION == null) {
            throw new IllegalStateException("ROS 2 libraries are not available: " + FAILURE.getMessage(), FAILURE);
        }
        return INSTALLATION;
    }

    /**
     * Makes sure the ROS 2 libraries are available.
     *
     * @throws IllegalStateException if they are not; its cause says why.
     */
    public static void require() {
        installation();
    }

    /**
     * Returns the installed {@code rcl} version.
     *
     * @return the installed {@code rcl} version.
     * @throws IllegalStateException if the ROS 2 libraries are not available.
     */
    public static RclVersion version() {
        return installation().version();
    }

    /**
     * Returns the install root in use.
     *
     * @return the install root.
     * @throws IllegalStateException if the ROS 2 libraries are not available.
     */
    public static Path prefix() {
        return installation().prefix();
    }

    /**
     * Returns the struct layouts in use.
     *
     * @return the struct layouts in use.
     * @throws IllegalStateException if the ROS 2 libraries are not available.
     */
    public static RclLayouts layouts() {
        return installation().layouts();
    }

    /**
     * Links a function of {@code rcl} or {@code rcutils}.
     *
     * @param name       the name of the function.
     * @param descriptor the descriptor of the function.
     * @return a method handle of the function.
     * @throws IllegalStateException if the ROS 2 libraries are not available, or have no such function.
     */
    static MethodHandle downcall(final String name, final FunctionDescriptor descriptor) {
        Objects.requireNonNull(name, "name is null");
        Objects.requireNonNull(descriptor, "descriptor is null");
        final Installation installation = installation();
        return LINKER.downcallHandle(
                installation.lookup().find(name).orElseThrow(() -> new IllegalStateException(
                        "no " + name + " in rcl " + installation.version() + " (" + installation.libraryDirectory() +
                        ")")),
                descriptor);
    }

    /**
     * Links a function of another library of the ROS 2 install, such as a message package's type support.
     *
     * @param library    the library name without platform prefix or suffix, such as {@code rosidl_runtime_c}.
     * @param name       the name of the function.
     * @param descriptor the descriptor of the function.
     * @return a method handle of the function.
     * @throws IllegalStateException if the ROS 2 libraries are not available, or the library or function is not found.
     */
    static MethodHandle downcall(final String library, final String name, final FunctionDescriptor descriptor) {
        Objects.requireNonNull(name, "name is null");
        Objects.requireNonNull(descriptor, "descriptor is null");
        return LINKER.downcallHandle(
                library(library).find(name).orElseThrow(() -> new IllegalStateException(
                        "no " + name + " in " + System.mapLibraryName(library))),
                descriptor);
    }

    /**
     * Returns a method handle that calls a C function pointer, passed as the first argument.
     *
     * @param descriptor the descriptor of the function.
     * @return a method handle whose first parameter is the function's address.
     */
    static MethodHandle pointerCall(final FunctionDescriptor descriptor) {
        return LINKER.downcallHandle(Objects.requireNonNull(descriptor, "descriptor is null"));
    }

    private static final Map<String, SymbolLookup> LIBRARIES = new ConcurrentHashMap<>();

    /**
     * Loads a library of the ROS 2 install, once. It is looked for in the folder {@code rcl} was loaded from, then in
     * the {@code lib} and {@code bin} folders of each {@code AMENT_PREFIX_PATH} entry (where workspaces overlaid on the
     * install put their packages).
     *
     * @param library the library name without platform prefix or suffix, such as
     *                {@code std_msgs__rosidl_typesupport_c}.
     * @return the symbols of the library.
     * @throws IllegalStateException if the ROS 2 libraries are not available, or the library is not found.
     */
    static SymbolLookup library(final String library) {
        Objects.requireNonNull(library, "library is null");
        final Installation installation = installation();
        return LIBRARIES.computeIfAbsent(library, l -> {
            final String file = System.mapLibraryName(l);
            final List<Path> directories = new ArrayList<>();
            directories.add(installation.libraryDirectory());
            final String ament = System.getenv("AMENT_PREFIX_PATH");
            if (ament != null) {
                for (final String entry : ament.split(File.pathSeparator)) {
                    if (!entry.isBlank()) {
                        directories.add(Path.of(entry, "lib"));
                        directories.add(Path.of(entry, "bin"));
                    }
                }
            }
            for (final Path directory : directories) {
                final Path path = directory.resolve(file);
                if (Files.isRegularFile(path)) {
                    return SymbolLookup.libraryLookup(path, Arena.global());
                }
            }
            throw new IllegalStateException("no " + file + " found in " + directories);
        });
    }

    /**
     * Reads a NUL-terminated string a native function returned.
     *
     * @param pointer the {@code const char *}; may be {@code NULL}.
     * @return the string, or {@code null} if {@code pointer} is {@code NULL}.
     */
    static @Nullable String string(final MemorySegment pointer) {
        if (pointer.equals(MemorySegment.NULL)) {
            return null;
        }
        return pointer.reinterpret(Long.MAX_VALUE).getString(0L);
    }

    /**
     * Rethrows a throwable from {@link MethodHandle#invokeExact(Object...)} unchanged if unchecked, wrapped otherwise.
     *
     * @param t the throwable.
     * @return never returns; declared so that callers can {@code throw rethrow(t)}.
     */
    static RuntimeException rethrow(final Throwable t) {
        if (t instanceof RuntimeException re) {
            throw re;
        }
        if (t instanceof Error e) {
            throw e;
        }
        throw new IllegalStateException(t);
    }

    private RclNative() {
        throw new AssertionError("instantiation is not allowed");
    }
}
