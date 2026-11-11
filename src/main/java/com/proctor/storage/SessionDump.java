package com.proctor.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Prints the saved sessions and the events of the newest one, so you can check what was stored.
 * Run it from IntelliJ (right-click the class, Run 'SessionDump.main()').
 * Optional argument: path to a database file (default data/proctor.db).
 */
public final class SessionDump {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private SessionDump() {
    }

    public static void main(String[] args) {
        Path db = args.length > 0 ? Path.of(args[0]) : Path.of("data", "proctor.db");
        if (!Files.exists(db)) {
            System.out.println("No database found at " + db.toAbsolutePath());
            return;
        }
        System.out.println("Database: " + db.toAbsolutePath());

        try (SqliteEventStore store = SqliteEventStore.open(db)) {
            List<SessionRecord> sessions = store.sessions();
            if (sessions.isEmpty()) {
                System.out.println("No sessions saved yet.");
                return;
            }
            System.out.println();
            System.out.println("Sessions (newest first):");
            for (SessionRecord s : sessions) {
                System.out.printf(Locale.ROOT, "  #%d  %-15s  started %s  %s%n", s.id(), s.candidate(),
                        TIME.format(Instant.ofEpochMilli(s.startedAtMillis())),
                        s.isOpen() ? "(not closed)" : String.format(Locale.ROOT, "risk %s (%.1f)", s.riskLevel(), s.riskScore()));
            }

            SessionRecord newest = sessions.get(0);
            System.out.println();
            System.out.println("Events of session #" + newest.id() + ":");
            List<StoredEvent> events = store.eventsFor(newest.id());
            if (events.isEmpty()) {
                System.out.println("  (none)");
            }
            for (StoredEvent e : events) {
                System.out.printf(Locale.ROOT, "  %s  %-15s  %5.1f s  %s%n",
                        TIME.format(Instant.ofEpochMilli(e.startMillis())), e.type(),
                        e.durationMillis() / 1000.0, e.detail());
            }
        }
    }
}
