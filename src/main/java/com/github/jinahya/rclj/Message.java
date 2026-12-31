package com.github.jinahya.rclj;

import com.github.jinahya.rclj.MessageType.Cardinality;
import com.github.jinahya.rclj.MessageType.Field;
import com.github.jinahya.rclj.MessageType.Kind;
import com.github.jinahya.rclj.MessageType.Member;
import com.github.jinahya.rclj.internal.RclLayouts;
import com.github.jinahya.rclj.internal.Rosidl;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import java.lang.ref.Reference;
import java.lang.reflect.Array;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static java.lang.foreign.ValueLayout.ADDRESS_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_CHAR_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_LONG_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_SHORT_UNALIGNED;

/**
 * A ROS 2 message in native memory, laid out as the C struct of its {@link MessageType}, whose fields are read and
 * written by name.
 * {@snippet :
 * try (var message = MessageType.of("std_msgs/msg/String").newMessage()) {
 *     message.set("data", "hello");
 *     publisher.publish(message);
 * }
 *} Values map to Java as {@link MessageType.Kind} says; collections are read as unmodifiable {@link List}s and written
 * from {@link List}s or Java arrays. Nested messages are read as views that share the memory of the message that holds
 * them: they are not closed on their own, and become unusable when that message is closed. Views read from a sequence
 * of messages also become unusable ("stale") once any sequence of messages in the same message is resized or set, or a
 * subscription takes into the message, since that may move them.
 * <p>
 * A message that is not closed is freed when it becomes unreachable, but do not rely on that. Instances are not safe
 * for use by multiple threads.
 */
