package com.krikbuzz.backend.ws;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** State of one connected fan: replay, buffer and live mode. */
final class ClientConnection {

    private record Pending(long seq, TextMessage message) {}

    private final WebSocketSession session;
    private final List<Pending> buffer = new ArrayList<>();
    private boolean live = false;
    private long lastSent;

    ClientConnection(WebSocketSession session, long since) {
        this.session = session;
        this.lastSent = since;
    }

    WebSocketSession session() {
        return session;
    }

    /** Called by the hub for every new ball. Buffered until replay is done. */
    synchronized void deliverLive(long seq, TextMessage message) throws IOException {
        if (!live) {
            buffer.add(new Pending(seq, message));
            return;
        }
        send(seq, message);
    }

    /** Called by the replay loop, in increasing seq order. */
    synchronized void deliverReplay(long seq, TextMessage message) throws IOException {
        send(seq, message);
    }

    /** Replay finished: flush what arrived meanwhile, then switch to live. */
    synchronized void goLive() throws IOException {
        for (Pending p : buffer) {
            send(p.seq(), p.message());
        }
        buffer.clear();
        live = true;
    }

    private void send(long seq, TextMessage message) throws IOException {
        if (seq <= lastSent) {
            return;                      // this fan already has it
        }
        if (session.isOpen()) {
            session.sendMessage(message);
        }
        lastSent = seq;
    }
}