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
pixi shell                          # shell with the same environment
```

`pixi run layout` needs a C11 compiler as `cc` on PATH; pixi does not provide one.

Plain `mvn verify` outside pixi still works: tests that need `rcl` (e.g. `ContextTest`) skip themselves via
`assumeTrue(Rclj.isAvailable())`; the pure-Java tests (`RclLayoutsTest`, `RclVersionTest`) always run. Surefire passes
`--enable-native-access=rclj`; the compiler runs with `-Xlint:all`. The parent POM is `io.github.jinahya:jinahya-parent`.

## Architecture

- **Public API** (`com.github.jinahya.rclj`): `Context` (wraps `rcl_context_t`; `AutoCloseable`, with a `Cleaner`
  fallback whose native state lives in a separate `State` object so the cleaner doesn't reference `Context`),
  `RclException` (function name + `rcl_ret_t` code + rcutils error string), `Rclj` (install discovery status/version).
  `Context.shutdown()` only invalidates (`rcl_shutdown`); `close()` is synchronized and idempotent: it shuts down a
  still-valid context, calls `rcl_context_fini`, and closes the arena even if those fail.
- **`internal` package** (not exported): thin 1:1 wrappers over C functions.
  - `RclNative` locates the ROS 2 install once in a static initializer and records a `RuntimeException` from
    discovery/loading instead of throwing (64-bit platforms only). Lookup order: system property `rclj.ros.prefix`
    (exclusive), then `CONDA_PREFIX`, then `AMENT_PREFIX_PATH` entries; for each prefix it tries the prefix then its
    `Library` folder, looking for the `rcl` library in `lib` then `bin`. The first match wins, with no fallback to
    later candidates if loading it fails. It reads `share/rcl/package.xml` for the version, picks the matching
    `RclLayouts`, and provides `downcall(name, descriptor)`. System property `rclj.rcl.layouts` forces a different `major.minor` layout set.
  - `RclInit`, `Rcutils`: `static final MethodHandle` per C function (C signature in a comment above each), exposed
    as static methods that keep the C return type; functions returning `rcl_ret_t` return a raw `int`, which callers
    check with `RclRet.check(ret, "rcl_fn_name")` (builds an `RclException` and resets the rcutils error state).
  - `RclLayouts`: per-`rcl` `major.minor` record of `StructLayout`s (currently only `10.4`, ROS 2 Lyrical). Structs
    are treated as opaque wherever possible; only those passed/returned by value or whose fields are read are laid out.
- **Layout verification**: `src/test/c/layout.c` prints `sizeof`/`alignof`/`offsetof` from the real headers;
  `RclLayoutsTest` checks size and alignment of every struct returned by `RclLayouts.structs()` against the stored
  `layout-rcl-<major.minor>.txt`, and that the native linker accepts each struct by value. Member offsets are checked
  only for members with a matching `FIELD(...)` line in `layout.c` (currently just `rcl_context_t`); a member whose
  name doesn't match the C name is silently skipped. Struct and member layout names must be the C names.
  To add a struct: add a record component, build it in every `rcl_X_Y()` factory, include it in `structs()`, add
  `TYPE`/`FIELD` lines to `layout.c`, run `pixi run layout --write`, and commit the resource. To support a new `rcl`
  version: add an `rcl_X_Y()` factory, register it in `TABLE`, and commit its measured resource file.

`NOTE.txt` records the design rationale (hand-written FFM over jextract; keep structs opaque; pin layouts in tests).
