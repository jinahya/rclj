package com.github.jinahya.rclj;

import com.github.jinahya.rclj.MessageType.Cardinality;
import com.github.jinahya.rclj.MessageType.Field;
import com.github.jinahya.rclj.MessageType.Kind;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reads and writes messages through introspection; needs the {@code std_msgs} (and other) packages of the pixi
 * environment.
 */
class MessageTest {

    @BeforeAll
    static void requireRcl() {
        Ros.require();
    }

    @Test
    void of_isCachedAndNormalized() {
        assertSame(MessageType.of("std_msgs/msg/String"), MessageType.of("std_msgs/String"));
        assertEquals("std_msgs/msg/String", MessageType.of("std_msgs/String").name());
    }

    @Test
    void of_malformed() {
        assertThrows(IllegalArgumentException.class, () -> MessageType.of("String"));
        assertThrows(IllegalArgumentException.class, () -> MessageType.of("std_msgs/msg/String/x"));
        assertThrows(IllegalArgumentException.class, () -> MessageType.of("std_msgs/msg/Str ing"));
    }

    @Test
    void of_unknownPackage() {
        assertThrows(IllegalStateException.class, () -> MessageType.of("no_such_msgs/msg/Nothing"));
    }

    @Test
    void string() {
        try (Message message = MessageType.of("std_msgs/msg/String").newMessage()) {
            assertEquals("", message.getString("data"));
            message.set("data", "héllo, 世界");
            assertEquals("héllo, 世界", message.getString("data"));
            message.set("data", "");
            assertEquals("", message.get("data"));
            assertEquals("std_msgs/msg/String{data=}", message.toString());
            assertThrows(IllegalArgumentException.class, () -> message.set("data", 1));
            assertThrows(IllegalArgumentException.class, () -> message.get("nothing"));
        }
    }

    @Test
    void primitives() {
        try (Message b = MessageType.of("std_msgs/msg/Bool").newMessage();
             Message f = MessageType.of("std_msgs/msg/Float32").newMessage();
             Message d = MessageType.of("std_msgs/msg/Float64").newMessage();
             Message i8 = MessageType.of("std_msgs/msg/Int8").newMessage();
             Message u8 = MessageType.of("std_msgs/msg/UInt8").newMessage();
             Message u16 = MessageType.of("std_msgs/msg/UInt16").newMessage();
             Message i32 = MessageType.of("std_msgs/msg/Int32").newMessage();
             Message u32 = MessageType.of("std_msgs/msg/UInt32").newMessage();
             Message u64 = MessageType.of("std_msgs/msg/UInt64").newMessage();
             Message c = MessageType.of("std_msgs/msg/Char").newMessage()) {
            assertFalse(b.getBoolean("data"));
            assertTrue(b.set("data", true).getBoolean("data"));
            assertEquals(1.5f, f.set("data", 1.5f).get("data"));
            assertEquals(Math.PI, d.set("data", Math.PI).getDouble("data"));
            assertEquals((byte) -128, i8.set("data", -128).get("data"));
            assertThrows(IllegalArgumentException.class, () -> i8.set("data", 128));
            assertEquals((short) 255, u8.set("data", 255).get("data"));
            assertThrows(IllegalArgumentException.class, () -> u8.set("data", -1));
            assertEquals(65535, u16.set("data", 65535).get("data"));
            assertEquals(Integer.MIN_VALUE, i32.set("data", Integer.MIN_VALUE).getLong("data"));
            assertThrows(IllegalArgumentException.class, () -> i32.set("data", 1L << 40));
            assertThrows(IllegalArgumentException.class, () -> i32.set("data", 1.0));
            assertEquals(0xFFFFFFFFL, u32.set("data", 0xFFFFFFFFL).get("data"));
            assertEquals(-1L, u64.set("data", -1L).getLong("data"), "the unsigned bits");
            // .msg char is an alias of uint8
            assertEquals(MessageType.Kind.UINT8, c.type().field("data").orElseThrow().kind());
            assertEquals((short) 'x', c.set("data", (int) 'x').get("data"));
        }
    }

