package com.krikbuzz.backend.ws;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** State of one connected fan: replay, buffer, outbox and live mode. */
final class ClientConnection {

    private static final Logger log = LoggerFactory.getLogger(ClientConnection.class);
    static final int OUTBOX_CAPACITY = 256;

    /** CHANGE: marks a message that is not a ball (leaderboard, chat...). It has no seq. */
    static final long EVENT = -1;

    private record Pending(long seq, TextMessage message) {}

    private final WebSocketSession session;
    private final List<Pending> buffer = new ArrayList<>();                 // used while replaying
    private final BlockingQueue<Pending> outbox = new ArrayBlockingQueue<>(OUTBOX_CAPACITY);
    private boolean live = false;
    private volatile long lastSent;
    private volatile boolean closed = false;
    private volatile long lastSeen = System.currentTimeMillis();

    ClientConnection(WebSocketSession session, long since) {
        this.session = session;
        this.lastSent = since;
    }

    WebSocketSession session() {
        return session;
    }

    boolean isClosed() {
        return closed;
    }

    /** Called by the simulator thread. It never waits for the network. */
    synchronized void deliverLive(long seq, TextMessage message) {
        if (closed) {
            return;
        }
        Pending p = new Pending(seq, message);
        if (!live) {
            buffer.add(p);              // fan is still replaying
            return;
        }
        enqueue(p);
    }

    /**
     * CHANGE: a message that is not a ball. Only fans that are already live get it.
     * A fan still replaying skips it and reads the current state from REST instead.
     */
    synchronized void deliverEvent(TextMessage message) {
        if (closed || !live) {
            return;
        }
        enqueue(new Pending(EVENT, message));
    }

    /** Replay runs on this fan's own handler thread, so waiting here only slows this fan. */
    void deliverReplay(long seq, TextMessage message) throws IOException {
        if (seq <= lastSent) {
            return;
        }
        session.sendMessage(message);
        lastSent = seq;
    }

    /** Replay finished: move buffered balls to the outbox, then start the sender. */
    synchronized void goLive() {
        for (Pending p : buffer) {
            enqueue(p);
        }
        buffer.clear();
        live = true;
        Thread.ofVirtual().name("ws-sender-" + session.getId()).start(this::senderLoop);
    }

    private void enqueue(Pending p) {
        if (!outbox.offer(p)) {
            log.warn("slow client, outbox full, dropping session={}", session.getId());
            close(CloseStatus.SESSION_NOT_RELIABLE.withReason("too slow"));
        }
    }

    private void senderLoop() {
        try {
            while (!closed) {
                Pending p = outbox.poll(1, TimeUnit.SECONDS);
                if (p == null) {
                    continue;           // nothing yet
                }
                boolean isBall = p.seq() != EVENT;      // CHANGE: events skip the lastSent check
                if (isBall && p.seq() <= lastSent) {
                    continue;           // the fan already has this ball
                }
                session.sendMessage(p.message());
                if (isBall) {
                    lastSent = p.seq(); // CHANGE: only balls move lastSent
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.info("sender stopped session={} reason={}", session.getId(), e.toString());
            close(CloseStatus.SERVER_ERROR);
        }
    }

    /** Closing may itself wait on a stuck socket, so it runs on its own thread. */
    void close(CloseStatus status) {
        closed = true;
        Thread.startVirtualThread(() -> {
            try {
                session.close(status);
            } catch (Exception ignored) {
                // already closed or broken
            }
        });
    }

    /** Called when the browser answers a ping. */
    void touch() {
        lastSeen = System.currentTimeMillis();
    }

    long lastSeen() {
        return lastSeen;
    }

    /** Heartbeat ping. Runs on its own thread so a dead socket cannot stall the scheduler. */
    void ping() {
        Thread.startVirtualThread(() -> {
            try {
                session.sendMessage(new PingMessage());
            } catch (Exception e) {
                close(CloseStatus.SERVER_ERROR);
            }
        });
    }
}