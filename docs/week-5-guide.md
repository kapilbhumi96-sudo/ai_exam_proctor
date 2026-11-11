# Week 5 Guide: Event Logger, Risk Score and Alert Panel

**Goal:** every finished event is saved to a SQLite database, the app keeps a live risk score (Low, Moderate, High), and the window gets a side panel that shows the risk, the event counts and a running log. When you close the window, you get a session summary.

**Time:** about 1 week at 8-10 hours. The code is ready; most of the time goes into trying it, reading the saved data, and tuning the risk weights.

**What you will have at the end**
- A SQLite database `data/proctor.db` with two tables: sessions and events.
- A risk score that adds up points for each event (longer and more serious events are worth more).
- A side panel with the live risk level, counts per event type, and an event log.
- A session summary dialog when you close the window.
- `SessionDump`, a small tool that prints what was saved.
- Commit and tag `week-5`.

---

## The idea (read once)

1. The rule engine (Week 4) reports when an event **starts** and when it **ends**.
2. When an event **ends**, three things happen: the risk tracker adds its points, the event is saved to the database (with start, end, duration and detail), and a line is added to the side panel.
3. While an event is **running**, the live score also counts its duration so far, so the number rises while something suspicious is happening.
4. When the session ends, any open event is closed, the final risk is stored with the session, and the summary dialog appears.

**Risk points.** Each event is worth `base + perSecond × seconds`, capped so one long event cannot hide everything else:

| Event | Base | Per second | Cap |
|---|---|---|---|
| NO_FACE | 5 | 0.5 | 20 |
| MULTIPLE_FACES | 10 | 1.0 | 30 |
| LOOKING_AWAY | 2 | 0.3 | 10 |

The session score is the sum. **Low** is below 15, **Moderate** is 15 to 39.9, and **High** is 40 or more. The numbers are starting values, and you tune them in Step 6.

## Step 0: Prepare (5 minutes)

1. Make sure Week 4 is committed, pushed and tagged `week-4`.
2. **Before you run anything, add this line to the end of `.gitignore`:**
   ```
   data/
   ```
   The database will hold candidate names and event data. It must never be pushed to GitHub.

## Step 1: Add the Week 5 files (10 minutes)

Unzip `ai-proctor-week5-files.zip` **into the project root**, the folder that contains `pom.xml`, and choose **Replace** when asked.

| File | What it does |
|---|---|
| `pom.xml` | **Replaces your pom.** Adds the SQLite driver. If you changed your pom yourself, tell me before replacing it. |
| `risk/RiskConfig.java` | The point weights and the Low/Moderate/High limits. |
| `risk/RiskTracker.java` | Adds up points as events end and produces live snapshots. |
| `risk/RiskResult.java`, `RiskLevel.java` | The result of a snapshot. |
| `storage/EventStore.java` | The interface for saving sessions and events. |
| `storage/SqliteEventStore.java` | The real database. |
| `storage/InMemoryEventStore.java` | A temporary store used by tests and as a fallback. |
| `storage/SessionRecord.java`, `StoredEvent.java`, `StorageException.java` | Data classes. |
| `storage/SessionDump.java` | Prints saved sessions and events. |
| `ui/SessionPanel.java` | The side panel. |
| `ui/PreviewWindow.java` | **Replaces your file.** Adds the panel on the right. |
| `rules/RuleEngine.java` | **Replaces your file.** Adds `activeStarts()` for the live score. |
| `App.java` | **Replaces your file.** Connects everything. |
| test files | 25 new tests. |

Then **reload Maven** (the circular arrows in the Maven panel). It downloads the SQLite driver (about 13 MB), which takes a minute.

## Step 2: Run the tests (5 minutes)

Run the tests from the Maven panel. Your total should be your Week 4 total plus **25**. For example, if you had 43, you should now have 68.

The new tests cover the risk scoring (11), the in-memory store (6), the SQLite store (7, including saving to a file, closing and reopening it), and one new rule-engine test.

If a test fails, send me the test name and the first lines of the error.

## Step 3: Run the app (15 minutes)

1. Run `App`. A small window asks for a **candidate name or ID**. Type any name and press OK. (Cancel or empty saves it as `unknown`.)
2. The console prints `Saving sessions to <full path>\data\proctor.db`. This is where your database is. Note the path.
3. The main window now has a panel on the right. Trigger events as in Week 4:
   - Cover the camera for 4 s, so NO FACE starts and then ends.
   - Turn your head away for 3 s, so LOOKING AWAY starts and then ends.
   - Have a second face enter the frame for 3 s.
4. Watch the panel:
   - The risk label changes colour: green (Low), orange (Moderate), red (High).
   - The counts under it go up.
   - The log shows lines like `[00:12.4] START LOOKING AWAY` and `[00:17.8] END LOOKING AWAY after 5.4 s peak yaw 41, peak pitch 6`.
