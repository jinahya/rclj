package com.github.jinahya.rclj;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nodes, publishers, subscriptions and timers, and how closing cascades.
 */
class NodeTest {

    @BeforeAll
    static void requireRcl() {
        Ros.require();
    }

    private Context context;

    @BeforeEach
    void init() {
        context = Context.init();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void node_names() {
        try (Node node = Node.create(context, "talker", "/demo")) {
            assertTrue(node.isValid());
            assertSame(context, node.context());
            assertEquals("talker", node.name());
            assertEquals("/demo", node.namespace());
            assertEquals("/demo/talker", node.fullyQualifiedName());
        }
        try (Node node = Node.create(context, "listener")) {
            assertEquals("/", node.namespace());
            assertEquals("/listener", node.fullyQualifiedName());
        }
    }

    @Test
    void node_invalidName() {
        final RclException e = assertThrows(RclException.class, () -> Node.create(context, "not a name"));
        assertEquals("rcl_node_init", e.getFunction());
        assertEquals(201, e.getCode(), "RCL_RET_NODE_INVALID_NAME");
    }

    @Test
    void node_close() {
        final Node node = Node.create(context, "n");
        node.close();
        assertFalse(node.isValid());
        assertDoesNotThrow(node::close, "close again");
        assertThrows(IllegalStateException.class, node::name);
        assertTrue(node.toString().endsWith("{closed}"));
    }

    @Test
    void node_invalidAfterShutdown() {
        try (Node node = Node.create(context, "n")) {
            context.shutdown();
            assertFalse(node.isValid());
        }
    }

    @Test
    void publisher() {
        final MessageType type = MessageType.of("std_msgs/msg/String");
        try (Node node = Node.create(context, "n", "/ns");
             Publisher publisher = Publisher.create(node, type, "chatter", QoS.keepLast(7))) {
            assertEquals("/ns/chatter", publisher.topicName());
            assertSame(type, publisher.type());
            assertEquals(0L, publisher.subscriptionCount());
            final QoS qos = publisher.actualQos();
            assertEquals(QoS.History.KEEP_LAST, qos.history());
            assertEquals(7L, qos.depth());
            assertEquals(QoS.Reliability.RELIABLE, qos.reliability());
            try (Message message = MessageType.of("std_msgs/msg/Bool").newMessage()) {
                assertThrows(IllegalArgumentException.class, () -> publisher.publish(message));
            }
            try (Message message = type.newMessage()) {
                assertDoesNotThrow(() -> publisher.publish(message.set("data", "nobody listens")));
            }
        }
    }

    @Test
    void publisher_invalidTopic() {
        try (Node node = Node.create(context, "n")) {
            final RclException e = assertThrows(
                    RclException.class, () -> Publisher.create(node, MessageType.of("std_msgs/msg/String"), "a b"));
            assertEquals("rcl_publisher_init", e.getFunction());
        }
    }

    @Test
    void subscription() {
        try (Node node = Node.create(context, "n");
             Subscription subscription = Subscription.create(
                     node, MessageType.of("std_msgs/msg/String"), "/chatter", QoS.SENSOR_DATA)) {
            assertEquals("/chatter", subscription.topicName());
            assertEquals(QoS.Reliability.BEST_EFFORT, subscription.actualQos().reliability());
            assertTrue(subscription.take().isEmpty());
        }
    }

    @Test
    void closingNode_closesItsEntities() {
        final MessageType type = MessageType.of("std_msgs/msg/String");
        final Node node = Node.create(context, "n");
        final Publisher publisher = Publisher.create(node, type, "a");
        final Subscription subscription = Subscription.create(node, type, "b");
        node.close();
        assertThrows(IllegalStateException.class, publisher::topicName);
        assertThrows(IllegalStateException.class, subscription::take);
        assertDoesNotThrow(publisher::close);
        assertThrows(IllegalStateException.class, () -> Publisher.create(node, type, "c"));
    }

    @Test
    void closingContext_closesEverything() {
        final Context other = Context.init();
        final Node node = Node.create(other, "n");
        final Publisher publisher = Publisher.create(node, MessageType.of("std_msgs/msg/String"), "a");
        final Timer timer = Timer.create(other, Duration.ofSeconds(1));
        final WaitSet waitSet = WaitSet.create(other);
        other.close();
        assertFalse(node.isValid());
        assertThrows(IllegalStateException.class, publisher::topicName);
        assertThrows(IllegalStateException.class, timer::period);
        assertThrows(IllegalStateException.class, () -> waitSet.wait(java.util.List.of(), java.util.List.of(),
                                                                     Duration.ZERO));
        assertThrows(IllegalStateException.class, () -> Node.create(other, "m"));
    }

    @Test
    void timer() throws InterruptedException {
        try (Timer timer = Timer.create(context, Duration.ofMillis(20))) {
            assertEquals(Duration.ofMillis(20), timer.period());
            assertFalse(timer.isCanceled());
            Thread.sleep(40L);
            assertTrue(timer.isReady());
            assertTrue(timer.call());
            assertFalse(timer.isReady(), "the next period has started");
            timer.cancel();
            assertTrue(timer.isCanceled());
            assertFalse(timer.call());
            timer.reset();
            assertFalse(timer.isCanceled());
        }
        assertThrows(IllegalArgumentException.class, () -> Timer.create(context, Duration.ZERO));
    }
}
