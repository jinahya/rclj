# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

rclj: Java bindings for the ROS 2 C client library (`rcl`, `rcutils`) built on the FFM API (Java 25, JPMS module
`rclj`, package `com.github.jinahya.rclj`). No jextract and no native shim: every downcall and struct layout is
written by hand.

## Commands

The native environment (ROS 2 Lyrical from RoboStack, CycloneDDS, OpenJDK 25, Maven) is declared in `pixi.toml` and
pinned by `pixi.lock`.
Run builds through pixi so `CONDA_PREFIX`, `JAVA_HOME`, `RMW_IMPLEMENTATION` and `ROS_AUTOMATIC_DISCOVERY_RANGE=LOCALHOST`
are set:

```sh
pixi run build                      # mvn -B package -DskipTests
pixi run test                       # mvn -B verify
pixi run mvn -B test -Dtest=ContextTest            # one test class
pixi run mvn -B test -Dtest='ContextTest#shutdown' # one test method
pixi run layout                     # compile src/test/c/layout.c against the installed headers, print sizes/offsets
pixi run layout --write             # also store them as src/test/resources/.../internal/layout-rcl-<major.minor>.txt
pixi run layout --check             # fail if they differ from the stored file
pixi shell                          # shell with the same environment
```

`pixi run layout` needs a C11 compiler as `cc` on PATH; pixi does not provide one.

Plain `mvn verify` outside pixi still works: tests that need `rcl` (`ContextTest`, `NodeTest`, `PubSubTest`,
`MessageTest`) skip themselves through `Ros.require()`, unless `RCLJ_REQUIRE_ROS=true` (set by pixi's activation), in
which case they fail; the pure-Java tests (`RclLayoutsTest`, `RclVersionTest`) always run. Surefire passes
`--enable-native-access=rclj`; the compiler runs with `-Xlint:all`. The parent POM is `io.github.jinahya:jinahya-parent`.

## Architecture

- **Public API** (`com.github.jinahya.rclj`): `Context` → `Node` → `Publisher` / `Subscription`; `Timer` and `WaitSet`
  belong to a `Context`; `Executor` (single-threaded callbacks) is built on `WaitSet`. `QoS` mirrors
  `rmw_qos_profile_t`. `RclException` carries function name + `rcl_ret_t` code + rcutils error string; `Rclj` reports
  install discovery.
- **Lifetimes and locking** (`NativeState`): every native object keeps its handles in a `NativeState` subclass (its
  `State`), registered with a shared `Cleaner` and never referencing the public object. States form a tree rooted at
  the context: releasing one releases its children first (reverse creation order), and a child's state holds its
  parent *object* so a parent is never cleaned before its children. All states of a context share one `Guard`: a fair
  `ReentrantReadWriteLock`. Operations (publish, take, wait, create) hold the read lock; `close()`/release holds the
  write lock; before taking it, it counts itself as pending and triggers every `WaitSet`'s private guard condition, so
  a `rcl_wait` without timeout returns, and a wait that starts meanwhile sees `isExclusivePending()` and returns
  instead of blocking. `WaitSet.wait` takes its wait-set monitor *before* the read lock (a queued wait must not hold
  the read lock), and reserves its subscriptions/timers in the `Guard` (rcl forbids one entity in two running waits).
  `rcl_take` and timer calls hold the read lock, then synchronize on their state. Never call user code while holding
  the read lock (it cannot be upgraded). A child's `fini()` runs after its parent is
  marked released, so it must use unchecked accessors such as `Node.State.nodeForFini()`.
- **Messages** (`MessageType`, `Message`): no generated code. `MessageType.of("pkg/msg/Name")` loads
  `<pkg>__rosidl_typesupport_introspection_c` and reads its `MessageMembers` (field names, type ids, offsets, and the
  `size`/`get`/`resize` function pointers used for every array and sequence); the `rosidl_typesupport_c` handle for
  pub/sub is loaded lazily. `Message` owns native memory (init/fini through the type's function pointers); nested
  messages are non-owning views that keep the root `Message` reachable. Views read from a sequence of messages carry
  the root's generation, which resizing a sequence of messages or `takeInto` bumps, making them stale (resize frees
  the elements). Public `Message` methods, `publish` and `takeInto` end with `Reference.reachabilityFence` so the
  message's cleaner cannot free it mid-call. `set` snapshots its input, copying values that share the target's memory.
  `long double` is rejected (its size is ABI-dependent). Note `.msg` `char` is introspected as `UINT8`.
- **`internal` package** (not exported): thin 1:1 wrappers over C functions.
  - `RclNative` locates the ROS 2 install once in a static initializer and records a `RuntimeException` from
    discovery/loading instead of throwing (64-bit platforms only). Lookup order: system property `rclj.ros.prefix`
    (exclusive), then `CONDA_PREFIX`, then `AMENT_PREFIX_PATH` entries; for each prefix it tries the prefix then its
    `Library` folder, looking for the `rcl` library in `lib` then `bin`. The first match wins, with no fallback to
    later candidates if loading it fails. It reads `share/rcl/package.xml` for the version, picks the matching
    `RclLayouts`, and provides `downcall(name, descriptor)`. System property `rclj.rcl.layouts` forces a different
    `major.minor` layout set. `RclNative.library(name)` loads other ROS libraries (message type supports,
    `rosidl_runtime_c`) from rcl's folder, then `lib`/`bin` of each `AMENT_PREFIX_PATH` entry.
  - `RclInit`, `RclNode`, `RclPublisher`, `RclSubscription`, `RclWait`, `RclGuardCondition`, `RclTimer`, `Rcutils`,
    `Rosidl`: `static final MethodHandle` per C function (C signature in a comment above each), exposed
    as static methods that keep the C return type; functions returning `rcl_ret_t` return a raw `int`, which callers
    check with `RclRet.check(ret, "rcl_fn_name")` (builds an `RclException` and resets the rcutils error state).
  - `RclLayouts`: per-`rcl` `major.minor` record of `StructLayout`s (currently only `10.4`, ROS 2 Lyrical). Structs
    are treated as opaque wherever possible; only those passed/returned by value or whose fields are read are laid out.
- **Layout verification**: `src/test/c/layout.c` prints `sizeof`/`alignof`/`offsetof` from the real headers;
  `RclLayoutsTest` checks size and alignment of every struct returned by `RclLayouts.structs()` against the stored
  `layout-rcl-<major.minor>.txt`, and that the native linker accepts each struct by value. Member offsets are checked
  only for members with a matching `FIELD(...)` line in `layout.c`; a member whose
  name doesn't match the C name is silently skipped. Struct and member layout names must be the C names.
  To add a struct: add a record component, build it in every `rcl_X_Y()` factory, include it in `structs()`, add
  `TYPE`/`FIELD` lines to `layout.c`, run `pixi run layout --write`, and commit the resource. To support a new `rcl`
  version: add an `rcl_X_Y()` factory, register it in `TABLE`, and commit its measured resource file.
  `pixi run layout --check` (run by CI on Linux x64/arm64 and macOS) fails when the installed headers drift from the
  stored file.

`NOTE.txt` records the design rationale (hand-written FFM over jextract; keep structs opaque; pin layouts in tests).
