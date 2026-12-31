package com.github.jinahya.rclj;

import com.github.jinahya.rclj.internal.RclLayouts;
import com.github.jinahya.rclj.internal.RclNative;
import com.github.jinahya.rclj.internal.Rosidl;
import org.jspecify.annotations.Nullable;

import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * A ROS 2 message type, such as {@code std_msgs/msg/String}, described by its
 * {@code rosidl_typesupport_introspection_c} type support, so that no generated Java code is needed.
 * <p>
 * The package's type support libraries ({@code <pkg>__rosidl_typesupport_c} and
 * {@code <pkg>__rosidl_typesupport_introspection_c}) must be in the ROS 2 install, or in a workspace on
 * {@code AMENT_PREFIX_PATH}.
 * <p>
 * Instances are cached, immutable and safe for use by multiple threads.
 */
public final class MessageType {

    /**
     * The kind of value of a field ({@code rosidl_typesupport_introspection_c__ROS_TYPE_*}), with the Java type
     * {@link Message#get(String)} returns for it.
     */
    public enum Kind {
        /**
         * {@code float32}, as {@link Float}.
         */
        FLOAT(1, 4),
        /**
         * {@code float64}, as {@link Double}.
         */
        DOUBLE(2, 8),
        /**
         * {@code long double}, whose size depends on the platform; not supported.
         */
        LONG_DOUBLE(3, 0),
        /**
         * {@code char}, as {@link Byte}.
         */
        CHAR(4, 1),
        /**
         * {@code wchar}, as {@link Character}.
         */
        WCHAR(5, 2),
        /**
         * {@code bool}, as {@link Boolean}.
         */
        BOOLEAN(6, 1),
        /**
         * {@code byte} ({@code octet}), as {@link Byte}.
         */
        OCTET(7, 1),
        /**
         * {@code uint8}, as {@link Short}.
         */
        UINT8(8, 1),
        /**
         * {@code int8}, as {@link Byte}.
         */
        INT8(9, 1),
        /**
         * {@code uint16}, as {@link Integer}.
         */
        UINT16(10, 2),
        /**
         * {@code int16}, as {@link Short}.
         */
        INT16(11, 2),
        /**
         * {@code uint32}, as {@link Long}.
         */
        UINT32(12, 4),
        /**
         * {@code int32}, as {@link Integer}.
         */
        INT32(13, 4),
        /**
         * {@code uint64}, as {@link Long} holding the unsigned bits.
         */
        UINT64(14, 8),
        /**
         * {@code int64}, as {@link Long}.
         */
        INT64(15, 8),
        /**
         * {@code string}, as {@link String} (UTF-8 on the wire).
         */
        STRING(16, 24),
        /**
         * {@code wstring}, as {@link String} (UTF-16 on the wire).
         */
        WSTRING(17, 24),
        /**
         * A nested message, as a {@link Message} view.
         */
        MESSAGE(18, 0);

        Kind(final int id, final long size) {
            this.id = id;
            this.size = size;
        }

        static Kind of(final int id) {
            for (final Kind kind : values()) {
                if (kind.id == id) {
                    return kind;
                }
            }
            throw new IllegalStateException("unknown rosidl type id: " + id);
        }

        final int id;

        // the size of one value; for MESSAGE, see Field.messageType()
        final long size;
    }

    /**
     * How many values a field holds.
     */
    public enum Cardinality {
        /**
         * One value, such as {@code int32 x}.
         */
        SINGLE,
        /**
         * A fixed-size array, such as {@code int32[3] x}.
         */
        ARRAY,
        /**
         * A sequence with a maximum size, such as {@code int32[<=3] x}.
         */
        BOUNDED_SEQUENCE,
        /**
         * A sequence, such as {@code int32[] x}.
         */
        SEQUENCE
    }

