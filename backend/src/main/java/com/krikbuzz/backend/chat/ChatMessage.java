package com.krikbuzz.backend.chat;

/** One chat message as the fans see it. ts is epoch milliseconds, like a ball's ts. */
public record ChatMessage(long id, String matchId, long userId, String name, String text, long ts) {
}