    @Test
    void nested() {
        final MessageType header = MessageType.of("std_msgs/msg/Header");
        final Field stamp = header.field("stamp").orElseThrow();
        assertEquals(Kind.MESSAGE, stamp.kind());
        assertEquals("builtin_interfaces/msg/Time", String.valueOf(stamp.messageType()));
        try (Message message = header.newMessage()) {
            final Message time = message.getMessage("stamp");
            time.set("sec", 42).set("nanosec", 7L);
            message.set("frame_id", "map");
            assertEquals(42L, message.getMessage("stamp").getLong("sec"));
            assertEquals("std_msgs/msg/Header{stamp=builtin_interfaces/msg/Time{sec=42, nanosec=7}, frame_id=map}",
                         message.toString());
            assertThrows(UnsupportedOperationException.class, time::close);
            try (Message copy = header.newMessage()) {
                copy.copyFrom(message);
                assertEquals(message.toString(), copy.toString());
                copy.getMessage("stamp").set("sec", 1);
                assertEquals(42L, message.getMessage("stamp").getLong("sec"), "a deep copy");
            }
            try (Message other = MessageType.of("builtin_interfaces/msg/Time").newMessage()) {
                message.set("stamp", other.set("sec", 9));
                assertEquals(9L, message.getMessage("stamp").getLong("sec"));
            }
        }
    }

    @Test
    void sequences() {
        final MessageType type = MessageType.of("std_msgs/msg/Int32MultiArray");
        assertEquals(Cardinality.SEQUENCE, type.field("data").orElseThrow().cardinality());
        try (Message message = type.newMessage()) {
            assertEquals(List.of(), message.get("data"));
            message.set("data", new int[]{1, 2, 3});
            assertEquals(List.of(1, 2, 3), message.getList("data"));
            assertEquals(3, message.size("data"));
            message.set("data", List.of(4));
            assertEquals(List.of(4), message.get("data"));
            // a sequence of nested messages, filled in place
            final Message layout = message.getMessage("layout");
            layout.resize("dim", 2);
            final List<?> dims = layout.getList("dim");
            ((Message) dims.get(0)).set("label", "rows").set("size", 2L).set("stride", 6L);
            ((Message) dims.get(1)).set("label", "cols").set("size", 3L).set("stride", 3L);
            assertEquals("cols", ((Message) message.getMessage("layout").getList("dim").get(1)).getString("label"));
            try (Message copy = type.newMessage()) {
                copy.copyFrom(message);
                assertEquals(message.toString(), copy.toString());
            }
        }
    }

    @Test
    void sequenceViews_becomeStaleWhenMoved() {
        try (Message message = MessageType.of("std_msgs/msg/Int32MultiArray").newMessage()) {
            final Message layout = message.getMessage("layout");
            layout.resize("dim", 2);
            final Message first = (Message) layout.getList("dim").get(0);
            first.set("label", "kept");
            layout.set("data_offset", 3L); // not a sequence of messages: views stay valid
            assertEquals("kept", first.getString("label"));
            message.set("data", new int[]{1, 2}); // not a sequence of messages either
            assertEquals("kept", first.getString("label"));
            layout.resize("dim", 0); // frees the element first points into
            assertThrows(IllegalStateException.class, () -> first.getString("label"));
            assertEquals("std_msgs/msg/MultiArrayDimension{stale}", first.toString());
            assertEquals(0L, layout.getLong("data_offset") - 3L, "views outside sequences stay valid");
        }
    }