    /**
     * A field of a message type.
     *
     * @param name           the field name.
     * @param kind           the kind of its values.
     * @param cardinality    how many values it holds.
     * @param capacity       the size of an {@link Cardinality#ARRAY ARRAY}, or the maximum size of a
     *                       {@link Cardinality#BOUNDED_SEQUENCE BOUNDED_SEQUENCE}; {@code 0} otherwise.
     * @param stringCapacity the maximum length of each {@code string} or {@code wstring} value; {@code 0} if
     *                       unbounded.
     * @param messageType    the type of a {@link Kind#MESSAGE MESSAGE} field; {@code null} otherwise.
     */
    public record Field(String name, Kind kind, Cardinality cardinality, long capacity, long stringCapacity,
                        @Nullable MessageType messageType) {

        /**
         * Creates a new instance.
         *
         * @param name           the field name.
         * @param kind           the kind of its values.
         * @param cardinality    how many values it holds.
         * @param capacity       the array size, or maximum sequence size; {@code 0} otherwise.
         * @param stringCapacity the maximum string length; {@code 0} if unbounded.
         * @param messageType    the type of a {@link Kind#MESSAGE MESSAGE} field; {@code null} otherwise.
         */
        public Field {
            Objects.requireNonNull(name, "name is null");
            Objects.requireNonNull(kind, "kind is null");
            Objects.requireNonNull(cardinality, "cardinality is null");
            if ((kind == Kind.MESSAGE) != (messageType != null)) {
                throw new IllegalArgumentException("messageType must be given for, and only for, MESSAGE fields");
            }
        }

        /**
         * Tells whether this field holds more than one value.
         *
         * @return {@code true} if this field is an array or a sequence; {@code false} otherwise.
         */
        public boolean isCollection() {
            return cardinality != Cardinality.SINGLE;
        }
    }

    // rosidl_typesupport_introspection_c__MessageMember, read once
    record Member(Field field, long offset, MemorySegment sizeFunction, MemorySegment getFunction,
                  MemorySegment resizeFunction) {

        long elementSize() {
            final MessageType type = field.messageType();
            return type == null ? field.kind().size : type.size;
        }
    }

    private static final Map<String, MessageType> CACHE = new ConcurrentHashMap<>();

    /**
     * Returns a message type.
     *
     * @param name the type name, {@code <package>/msg/<Name>} or {@code <package>/<Name>}, such as
     *             {@code std_msgs/msg/String}.
     * @return the message type.
     * @throws IllegalArgumentException if {@code name} is malformed.
     * @throws IllegalStateException    if the ROS 2 libraries are not available, or the type support of the type is not
     *                                  found.
     */
    public static MessageType of(final String name) {
        Objects.requireNonNull(name, "name is null");
        final String[] parts = name.split("/", -1);
        final String normalized = switch (parts.length) {
            case 2 -> parts[0] + "/msg/" + parts[1];
            case 3 -> name;
            default -> throw new IllegalArgumentException("not <package>/msg/<Name>: " + name);
        };
        final String[] p = normalized.split("/");
        for (final String part : p) {
            if (!part.matches("[A-Za-z][A-Za-z0-9_]*")) {
                throw new IllegalArgumentException("not <package>/msg/<Name>: " + name);
            }
        }
        RclNative.require();
        final MessageType cached = CACHE.get(normalized);
        if (cached != null) {
            return cached;
        }
        final MemorySegment typeSupport = Rosidl.getMessageTypeSupport(
                "rosidl_typesupport_introspection_c", p[0], p[1], p[2]);
        return of(typeSupport);
    }

    // from an introspection rosidl_message_type_support_t *
    static MessageType of(final MemorySegment introspectionTypeSupport) {
        final RclLayouts layouts = RclNative.layouts();
        final MemorySegment ts = introspectionTypeSupport.reinterpret(layouts.messageTypeSupport().byteSize());
        final MemorySegment members = ts.get(ADDRESS, offset(layouts.messageTypeSupport(), "data"))
                .reinterpret(layouts.messageMembers().byteSize());
        final StructLayout mm = layouts.messageMembers();
        final String namespace = cString(members.get(ADDRESS, offset(mm, "message_namespace_")));
        final String simple = cString(members.get(ADDRESS, offset(mm, "message_name_")));
        final String name = namespace.replace("__", "/") + "/" + simple;
        return CACHE.computeIfAbsent(name, n -> new MessageType(n, members));
    }

    private static long offset(final StructLayout layout, final String name) {
        return layout.byteOffset(PathElement.groupElement(name));
    }

    private static String cString(final MemorySegment pointer) {
        return pointer.reinterpret(Long.MAX_VALUE).getString(0L);
    }

    private MessageType(final String name, final MemorySegment members) {
        super();
        this.name = name;
        this.members = members;
        final StructLayout mm = RclNative.layouts().messageMembers();
        size = members.get(RclLayouts.SIZE_T, offset(mm, "size_of_"));
        initFunction = members.get(ADDRESS, offset(mm, "init_function"));
        finiFunction = members.get(ADDRESS, offset(mm, "fini_function"));
    }