public final class Message
        implements AutoCloseable {

    // the native memory of a top-level message
    private static final class Root
            implements Runnable {

        private Root(final MessageType type) {
            this.type = type;
        }

        @Override
        public void run() {
            if (released) {
                return;
            }
            released = true;
            try {
                if (initialized) {
                    Rosidl.callFini(type.finiFunction, Objects.requireNonNull(segment));
                }
            } finally {
                arena.close();
            }
        }

        void check() {
            if (released) {
                throw new IllegalStateException("message is closed");
            }
        }

        private final MessageType type;

        private final Arena arena = Arena.ofShared();

        private @Nullable MemorySegment segment;

        private boolean initialized;

        private volatile boolean released;

        // bumped whenever sequence storage may move (resize, take); views inside sequences check it
        private long generation;
    }

    static Message create(final MessageType type) {
        final Root root = new Root(type);
        try {
            root.segment = root.arena.allocate(type.size, 16L);
            Rosidl.callInit(type.initFunction, root.segment, Rosidl.MSG_INIT_ALL);
            root.initialized = true;
        } catch (final RuntimeException | Error e) {
            root.run();
            throw e;
        }
        return new Message(type, root.segment, root, null, STABLE);
    }

    // the generation of a message whose memory never moves: a top-level message, or a view outside any sequence
    private static final long STABLE = -1L;

    private Message(final MessageType type, final MemorySegment segment, final Root root,
                    final @Nullable Message owner, final long generation) {
        super();
        this.type = type;
        this.segment = segment;
        this.root = root;
        this.owner = owner;
        this.generation = generation;
        cleanable = owner == null ? NativeState.CLEANER.register(this, root) : null;
    }

    /**
     * Frees this message ({@code fini_function}); calling it again has no effect. A nested view can not be closed.
     *
     * @throws UnsupportedOperationException if this is a nested view.
     */
    @Override
    public void close() {
        if (cleanable == null) {
            throw new UnsupportedOperationException("a nested message is freed with the message that holds it");
        }
        cleanable.clean();
    }

    /**
     * Returns the type of this message.
     *
     * @return the type.
     */
    public MessageType type() {
        return type;
    }

    // throws if this message is closed, or is a view into sequence storage that has since been resized or refilled
    private void check() {
        root.check();
        if (generation != STABLE && generation != root.generation) {
            throw new IllegalStateException(
                    "stale view: the sequence holding this " + type + " was resized or refilled since it was read");
        }
    }

    // sequence storage may have moved; views into sequences become stale
    void invalidateViews() {
        root.generation++;
    }

    /**
     * Returns the address of this message, for {@code rcl_publish} and {@code rcl_take}; keep this message reachable
     * ({@link Reference#reachabilityFence(Object)}) until the native call returns.
     *
     * @return the address.
     * @throws IllegalStateException if this message is closed.
     */
    MemorySegment segment() {
        check();
        return segment;
    }

    // ------------------------------------------------------------------------------------------------------- get

    /**
     * Returns the value of a field: a boxed primitive, a {@link String}, a {@link Message} view, or an unmodifiable
     * {@link List} of those, as {@link MessageType.Kind} says.
     *
     * @param field the field name.
     * @return the value.
     * @throws IllegalArgumentException      if this type has no such field.
     * @throws UnsupportedOperationException if the field is a {@code long double}.
     * @throws IllegalStateException         if this message is closed.
     */
    public Object get(final String field) {
        try {
            check();
            final Member member = supported(type.member(field));
            if (!member.field().isCollection()) {
                return read(member.field(), segment.asSlice(member.offset(), member.elementSize()), generation);
            }
            final MemorySegment collection = segment.asSlice(member.offset());
            final long size = Rosidl.callSize(member.sizeFunction(), collection);
            final List<Object> values = new ArrayList<>((int) size);
            for (long i = 0L; i < size; i++) {
                values.add(read(member.field(), element(member, collection, i), root.generation));
            }
            return Collections.unmodifiableList(values);
        } finally {
            Reference.reachabilityFence(this);
        }
    }

    private static Member supported(final Member member) {
        if (member.field().kind() == Kind.LONG_DOUBLE) {
            throw new UnsupportedOperationException("long double is not supported: " + member.field());
        }
        return member;
    }

    /**
     * Returns the value of a {@code string} or {@code wstring} field.
     *
     * @param field the field name.
     * @return the value.
     * @throws IllegalArgumentException if this type has no such field, or it is not a single string.
     * @throws IllegalStateException    if this message is closed.
     */
    public String getString(final String field) {
        if (get(field) instanceof String value) {
            return value;
        }
        throw new IllegalArgumentException(field + " is not a string: " + type.member(field).field());
    }

    /**
     * Returns the value of an integer field, widened to {@code long}.
     *
     * @param field the field name.
     * @return the value.
     * @throws IllegalArgumentException if this type has no such field, or it is not a single integer.
     * @throws IllegalStateException    if this message is closed.
     */
    public long getLong(final String field) {
        final Object value = get(field);
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long) {
            return ((Number) value).longValue();
        }
        throw new IllegalArgumentException(field + " is not an integer: " + type.member(field).field());
    }

    /**
     * Returns the value of a {@code float32} or {@code float64} field.
     *
     * @param field the field name.
     * @return the value.
     * @throws IllegalArgumentException if this type has no such field, or it is not a single float.
     * @throws IllegalStateException    if this message is closed.
     */
    public double getDouble(final String field) {
        final Object value = get(field);
        if (value instanceof Float f) {
            return f;
        }
        if (value instanceof Double d) {
            return d;
        }
        throw new IllegalArgumentException(field + " is not a float: " + type.member(field).field());
    }

    /**
     * Returns the value of a {@code bool} field.
     *
     * @param field the field name.
     * @return the value.
     * @throws IllegalArgumentException if this type has no such field, or it is not a single bool.
     * @throws IllegalStateException    if this message is closed.
     */
    public boolean getBoolean(final String field) {
        if (get(field) instanceof Boolean value) {
            return value;
        }
        throw new IllegalArgumentException(field + " is not a bool: " + type.member(field).field());
    }

    /**
     * Returns a view of a nested message field.
     *
     * @param field the field name.
     * @return the view, which shares this message's memory.
     * @throws IllegalArgumentException if this type has no such field, or it is not a single message.
     * @throws IllegalStateException    if this message is closed.
     */
    public Message getMessage(final String field) {
        if (get(field) instanceof Message value) {
            return value;
        }
        throw new IllegalArgumentException(field + " is not a message: " + type.member(field).field());
    }

    /**
     * Returns the values of a collection field.
     *
     * @param field the field name.
     * @return an unmodifiable list of the values.
     * @throws IllegalArgumentException if this type has no such field, or it is not an array or sequence.
     * @throws IllegalStateException    if this message is closed.
     */
    public List<?> getList(final String field) {
        if (get(field) instanceof List<?> value) {
            return value;
        }
        throw new IllegalArgumentException(field + " is not a collection: " + type.member(field).field());
    }

    /**
     * Returns the values of a collection of 8-bit values ({@code byte}, {@code char}, {@code int8} or {@code uint8}),
     * copied in one go.
     *
     * @param field the field name.
     * @return the values.
     * @throws IllegalArgumentException if this type has no such field, or it is not a collection of 8-bit values.
     * @throws IllegalStateException    if this message is closed.
     */
    public byte[] getBytes(final String field) {
        try {
            check();
            final Member member = bytesMember(field);
            final MemorySegment collection = segment.asSlice(member.offset());
            final long size = Rosidl.callSize(member.sizeFunction(), collection);
            if (size == 0L) {
                return new byte[0];
            }
            return Rosidl.callGet(member.getFunction(), collection, 0L).reinterpret(size).toArray(JAVA_BYTE);
        } finally {
            Reference.reachabilityFence(this);
        }
    }

    /**
     * Returns the number of values of a collection field.
     *
     * @param field the field name.
     * @return the number of values.
     * @throws IllegalArgumentException if this type has no such field, or it is not an array or sequence.
     * @throws IllegalStateException    if this message is closed.
     */
    public int size(final String field) {
        try {
            check();
            final Member member = collectionMember(field);
            return Math.toIntExact(Rosidl.callSize(member.sizeFunction(), segment.asSlice(member.offset())));
        } finally {
            Reference.reachabilityFence(this);
        }
    }

    // ------------------------------------------------------------------------------------------------------- set

    /**
     * Sets the value of a field.
     * <p>
     * A single value is given as a {@link Boolean}, a {@link Number} in the range of the field, a {@link Character} for
     * {@code wchar}, a {@link String}, or a {@link Message} of the field's type, which is copied. A collection is given
     * as a {@link List} or Java array of those; an array field takes exactly its size, a sequence is resized.
     *
     * @param field the field name.
     * @param value the value.
     * @return this message.
     * @throws IllegalArgumentException      if this type has no such field, or the value does not fit it.
     * @throws UnsupportedOperationException if the field is a {@code long double}.
     * @throws IllegalStateException         if this message is closed.
     */
    public Message set(final String field, final Object value) {
        Objects.requireNonNull(value, "value is null");
        try {
            check();
            final Member member = supported(type.member(field));
            if (!member.field().isCollection()) {
                write(member.field(), segment.asSlice(member.offset(), member.elementSize()), value);
                return this;
            }
            // a stable snapshot, since resizing frees the old storage, which value may be views into
            final List<Message> copies = new ArrayList<>();
            try {
                final List<Object> values = snapshot(field, asList(field, value), copies);
                final MemorySegment collection = segment.asSlice(member.offset());
                resizeTo(member, collection, values.size());
                for (int i = 0; i < values.size(); i++) {
                    write(member.field(), element(member, collection, i), values.get(i));
                }
            } finally {
                copies.forEach(Message::close);
            }
            return this;
        } finally {
            Reference.reachabilityFence(this);
            Reference.reachabilityFence(value);
        }
    }

    // copies the values, and every message among them that shares this message's memory
    // the copies it makes are added to copies, for the caller to close
    private List<Object> snapshot(final String field, final List<?> values, final List<Message> copies) {
        final Object[] array = values.toArray();
        final List<Object> snapshot = new ArrayList<>(array.length);
        for (final Object v : array) {
            Objects.requireNonNull(v, () -> field + " contains null");
            if (v instanceof Message m && m.root == root) {
                final Message copy = m.type.newMessage();
                copies.add(copy);
                snapshot.add(copy.copyFrom(m));
            } else {
                snapshot.add(v);
            }
        }
        return snapshot;
    }

    /**
     * Sets the values of a collection of 8-bit values ({@code byte}, {@code char}, {@code int8} or {@code uint8}),
     * copied in one go.
     *
     * @param field  the field name.
     * @param values the values; an array field takes exactly its size, a sequence is resized.
     * @return this message.
     * @throws IllegalArgumentException if this type has no such field, it is not a collection of 8-bit values, or the
     *                                  values do not fit it.
     * @throws IllegalStateException    if this message is closed.
     */
    public Message setBytes(final String field, final byte[] values) {
        Objects.requireNonNull(values, "values is null");
        try {
            check();
            final Member member = bytesMember(field);
            final MemorySegment collection = segment.asSlice(member.offset());
            final byte[] copy = values.clone();
            resizeTo(member, collection, copy.length);
            if (copy.length > 0) {
                MemorySegment.copy(copy, 0, Rosidl.callGet(member.getFunction(), collection, 0L)
                        .reinterpret(copy.length), JAVA_BYTE, 0L, copy.length);
            }
            return this;
        } finally {
            Reference.reachabilityFence(this);
        }
    }

    /**
     * Resizes a sequence field; new values are default-initialized. Use it, then {@link #getList(String)}, to fill a
     * sequence of nested messages in place.
     *
     * @param field the field name.
     * @param size  the new size.
     * @return this message.
     * @throws IllegalArgumentException if this type has no such field, it is not a sequence, or {@code size} exceeds
     *                                  its bound.
     * @throws IllegalStateException    if this message is closed.
     */
    public Message resize(final String field, final int size) {
        try {
            check();
            final Member member = collectionMember(field);
            if (member.field().cardinality() == Cardinality.ARRAY) {
                throw new IllegalArgumentException(field + " is an array, not a sequence");
            }
            resizeTo(member, segment.asSlice(member.offset()), size);
            return this;
        } finally {
            Reference.reachabilityFence(this);
        }
    }

    /**
     * Copies every field of another message of the same type into this one.
     *
     * @param other the message to copy.
     * @return this message.
     * @throws IllegalArgumentException if {@code other} is of another type.
     * @throws IllegalStateException    if either message is closed.
     */
    public Message copyFrom(final Message other) {
        Objects.requireNonNull(other, "other is null");
        if (other.type != type) {
            throw new IllegalArgumentException("can not copy a " + other.type + " into a " + type);
        }
        try {
            check();
            other.check();
            if (other == this) {
                return this;
            }
            for (final Field field : type.fields()) {
                if (field.kind() == Kind.LONG_DOUBLE) {
                    throw new UnsupportedOperationException("long double is not supported: " + field);
                }
                if (field.isCollection() && isBytes(field.kind())) {
                    setBytes(field.name(), other.getBytes(field.name()));
                } else {
                    set(field.name(), other.get(field.name()));
                }
            }
            return this;
        } finally {
            Reference.reachabilityFence(this);
            Reference.reachabilityFence(other);
        }
    }

    // -------------------------------------------------------------------------------------------------- toString

    @Override
    public String toString() {
        if (root.released) {
            return type + "{closed}";
        }
        if (generation != STABLE && generation != root.generation) {
            return type + "{stale}";
        }
        final StringBuilder builder = new StringBuilder(type.name()).append('{');
        boolean first = true;
        for (final Field field : type.fields()) {
            if (!first) {
                builder.append(", ");
            }
            first = false;
            builder.append(field.name()).append('=');
            if (field.kind() == Kind.LONG_DOUBLE) {
                builder.append('?');
            } else {
                builder.append(get(field.name()));
            }
        }
        return builder.append('}').toString();
    }

    // ---------------------------------------------------------------------------------------------------- helpers

    private Member collectionMember(final String field) {
        final Member member = type.member(field);
        if (!member.field().isCollection()) {
            throw new IllegalArgumentException(field + " is not an array or sequence: " + member.field());
        }
        return member;
    }

    private static boolean isBytes(final Kind kind) {
        return kind == Kind.OCTET || kind == Kind.CHAR || kind == Kind.INT8 || kind == Kind.UINT8;
    }

    private Member bytesMember(final String field) {
        final Member member = collectionMember(field);
        if (!isBytes(member.field().kind())) {
            throw new IllegalArgumentException(field + " is not a collection of 8-bit values: " + member.field());
        }
        return member;
    }

    private static MemorySegment element(final Member member, final MemorySegment collection, final long index) {
        return Rosidl.callGet(member.getFunction(), collection, index).reinterpret(member.elementSize());
    }

    private void resizeTo(final Member member, final MemorySegment collection, final long size) {
        final Field field = member.field();
        switch (field.cardinality()) {
            case ARRAY -> {
                if (size != field.capacity()) {
                    throw new IllegalArgumentException(
                            field.name() + " is an array of " + field.capacity() + ", not " + size);
                }
            }
            case BOUNDED_SEQUENCE, SEQUENCE -> {
                if (size < 0L) {
                    throw new IllegalArgumentException("negative size: " + size);
                }
                if (field.cardinality() == Cardinality.BOUNDED_SEQUENCE && size > field.capacity()) {
                    throw new IllegalArgumentException(
                            field.name() + " holds at most " + field.capacity() + ", not " + size);
                }
                if (field.kind() == Kind.MESSAGE) {
                    invalidateViews(); // resizing frees the old elements, even on failure
                }
                if (!Rosidl.callResize(member.resizeFunction(), collection, size)) {
                    throw new OutOfMemoryError("failed to resize " + field.name() + " to " + size);
                }
            }
            case SINGLE -> throw new AssertionError();
        }
    }

    private static List<?> asList(final String field, final Object value) {
        if (value instanceof List<?> list) {
            return list;
        }
        if (value.getClass().isArray()) {
            final int length = Array.getLength(value);
            final List<Object> list = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                list.add(Array.get(value, i));
            }
            return list;
        }
        throw new IllegalArgumentException(field + " takes a List or an array, not a " + value.getClass().getName());
    }

    private Object read(final Field field, final MemorySegment p, final long viewGeneration) {
        return switch (field.kind()) {
            case FLOAT -> p.get(JAVA_FLOAT_UNALIGNED, 0L);
            case DOUBLE -> p.get(JAVA_DOUBLE_UNALIGNED, 0L);
            case LONG_DOUBLE -> throw new UnsupportedOperationException("long double is not supported: " + field);
            case CHAR, OCTET, INT8 -> p.get(JAVA_BYTE, 0L);
            case WCHAR -> p.get(JAVA_CHAR_UNALIGNED, 0L);
            case BOOLEAN -> p.get(JAVA_BYTE, 0L) != 0;
            case UINT8 -> (short) Byte.toUnsignedInt(p.get(JAVA_BYTE, 0L));
            case UINT16 -> Short.toUnsignedInt(p.get(JAVA_SHORT_UNALIGNED, 0L));
            case INT16 -> p.get(JAVA_SHORT_UNALIGNED, 0L);
            case UINT32 -> Integer.toUnsignedLong(p.get(JAVA_INT_UNALIGNED, 0L));
            case INT32 -> p.get(JAVA_INT_UNALIGNED, 0L);
            case UINT64, INT64 -> p.get(JAVA_LONG_UNALIGNED, 0L);
            case STRING -> {
                final MemorySegment data = p.get(ADDRESS_UNALIGNED, 0L);
                final long size = p.get(JAVA_LONG_UNALIGNED, RclLayouts.SIZE_T.byteSize());
                yield data.equals(MemorySegment.NULL) || size == 0L
                        ? ""
                        : new String(data.reinterpret(size).toArray(JAVA_BYTE), StandardCharsets.UTF_8);
            }
            case WSTRING -> {
                final MemorySegment data = p.get(ADDRESS_UNALIGNED, 0L);
                final long size = p.get(JAVA_LONG_UNALIGNED, RclLayouts.SIZE_T.byteSize());
                yield data.equals(MemorySegment.NULL) || size == 0L
                        ? ""
                        : new String(data.reinterpret(size * Character.BYTES).toArray(JAVA_CHAR_UNALIGNED));
            }
            case MESSAGE -> new Message(Objects.requireNonNull(field.messageType()), p, root,
                                        owner == null ? this : owner, viewGeneration);
        };
    }

    private static long integer(final Field field, final Object value, final long min, final long max) {
        if (!(value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long)) {
            throw new IllegalArgumentException(field.name() + " takes an integer, not " + value);
        }
        final long v = ((Number) value).longValue();
        if (v < min || v > max) {
            throw new IllegalArgumentException(field.name() + " takes [" + min + ", " + max + "], not " + v);
        }
        return v;
    }

    private static Number floating(final Field field, final Object value) {
        if (value instanceof Number number) {
            return number;
        }
        throw new IllegalArgumentException(field.name() + " takes a number, not " + value);
    }

    private void write(final Field field, final MemorySegment p, final Object value) {
        switch (field.kind()) {
            case FLOAT -> p.set(JAVA_FLOAT_UNALIGNED, 0L, floating(field, value).floatValue());
            case DOUBLE -> p.set(JAVA_DOUBLE_UNALIGNED, 0L, floating(field, value).doubleValue());
            case LONG_DOUBLE -> throw new UnsupportedOperationException("long double is not supported: " + field);
            case CHAR, OCTET -> p.set(JAVA_BYTE, 0L, (byte) integer(field, value, Byte.MIN_VALUE, 0xFF));
            case INT8 -> p.set(JAVA_BYTE, 0L, (byte) integer(field, value, Byte.MIN_VALUE, Byte.MAX_VALUE));
            case UINT8 -> p.set(JAVA_BYTE, 0L, (byte) integer(field, value, 0L, 0xFF));
            case WCHAR -> p.set(JAVA_CHAR_UNALIGNED, 0L, value instanceof Character c
                    ? c
                    : (char) integer(field, value, 0L, 0xFFFF));
            case BOOLEAN -> {
                if (!(value instanceof Boolean b)) {
                    throw new IllegalArgumentException(field.name() + " takes a Boolean, not " + value);
                }
                p.set(JAVA_BYTE, 0L, (byte) (b ? 1 : 0));
            }
            case UINT16 -> p.set(JAVA_SHORT_UNALIGNED, 0L, (short) integer(field, value, 0L, 0xFFFF));
            case INT16 -> p.set(JAVA_SHORT_UNALIGNED, 0L, (short) integer(field, value, Short.MIN_VALUE,
                                                                          Short.MAX_VALUE));
            case UINT32 -> p.set(JAVA_INT_UNALIGNED, 0L, (int) integer(field, value, 0L, 0xFFFFFFFFL));
            case INT32 -> p.set(JAVA_INT_UNALIGNED, 0L, (int) integer(field, value, Integer.MIN_VALUE,
                                                                      Integer.MAX_VALUE));
            case UINT64, INT64 -> p.set(JAVA_LONG_UNALIGNED, 0L, integer(field, value, Long.MIN_VALUE,
                                                                         Long.MAX_VALUE));
            case STRING -> {
                if (!(value instanceof String s)) {
                    throw new IllegalArgumentException(field.name() + " takes a String, not " + value);
                }
                final byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
                if (field.stringCapacity() > 0L && bytes.length > field.stringCapacity()) {
                    throw new IllegalArgumentException(
                            field.name() + " holds at most " + field.stringCapacity() + " bytes, not " +
                            bytes.length);
                }
                try (Arena arena = Arena.ofConfined()) {
                    final MemorySegment data = arena.allocate(Math.max(1, bytes.length));
                    MemorySegment.copy(bytes, 0, data, JAVA_BYTE, 0L, bytes.length);
                    if (!Rosidl.stringAssignn(p, data, bytes.length)) {
                        throw new OutOfMemoryError("failed to assign " + field.name());
                    }
                }
            }
            case WSTRING -> {
                if (!(value instanceof String s)) {
                    throw new IllegalArgumentException(field.name() + " takes a String, not " + value);
                }
                if (field.stringCapacity() > 0L && s.length() > field.stringCapacity()) {
                    throw new IllegalArgumentException(
                            field.name() + " holds at most " + field.stringCapacity() + " chars, not " + s.length());
                }
                try (Arena arena = Arena.ofConfined()) {
                    final MemorySegment data = arena.allocate(JAVA_CHAR_UNALIGNED, Math.max(1, s.length()));
                    MemorySegment.copy(s.toCharArray(), 0, data, JAVA_CHAR_UNALIGNED, 0L, s.length());
                    if (!Rosidl.u16StringAssignn(p, data, s.length())) {
                        throw new OutOfMemoryError("failed to assign " + field.name());
                    }
                }
            }
            case MESSAGE -> {
                if (!(value instanceof Message m)) {
                    throw new IllegalArgumentException(field.name() + " takes a Message, not " + value);
                }
                // internal and short-lived; its own memory does not move while it is filled
                final Message target = new Message(Objects.requireNonNull(field.messageType()), p, root,
                                                   owner == null ? this : owner, STABLE);
                if (m.root == root) { // copying from this message's own memory: snapshot it first
                    try (Message copy = m.type.newMessage().copyFrom(m)) {
                        target.copyFrom(copy);
                    }
                } else {
                    target.copyFrom(m);
                }
            }
        }
    }

    private final MessageType type;

    private final MemorySegment segment;

    private final Root root;

    // the top-level message a view is in, kept reachable while the view is; null for a top-level message
    private final @Nullable Message owner;

    // STABLE, or the root generation this view was read at
    private final long generation;

    private final Cleaner.@Nullable Cleanable cleanable;
}
