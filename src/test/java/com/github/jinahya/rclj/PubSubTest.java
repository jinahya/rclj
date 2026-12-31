package com.github.jinahya.rclj;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Messages going through the middleware, within one process; waits, executors and wake-ups.
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class PubSubTest {

    private static MessageType STRING;

    private static MessageType HEADER;

    @BeforeAll
    static void requireRcl() {
        Ros.require();
        STRING = MessageType.of("std_msgs/msg/String");
        HEADER = MessageType.of("std_msgs/msg/Header");
    }

    private Context context;

    private Node node;

    @BeforeEach
    void init() {
        context = Context.init();
        node = Node.create(context, "pubsub");
    }

    @AfterEach
    void close() {
        context.close();
    }

    // a unique topic per test, so that tests running in other processes do not interfere
    private static String topic() {
        return "/rclj_test_" + Long.toHexString(System.nanoTime());
    }

    private static void awaitMatch(final Publisher publisher) throws InterruptedException {
        final long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (publisher.subscriptionCount() == 0L) {
            assertTrue(System.nanoTime() < deadline, "no subscription matched");
            Thread.sleep(10L);
        }
    }

    @Test
    void waitSet_take() throws InterruptedException {
        final String topic = topic();
        try (Publisher publisher = Publisher.create(node, HEADER, topic);
             Subscription subscription = Subscription.create(node, HEADER, topic);
             WaitSet waitSet = WaitSet.create(context);
             Message sent = HEADER.newMessage()) {
            awaitMatch(publisher);
            assertEquals(1L, subscription.publisherCount());
            sent.set("frame_id", "base_link").getMessage("stamp").set("sec", 12).set("nanosec", 34L);
            publisher.publish(sent);
            final WaitSet.Ready ready = waitSet.wait(List.of(subscription), List.of(), Duration.ofSeconds(10));
            assertEquals(List.of(subscription), ready.subscriptions());
            try (Message received = subscription.take().orElseThrow()) {
                assertEquals(sent.toString(), received.toString());
            }
            assertTrue(subscription.take().isEmpty());
        }
    }

    @Test
    void waitSet_timeout() {
        try (Subscription subscription = Subscription.create(node, STRING, topic());
             WaitSet waitSet = WaitSet.create(context)) {
            final WaitSet.Ready ready = waitSet.wait(List.of(subscription), List.of(), Duration.ofMillis(50));
            assertTrue(ready.isEmpty());
        }
    }

    @Test
    void waitSet_timer() {
        try (Timer timer = Timer.create(context, Duration.ofMillis(10));
             WaitSet waitSet = WaitSet.create(context)) {
            final WaitSet.Ready ready = waitSet.wait(List.of(), List.of(timer), Duration.ofSeconds(5));
            assertEquals(List.of(timer), ready.timers());
        }
    }

    @Test
    void waitSet_wakeup() throws Exception {
        try (WaitSet waitSet = WaitSet.create(context)) {
            final CompletableFuture<WaitSet.Ready> waiting = CompletableFuture.supplyAsync(
                    () -> waitSet.wait(List.of(), List.of(), null));
            Thread.sleep(100L);
            assertFalse(waiting.isDone());
            waitSet.wakeup();
            assertTrue(waiting.get(5, TimeUnit.SECONDS).isEmpty());
        }
    }

    @Test
    void waitSet_otherContext() {
        try (Context other = Context.init();
             WaitSet waitSet = WaitSet.create(other);
             Subscription subscription = Subscription.create(node, STRING, topic())) {
            assertThrows(IllegalArgumentException.class,
                         () -> waitSet.wait(List.of(subscription), List.of(), Duration.ZERO));
        }
    }

    @Test
    void closingContext_wakesAWaitWithoutTimeout() throws Exception {
        final Subscription subscription = Subscription.create(node, STRING, topic());
        final WaitSet waitSet = WaitSet.create(context);
        final CompletableFuture<WaitSet.Ready> waiting = CompletableFuture.supplyAsync(
                () -> waitSet.wait(List.of(subscription), List.of(), null));
        Thread.sleep(100L);
        assertFalse(waiting.isDone());
        context.close(); // must not wait forever, nor free the subscription under rcl_wait
        assertTrue(waiting.get(5, TimeUnit.SECONDS).isEmpty());
        assertThrows(IllegalStateException.class, subscription::take);
    }

    @Test
    void closingContext_withAWaitQueuedBehindAnother() throws Exception {
        final WaitSet waitSet = WaitSet.create(context);
        final CompletableFuture<WaitSet.Ready> first = CompletableFuture.supplyAsync(
                () -> waitSet.wait(List.of(), List.of(), null));
        Thread.sleep(100L);
        final CompletableFuture<Object> second = CompletableFuture.supplyAsync(() -> {
            try {
                return waitSet.wait(List.of(), List.of(), null);
            } catch (final IllegalStateException e) {
                return e; // the wait set got closed
            }
        });
        Thread.sleep(100L);
        context.close(); // must not deadlock on the queued wait
        first.get(5, TimeUnit.SECONDS);
        second.get(5, TimeUnit.SECONDS);
    }

    @Test
    void waitSet_entityInTwoRunningWaits() throws Exception {
        try (Subscription subscription = Subscription.create(node, STRING, topic());
             WaitSet a = WaitSet.create(context);
             WaitSet b = WaitSet.create(context)) {
            final CompletableFuture<WaitSet.Ready> waiting = CompletableFuture.supplyAsync(
                    () -> a.wait(List.of(subscription), List.of(), null));
            Thread.sleep(100L);
            assertThrows(IllegalArgumentException.class,
                         () -> b.wait(List.of(subscription), List.of(), Duration.ZERO));
            a.wakeup();
            waiting.get(5, TimeUnit.SECONDS);
            assertTrue(b.wait(List.of(subscription), List.of(), Duration.ZERO).isEmpty(), "released after the wait");
        }
    }

    @Test
    void executor_callbackExceptionPropagatesEvenAfterStop() {
        try (Timer timer = Timer.create(context, Duration.ofMillis(1));
             Executor executor = Executor.create(context)) {
            executor.add(timer, () -> {
                executor.stop();
                throw new IllegalStateException("from the callback");
            });
            final IllegalStateException e = assertThrows(IllegalStateException.class, executor::spin);
            assertEquals("from the callback", e.getMessage());
        }
    }

    @Test
    void executor() throws InterruptedException {
        final String topic = topic();
        final List<String> received = new ArrayList<>();
        try (Publisher publisher = Publisher.create(node, STRING, topic);
             Subscription subscription = Subscription.create(node, STRING, topic);
             Timer timer = Timer.create(context, Duration.ofMillis(10));
             Message message = STRING.newMessage();
             Executor executor = Executor.create(context)) {
            awaitMatch(publisher);
            final int[] ticks = {0};
            executor.add(timer, () -> publisher.publish(message.set("data", "tick " + ticks[0]++)));
            executor.add(subscription, m -> {
                received.add(m.getString("data"));
                if (received.size() == 3) {
                    executor.stop();
                }
            });
            executor.spin();
        }
        assertEquals(List.of("tick 0", "tick 1", "tick 2"), received);
    }

    @Test
    void executor_spinEndsOnShutdown() throws Exception {
        try (Executor executor = Executor.create(context)) {
            final CompletableFuture<Void> spinning = CompletableFuture.runAsync(executor::spin);
            Thread.sleep(100L);
            assertFalse(spinning.isDone());
            context.shutdown();
            spinning.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void takeInto() throws InterruptedException {
        final String topic = topic();
        try (Publisher publisher = Publisher.create(node, STRING, topic);
             Subscription subscription = Subscription.create(node, STRING, topic);
             WaitSet waitSet = WaitSet.create(context);
             Message message = STRING.newMessage()) {
            awaitMatch(publisher);
            publisher.publish(message.set("data", "reused"));
            assertFalse(waitSet.wait(List.of(subscription), List.of(), Duration.ofSeconds(10)).isEmpty());
            message.set("data", "");
            assertTrue(subscription.takeInto(message));
            assertEquals("reused", message.getString("data"));
            assertFalse(subscription.takeInto(message));
        }
    }
}
