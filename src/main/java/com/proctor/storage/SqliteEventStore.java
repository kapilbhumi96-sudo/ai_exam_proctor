package com.proctor.storage;

import com.proctor.risk.RiskResult;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Saves sessions and events in a SQLite database file. Uses one connection; call from one thread. */
public class SqliteEventStore implements EventStore {

    private static final String CREATE_SESSIONS = """
            CREATE TABLE IF NOT EXISTS sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                candidate TEXT NOT NULL,
                started_at INTEGER NOT NULL,
                ended_at INTEGER,
                risk_score REAL,
                risk_level TEXT
            )""";

    private static final String CREATE_EVENTS = """
            CREATE TABLE IF NOT EXISTS events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id INTEGER NOT NULL REFERENCES sessions(id),
                type TEXT NOT NULL,
                start_ms INTEGER NOT NULL,
                end_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                detail TEXT NOT NULL DEFAULT ''
            )""";

    private static final String CREATE_INDEX =
            "CREATE INDEX IF NOT EXISTS idx_events_session ON events(session_id)";

    private final Connection connection;

    private SqliteEventStore(Connection connection) {
        this.connection = connection;
        try (Statement st = connection.createStatement()) {
            st.execute(CREATE_SESSIONS);
            st.execute(CREATE_EVENTS);
            st.execute(CREATE_INDEX);
        } catch (SQLException e) {
            throw new StorageException("Could not create the database tables", e);
        }
    }

    /** Opens (and creates, if needed) the database file. Missing folders are created too. */
    public static SqliteEventStore open(Path file) {
        try {
            Path absolute = file.toAbsolutePath();
            if (absolute.getParent() != null) {
                Files.createDirectories(absolute.getParent());
            }
            return new SqliteEventStore(DriverManager.getConnection("jdbc:sqlite:" + absolute));
        } catch (IOException | SQLException e) {
            throw new StorageException("Could not open the database " + file, e);
        }
    }

    /** A throw-away database that lives only in memory (for tests). */
    public static SqliteEventStore inMemory() {
        try {
            return new SqliteEventStore(DriverManager.getConnection("jdbc:sqlite::memory:"));
        } catch (SQLException e) {
            throw new StorageException("Could not open an in-memory database", e);
        }
    }

    @Override
    public long openSession(String candidate, long startedAtMillis) {
        String sql = "INSERT INTO sessions (candidate, started_at) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, candidate);
            ps.setLong(2, startedAtMillis);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new StorageException("Could not open a session", e);
        }
    }

    @Override
    public void saveEvent(long sessionId, EventUpdate ended) {
        if (ended.kind() != EventUpdate.Kind.ENDED) {
            throw new IllegalArgumentException("only ENDED updates can be saved");
        }
        String sql = "INSERT INTO events (session_id, type, start_ms, end_ms, duration_ms, detail) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            ps.setString(2, ended.type().name());
            ps.setLong(3, ended.startMillis());
            ps.setLong(4, ended.atMillis());
            ps.setLong(5, ended.durationMillis());
            ps.setString(6, ended.detail());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new StorageException("Could not save an event", e);
        }
    }

    @Override
    public void closeSession(long sessionId, long endedAtMillis, RiskResult finalRisk) {
        String sql = "UPDATE sessions SET ended_at = ?, risk_score = ?, risk_level = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, endedAtMillis);
            ps.setDouble(2, finalRisk.score());
            ps.setString(3, finalRisk.level().name());
            ps.setLong(4, sessionId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new StorageException("Could not close the session", e);
        }
    }

    @Override
    public List<StoredEvent> eventsFor(long sessionId) {
        String sql = "SELECT id, session_id, type, start_ms, end_ms, duration_ms, detail "
                + "FROM events WHERE session_id = ? ORDER BY start_ms, id";
        List<StoredEvent> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new StoredEvent(rs.getLong("id"), rs.getLong("session_id"),
                            EventType.valueOf(rs.getString("type")), rs.getLong("start_ms"),
                            rs.getLong("end_ms"), rs.getLong("duration_ms"), rs.getString("detail")));
                }
            }
        } catch (SQLException e) {
            throw new StorageException("Could not read events", e);
        }
        return result;
    }

    @Override
    public Optional<SessionRecord> session(long sessionId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, candidate, started_at, ended_at, risk_score, risk_level FROM sessions WHERE id = ?")) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(readSession(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new StorageException("Could not read the session", e);
        }
    }

    @Override
    public List<SessionRecord> sessions() {
        List<SessionRecord> result = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT id, candidate, started_at, ended_at, risk_score, risk_level FROM sessions ORDER BY id DESC")) {
            while (rs.next()) {
                result.add(readSession(rs));
            }
        } catch (SQLException e) {
            throw new StorageException("Could not read the sessions", e);
        }
        return result;
    }

    private static SessionRecord readSession(ResultSet rs) throws SQLException {
        long ended = rs.getLong("ended_at");
        if (rs.wasNull()) {
            ended = -1;
        }
        double score = rs.getDouble("risk_score");
        if (rs.wasNull()) {
            score = 0;
        }
        String level = rs.getString("risk_level");
        return new SessionRecord(rs.getLong("id"), rs.getString("candidate"), rs.getLong("started_at"),
                ended, score, level == null ? "" : level);
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new StorageException("Could not close the database", e);
        }
    }
}
