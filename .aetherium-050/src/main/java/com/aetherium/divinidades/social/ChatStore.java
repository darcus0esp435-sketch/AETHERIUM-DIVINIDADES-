package com.aetherium.divinidades.social;

import com.aetherium.divinidades.memory.DivineMemoryStore;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Persistencia del chat divino: conversaciones y mensajes. Las conversaciones privadas nunca se devuelven en las consultas públicas. */
public final class ChatStore {
    public record Conversation(String id, Channel channel, boolean isPublic, String topic, List<String> participants,
                               int turns, int maxTurns, long nextTurnAt, long startedAt, long factId, String playerId, String playerName) {}
    public record Message(long id, String conversationId, Channel channel, String speakerId, String text, long createdAt) {}

    private final DivineMemoryStore db;

    public ChatStore(DivineMemoryStore db) throws SQLException {
        this.db = db;
        db.update("CREATE TABLE IF NOT EXISTS conversations(id TEXT PRIMARY KEY, channel TEXT NOT NULL, visibility TEXT NOT NULL, "
                + "topic TEXT NOT NULL, participants TEXT NOT NULL, status TEXT NOT NULL, turns INTEGER NOT NULL, max_turns INTEGER NOT NULL, "
                + "next_turn_at INTEGER NOT NULL, started_at INTEGER NOT NULL, last_at INTEGER NOT NULL, fact_id INTEGER NOT NULL DEFAULT 0, "
                + "player_id TEXT, player_name TEXT)");
        db.update("CREATE TABLE IF NOT EXISTS chat_messages(id INTEGER PRIMARY KEY AUTOINCREMENT, conversation_id TEXT NOT NULL, "
                + "channel TEXT NOT NULL, visibility TEXT NOT NULL, speaker_id TEXT NOT NULL, text TEXT NOT NULL, created_at INTEGER NOT NULL)");
        db.update("CREATE INDEX IF NOT EXISTS idx_chat_conv ON chat_messages(conversation_id, id)");
    }

    public String create(Channel channel, boolean isPublic, String topic, List<String> participants, int maxTurns,
                         long firstTurnAt, long now, long factId, UUID player, String playerName) throws SQLException {
        String id = UUID.randomUUID().toString();
        db.update("INSERT INTO conversations(id, channel, visibility, topic, participants, status, turns, max_turns, next_turn_at, started_at, last_at, fact_id, player_id, player_name) "
                        + "VALUES(?,?,?,?,?,'OPEN',0,?,?,?,?,?,?,?)",
                id, channel.name(), isPublic ? "PUBLIC" : "PRIVATE", topic, String.join(",", participants), maxTurns,
                firstTurnAt, now, now, factId, player == null ? null : player.toString(), playerName);
        return id;
    }

    public List<Conversation> open() throws SQLException {
        return db.query("SELECT id, channel, visibility, topic, participants, turns, max_turns, next_turn_at, started_at, fact_id, player_id, player_name "
                + "FROM conversations WHERE status='OPEN' ORDER BY started_at", ChatStore::mapConversation);
    }

    public void addMessage(String conversationId, Channel channel, boolean isPublic, String speakerId, String text, long now) throws SQLException {
        db.transaction(() -> {
            db.update("INSERT INTO chat_messages(conversation_id, channel, visibility, speaker_id, text, created_at) VALUES(?,?,?,?,?,?)",
                    conversationId, channel.name(), isPublic ? "PUBLIC" : "PRIVATE", speakerId, text, now);
            db.update("UPDATE conversations SET turns=turns+1, last_at=? WHERE id=?", now, conversationId);
            return null;
        });
    }

    public void scheduleNext(String conversationId, long nextAt) throws SQLException {
        db.update("UPDATE conversations SET next_turn_at=? WHERE id=?", nextAt, conversationId);
    }

    public void close(String conversationId, long now) throws SQLException {
        db.update("UPDATE conversations SET status='CLOSED', last_at=? WHERE id=?", now, conversationId);
    }

    /** Últimos mensajes de las conversaciones públicas (los que un jugador autorizado puede leer). */
    public List<Message> recentPublic(int limit) throws SQLException {
        List<Message> newestFirst = db.query("SELECT id, conversation_id, channel, speaker_id, text, created_at FROM chat_messages "
                + "WHERE visibility='PUBLIC' ORDER BY id DESC LIMIT ?", ChatStore::mapMessage, Math.max(1, Math.min(50, limit)));
        return newestFirst.reversed();
    }

    /** Últimas líneas de una conversación concreta, de la más antigua a la más reciente. */
    public List<Message> recentInConversation(String conversationId, int limit) throws SQLException {
        List<Message> newestFirst = db.query("SELECT id, conversation_id, channel, speaker_id, text, created_at FROM chat_messages "
                + "WHERE conversation_id=? ORDER BY id DESC LIMIT ?", ChatStore::mapMessage, conversationId, Math.max(1, Math.min(30, limit)));
        return newestFirst.reversed();
    }

    /** Elimina las transcripciones de conversaciones ya cerradas anteriores a cutoff. Los recuerdos resumidos de cada divinidad se conservan. */
    public int pruneClosedBefore(long cutoff) throws SQLException {
        return db.transaction(() -> {
            db.update("DELETE FROM chat_messages WHERE conversation_id IN (SELECT id FROM conversations WHERE status='CLOSED' AND last_at<?)", cutoff);
            return db.update("DELETE FROM conversations WHERE status='CLOSED' AND last_at<?", cutoff);
        });
    }

    private static Conversation mapConversation(java.sql.ResultSet rs) throws SQLException {
        return new Conversation(rs.getString(1), Channel.valueOf(rs.getString(2)), rs.getString(3).equals("PUBLIC"), rs.getString(4),
                Arrays.asList(rs.getString(5).split(",")), rs.getInt(6), rs.getInt(7), rs.getLong(8), rs.getLong(9),
                rs.getLong(10), rs.getString(11), rs.getString(12));
    }

    private static Message mapMessage(java.sql.ResultSet rs) throws SQLException {
        return new Message(rs.getLong(1), rs.getString(2), Channel.valueOf(rs.getString(3)), rs.getString(4), rs.getString(5), rs.getLong(6));
    }
}