    @Test
    void set_fromItsOwnSequence() {
        try (Message message = MessageType.of("std_msgs/msg/Int32MultiArray").newMessage()) {
            final Message layout = message.getMessage("layout");
            layout.resize("dim", 2);
            ((Message) layout.getList("dim").get(0)).set("label", "a");
            ((Message) layout.getList("dim").get(1)).set("label", "b");
            // the source views point into the storage that set replaces
            layout.set("dim", List.of(layout.getList("dim").get(1), layout.getList("dim").get(0),
                                      layout.getList("dim").get(1)));
            final List<?> dims = layout.getList("dim");
            assertEquals(List.of("b", "a", "b"),
                         dims.stream().map(d -> ((Message) d).getString("label")).toList());
        }
    }

    @Test
    void set_doesNotCloseTheGivenMessages() {
        final MessageType dimension = MessageType.of("std_msgs/msg/MultiArrayDimension");
        try (Message message = MessageType.of("std_msgs/msg/MultiArrayLayout").newMessage();
             Message d = dimension.newMessage()) {
            message.set("dim", List.of(d.set("label", "x")));
            assertEquals("x", d.getString("label"));
        }
    }

    @Test
    void bytes() {
        try (Message message = MessageType.of("std_msgs/msg/UInt8MultiArray").newMessage()) {
            message.setBytes("data", new byte[]{0, 1, (byte) 255});
            assertArrayEquals(new byte[]{0, 1, (byte) 255}, message.getBytes("data"));
            assertEquals(List.of((short) 0, (short) 1, (short) 255), message.get("data"));
            message.setBytes("data", new byte[0]);
            assertArrayEquals(new byte[0], message.getBytes("data"));
        }
        try (Message message = MessageType.of("std_msgs/msg/Int32MultiArray").newMessage()) {
            assertThrows(IllegalArgumentException.class, () -> message.getBytes("data"));
        }
    }

    @Test
    void fixedArray() {
        final MessageType type = MessageType.of("unique_identifier_msgs/msg/UUID");
        final Field uuid = type.field("uuid").orElseThrow();
        assertEquals(Cardinality.ARRAY, uuid.cardinality());
        assertEquals(16L, uuid.capacity());
        try (Message message = type.newMessage()) {
            assertArrayEquals(new byte[16], message.getBytes("uuid"));
            assertThrows(IllegalArgumentException.class, () -> message.setBytes("uuid", new byte[15]));
            assertThrows(IllegalArgumentException.class, () -> message.resize("uuid", 16));
            final byte[] bytes = new byte[16];
            bytes[15] = 1;
            assertArrayEquals(bytes, message.setBytes("uuid", bytes).getBytes("uuid"));
        }
    }

    @Test
    void bounds() {
        final MessageType descriptor = MessageType.of("rcl_interfaces/msg/ParameterDescriptor");
        final Field range = descriptor.field("integer_range").orElseThrow();
        assertEquals(Cardinality.BOUNDED_SEQUENCE, range.cardinality());
        assertEquals(1L, range.capacity());
        try (Message message = descriptor.newMessage()) {
            assertDoesNotThrow(() -> message.resize("integer_range", 1));
            assertThrows(IllegalArgumentException.class, () -> message.resize("integer_range", 2));
        }
        final MessageType fieldType = MessageType.of("type_description_interfaces/msg/FieldType");
        assertEquals(255L, fieldType.field("nested_type_name").orElseThrow().stringCapacity());
        try (Message message = fieldType.newMessage()) {
            assertDoesNotThrow(() -> message.set("nested_type_name", "x".repeat(255)));
            assertThrows(IllegalArgumentException.class, () -> message.set("nested_type_name", "x".repeat(256)));
        }
    }

    @Test
    void closed() {
        final Message message = MessageType.of("std_msgs/msg/Header").newMessage();
        final Message stamp = message.getMessage("stamp");
        message.close();
        assertDoesNotThrow(message::close, "close again");
        assertThrows(IllegalStateException.class, () -> message.get("frame_id"));
        assertThrows(IllegalStateException.class, () -> stamp.get("sec"));
        assertEquals("std_msgs/msg/Header{closed}", message.toString());
    }
}