    @Override
    public String toString() {
        return name;
    }

    /**
     * Returns the name of this type, such as {@code std_msgs/msg/String}.
     *
     * @return the name.
     */
    public String name() {
        return name;
    }

    /**
     * Returns the fields of this type, in declaration order.
     *
     * @return an unmodifiable list of the fields.
     */
    public List<Field> fields() {
        return memberMap().values().stream().map(Member::field).toList();
    }

    /**
     * Returns a field of this type.
     *
     * @param name the field name.
     * @return the field, or empty if this type has no such field.
     */
    public Optional<Field> field(final String name) {
        Objects.requireNonNull(name, "name is null");
        return Optional.ofNullable(memberMap().get(name)).map(Member::field);
    }

    /**
     * Creates a message of this type with its default values.
     *
     * @return a new message, which must be {@linkplain Message#close() closed}.
     */
    public Message newMessage() {
        return Message.create(this);
    }

    Member member(final String field) {
        final Member member = memberMap().get(Objects.requireNonNull(field, "field is null"));
        if (member == null) {
            throw new IllegalArgumentException(name + " has no field " + field + "; fields: " +
                                               memberMap().keySet());
        }
        return member;
    }

    // read lazily, outside CACHE.computeIfAbsent, since nested types are looked up in CACHE too
    private Map<String, Member> memberMap() {
        Map<String, Member> map = memberMap;
        if (map == null) {
            synchronized (this) {
                map = memberMap;
                if (map == null) {
                    memberMap = map = readMembers();
                }
            }
        }
        return map;
    }

    private Map<String, Member> readMembers() {
        final RclLayouts layouts = RclNative.layouts();
        final StructLayout mm = layouts.messageMembers();
        final StructLayout m = layouts.messageMember();
        final int count = members.get(JAVA_INT, offset(mm, "member_count_"));
        final MemorySegment array = members.get(ADDRESS, offset(mm, "members_"))
                .reinterpret(m.byteSize() * count);
        final Map<String, Member> map = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            final MemorySegment member = array.asSlice(m.byteSize() * i, m.byteSize());
            final String fieldName = cString(member.get(ADDRESS, offset(m, "name_")));
            final Kind kind = Kind.of(Byte.toUnsignedInt(member.get(JAVA_BYTE, offset(m, "type_id_"))));
            final boolean isArray = member.get(RclLayouts.BOOL, offset(m, "is_array_"));
            final long arraySize = member.get(RclLayouts.SIZE_T, offset(m, "array_size_"));
            final boolean isUpperBound = member.get(RclLayouts.BOOL, offset(m, "is_upper_bound_"));
            final Cardinality cardinality;
            if (!isArray) {
                cardinality = Cardinality.SINGLE;
            } else if (isUpperBound) {
                cardinality = Cardinality.BOUNDED_SEQUENCE;
            } else if (arraySize > 0L) {
                cardinality = Cardinality.ARRAY;
            } else {
                cardinality = Cardinality.SEQUENCE;
            }
            final MessageType nested = kind == Kind.MESSAGE
                    ? of(member.get(ADDRESS, offset(m, "members_")))
                    : null;
            final Field field = new Field(fieldName, kind, cardinality, isArray ? arraySize : 0L,
                                          member.get(RclLayouts.SIZE_T, offset(m, "string_upper_bound_")), nested);
            map.put(fieldName, new Member(
                    field,
                    Integer.toUnsignedLong(member.get(JAVA_INT, offset(m, "offset_"))),
                    member.get(ADDRESS, offset(m, "size_function")),
                    member.get(ADDRESS, offset(m, "get_function")),
                    member.get(ADDRESS, offset(m, "resize_function"))));
        }
        return Collections.unmodifiableMap(map);
    }

    // the rosidl_typesupport_c type support, for rcl_publisher_init and rcl_subscription_init
    MemorySegment typeSupport() {
        MemorySegment ts = typeSupport;
        if (ts == null) {
            final String[] p = name.split("/");
            typeSupport = ts = Rosidl.getMessageTypeSupport("rosidl_typesupport_c", p[0], p[1], p[2]);
        }
        return ts;
    }

    List<String> fieldNames() {
        return new ArrayList<>(memberMap().keySet());
    }

    private final String name;

    private final MemorySegment members;

    final long size;

    final MemorySegment initFunction;

    final MemorySegment finiFunction;

    private volatile @Nullable Map<String, Member> memberMap;

    private volatile @Nullable MemorySegment typeSupport;
}