5. **Close the window with the X.** A summary dialog appears with the duration, risk level, counts per event type, and the session number. Press OK.

## Step 4: Check what was saved (10 minutes)

In IntelliJ, find `SessionDump.java` in the `storage` package. Right-click it and choose **Run 'SessionDump.main()'**. The output looks like this:

```
Sessions (newest first):
  #1  asha   started 2026-11-11 10:12:03  risk LOW (12.6)

Events of session #1:
  2026-11-11 10:12:15  LOOKING_AWAY   5.4 s  peak yaw 41, peak pitch 6
  2026-11-11 10:13:05  NO_FACE        8.0 s
```

If `SessionDump` says no database was found, it is looking in a different working directory than `App`. Edit its run configuration: set **Working directory** to the folder that contains `data/`, or pass the full path from Step 3 as a program argument.

**Optional:** for browsing the database like a spreadsheet, install the free *DB Browser for SQLite* and open `data/proctor.db`.

## Step 5: How it is built (read once)

- **`EventStore` is an interface.** `App` only talks to the interface, so the real database and the test store are interchangeable. The same six behaviour tests run against both, which proves the SQLite version behaves like the simple one.
- **If the database cannot be opened**, `App` prints a warning and continues with the in-memory store. The exam keeps running, but nothing is saved after the run.
- **Times** in the database are epoch milliseconds, so they are easy to sort, subtract and format later.
- **Week 7** will read these tables to build the AI report, so what you store now is what the report can say.

## Step 6: Tune the risk weights (the main work of this week)

1. Run **three** short sessions: one honest (read the screen, type, think), one with a few moments of looking away, and one with deliberate cheating (second person, leaving the frame).
2. Note each session's final risk level and score in `docs/week-5-notes.md`.
3. You want: honest = **Low**, a few glances = **Low or Moderate**, deliberate cheating = **High**. If an honest session is Moderate, lower the LOOKING_AWAY weights. If cheating stays Low, raise the MULTIPLE_FACES and NO_FACE weights.
4. Edit the numbers in `RiskConfig.defaults()`:
   ```java
   new Weight(5, 0.5, 20),     // NO_FACE:        base, per second, cap
   new Weight(10, 1.0, 30),    // MULTIPLE_FACES
   new Weight(2, 0.3, 10),     // LOOKING_AWAY
   15, 40);                    // Moderate from 15, High from 40
   ```
5. Run the tests again. The tests that use `RiskConfig.defaults()` will fail if you change the numbers, because they check specific scores. That is expected. Update the expected numbers in those tests to match your new weights.

A risk score only **flags** a session for a human to review. It is not proof of cheating. Say this in your project report.

## Step 7: Privacy note

The database holds names and behaviour data. For a real exam you would need the candidate's consent, a clear retention period, and a way to delete a session. For now: keep `data/` out of Git, and delete `data/proctor.db` whenever you want a clean start.

## Step 8: Troubleshooting

| Problem | Fix |
|---|---|
| `WARNING: could not open the database (...No suitable driver...)` | Maven did not download the SQLite driver. Reload Maven, then run again. |
| Console lines starting with `SLF4J:` | Harmless logging notices from the driver. Ignore them. |
| `SessionDump` finds no database | See Step 4, the working directory. |
| The panel is cut off | Drag the window wider. |
| Risk never goes above Low | Weights are too low, or limits too high (Step 6). |
| The `data/` folder shows up in `git status` | `data/` is missing from `.gitignore` (Step 0). |
| Compile error in `App.java` | Send me the first error line. |

## Step 9: Commit and push

Update the README. Change:

```
- [ ] Week 5 - Event logger, risk score, alert UI
```
to
```
- [x] Week 5 - Event logger, risk score, alert UI
```

And add these two lines to the Structure section:

```
  risk/               risk score (Low, Moderate, High)
  storage/            SQLite event store
```

Then, in the IntelliJ terminal, inside the `ai-proctor` folder:

```
git status
git add .
git commit -m "feat(risk,storage): SQLite event logging, live risk score and session panel"
git push
git tag week-5
git push --tags
```

`git status` must **not** list `data/` or `proctor.db`.

## Week 5 checklist

- [ ] All tests pass (previous total + 25)
- [ ] The side panel shows risk, counts and the event log, and the risk label changes colour
- [ ] The summary dialog appears when you close the window
- [ ] `SessionDump` shows your session and its events
- [ ] Three tuning sessions noted in `docs/week-5-notes.md`
- [ ] `data/` is in `.gitignore`, and README updated, committed, pushed, tagged `week-5`

## Next: Week 6

Calibration and tuning. A short calibration step at the start of each session measures your normal head position, so "looking away" is measured relative to you. We also add a test harness that replays recorded video through the pipeline, so you can compare settings fairly.
