# Week 6 Guide: Calibration, Replay Tool and Error Rates

**Goal:** make the app fair to every candidate (calibration), and measure how accurate it really is (a replay tool that runs recorded clips through the app and counts caught events, missed events and false alarms).

**Time:** about 1 week at 8-10 hours. Recording and labelling clips takes the most time.

**What you will have at the end**
- A 5-second calibration at the start of every session. "Looking away" is then measured against the candidate's own normal head position.
- A **Recalibrate** button in the side panel.
- A fix for the known limitation: if the candidate turns so far that the face is lost, it is now reported as **Looking Away**, not No Face (for up to 5 s).
- `ReplayRunner`: a tool that replays recorded clips and prints your error rates, and can try many settings and rank them.
- A results table for your report, in `docs/week-6-results.md`.
- Commit and tag `week-6`.

---

## The idea (read once)

**Calibration.** Until now the limits (25° yaw, 20° pitch) assumed everyone sits straight in front of the camera. If your monitor is off to one side, your normal yaw might be +15°, and the app would flag you all the time. Calibration measures your normal position while you look at the centre of the screen for 5 seconds, and subtracts it from every later reading. Then "yaw 0" means "looking at my screen".

**The engine.** The decision logic now lives in one class, `ProctorEngine` (face selection, head pose, calibration, rules). The live app and the replay tool both use it, so the numbers you measure on recorded clips apply to the real app.

**Error rates.** Face detection is slow, so the replay tool runs it **once per clip**. After that it can re-run the fast decision logic with many different settings in seconds. For each setting it compares the events the app reported with the events you labelled by hand:

- **Caught:** a real event the app reported.
- **Missed:** a real event the app did not report.
- **False alarm:** an event the app reported that did not really happen.
- **Mean delay:** seconds from the real start of an event to the alert.

## Step 0: Prepare (5 minutes)

1. Make sure Week 5 is committed, pushed and tagged `week-5`.
2. Check that `.gitignore` contains both `data/` and `testdata/`. Your recorded videos go in `testdata/` and must not be pushed.

## Step 1: Add the Week 6 files (10 minutes)

Unzip `ai-proctor-week6-files.zip` **into the project root**, the folder that contains `pom.xml`, and choose **Replace** when asked. There are no new libraries, so you do not need to change `pom.xml`.

| File | What it does |
|---|---|
| `calibration/Baseline.java` | The candidate's normal yaw and pitch. |
| `calibration/CalibrationConfig.java` | Duration (5 s), minimum samples, how still the head must be, attempts. |
| `calibration/PoseCalibrator.java` | Collects poses and computes the baseline. |
| `engine/ProctorEngine.java` | Main face, pose, calibration and rules in one place. |
| `eval/*` | Label files, matching, error rates, settings sweep. |
| `eval/ReplayRunner.java` | The tool you run on your clips. |
| `rules/RuleConfig.java` | **Replaces your file.** Adds the face-loss window (default 5 s). |
| `rules/RuleEngine.java` | **Replaces your file.** Face lost after a turn counts as Looking Away. |
| `ui/FaceOverlay.java` | **Replaces your file.** Adds the blue calibration banner. |
| `ui/SessionPanel.java` | **Replaces your file.** Adds the Recalibrate button. |
| `App.java` | **Replaces your file.** Uses `ProctorEngine`. |
| `docs/example.labels.csv` | Example of a labels file. |
| test files | 35 new tests. |

Reload Maven afterwards.

## Step 2: Run the tests (5 minutes)

Your total should be your Week 5 total plus **35**. For example, 68 becomes 103. The new tests cover calibration, the engine, label parsing, event matching, error-rate calculation, the settings sweep, and four new rule-engine cases.

## Step 3: Try calibration live (15 minutes)

Run `App`.

1. **Calibration starts at once.** A blue banner says `CALIBRATING: look at the centre of the screen (5 s)` and counts down. Look at the middle of your screen and keep your head still. No events are reported during these 5 seconds.
2. **Success:** the side panel logs `Calibrated: baseline yaw +8, pitch -4` (your own numbers), and the yaw and pitch on screen now read close to 0 when you look at the centre.
3. **Test the retry:** restart, and turn your head from side to side during the 5 seconds. The panel logs `Calibration failed (head moved too much), trying again`. After 3 failed attempts the app continues with no correction and logs `using default angles`.
4. **Test the face-loss fix:** turn your head far to one side until the face box disappears. You should get `LOOKING AWAY`, not `NO FACE`. Cover the lens or leave the frame completely, and you should get `NO FACE` as before.
5. **Test Recalibrate:** click the button in the side panel. Any open event ends, and the 5-second calibration starts again. Use it if someone sits down in a different position.

## Step 4: Record test clips (the main work, about 2 hours)

Record at least **6 clips** of 1 to 3 minutes each, with your webcam or phone, from the same position as a real exam. The Windows Camera app saves MP4 files that work with the tool. Save them in a `testdata` folder inside the project.

**Every clip must start with 5 seconds of looking at the centre of the screen**, because the tool calibrates at the start just like the app.

Suggested clips:

| Clip | What to do |
|---|---|
| honest1 | Read the screen, type, think, blink. Nothing suspicious. |
| honest2 | Same, in dimmer light or with a different posture. |
| lookaway | Look away three times: about 3 s, 5 s and 8 s. |
| glances | Several quick glances (about 1 s) to the side. They should NOT be reported. |
| leave | Leave the frame twice, for about 5 s and 10 s. |
| second | A second person walks in and stays 5 s, then again for 10 s. |

**Label each clip.** Open it in a video player, write down the start and end second of each real event, and save them in a file next to the video with the same name: `lookaway.mp4` needs `lookaway.labels.csv`. See `docs/example.labels.csv`:

```
LOOKING_AWAY,15.0,22.0
NO_FACE,40.0,47.0
```

For an honest clip, the labels file contains only comments (lines starting with `#`). Do not label anything in the first 5 seconds.

## Step 5: Run the replay tool (20 minutes)

1. In IntelliJ, find `ReplayRunner.java` in the `eval` package. Right-click it and choose **Run 'ReplayRunner.main()'**. It prints a usage message, because it needs arguments.
2. Open **Run > Edit Configurations**, select `ReplayRunner`, and set **Program arguments** to `testdata`. Set the **Working directory** to the project folder that contains `testdata` (the folder with `pom.xml`).
3. Run it. It analyses each clip once (this can take a few minutes), then prints a table per clip and an overall table:

```
Event type        Real  Caught  Missed  False alarms  Detection rate  Mean delay
NO_FACE              2       2       0             0            100%       3.0 s
MULTIPLE_FACES       2       2       0             1            100%       1.6 s
LOOKING_AWAY         3       2       1             1             67%       2.2 s
TOTAL                7       6       1             2             86%
Video length 540 s, false alarms per 10 min: 2.2
```

(The numbers above are an illustration of the format, not your results.)

Options you can add to the program arguments:

| Argument | Meaning |
|---|---|
| `every=2` | use every 2nd frame: twice as fast, slightly less accurate |
| `tolerance=2.0` | seconds of slack when matching events (default 2) |
| `yaw=20,25,30 pitch=15,20 away=1500,2000` | try every combination and rank them |

## Step 6: Tune the settings (1 to 2 hours)

1. Run with a sweep, for example `testdata yaw=20,25,30,35 pitch=15,20,25 away=1500,2000,2500`. The tool prints every combination ranked by **total errors** (missed events plus false alarms), best first.
2. Look at the top rows. If several settings tie, prefer the one with **fewer false alarms**, because wrongly accusing an honest candidate is worse than missing a short glance.
3. **Avoid fooling yourself.** If you tune on all your clips and then report the results on the same clips, the numbers look better than they really are. Keep 1 or 2 clips out: tune on the others, then run the chosen setting on the clips you kept out, and report that result as your test result.
4. Put the chosen values in `RuleConfig.defaults()`:
   ```java
   return new RuleConfig(3000, 1500, 2000, 500, 25.0, 20.0, 5000);
   //                    noFace multi  away  recov yaw   pitch  faceLoss
   ```
   Change the yaw (5th), pitch (6th) and look-away time (3rd) values. If you change them, a test or two that check the defaults may fail. That is expected, and you update the expected numbers.
5. Re-run the replay tool with the new defaults and no sweep arguments, and keep the output.

## Step 7: Write your results (30 minutes)

Create `docs/week-6-results.md` with:

- How many clips, total minutes, how many real events of each type.
- The final overall table (caught, missed, false alarms, detection rate, mean delay, false alarms per 10 minutes).
- The settings you chose and why.
- The result on the clips you kept out of tuning.
- Limitations you saw: lighting, glasses, a second face in the background, a photo held up to the camera, phones (not detected).

This is the accuracy section for your report. State your own targets and whether you reached them. Reaching only some of them is a fair result if you explain why.

## Step 8: Troubleshooting

| Problem | Fix |
|---|---|
| `No videos with a .labels.csv file next to them were found` | Check the folder, the file names (same name, `.labels.csv`), and the working directory. |
| `0 frames analysed` | The video format could not be decoded. Convert the clip to MP4 (H.264) and try again, and tell me which format failed. |
| `line N: ...` error from the labels file | The labels file has a bad line. Fix line N. |
| Calibration never succeeds in the live app | Sit still, light your face from the front, and look at the centre. Check that the face box is green. |
| Everything is flagged as looking away | Run calibration again with Recalibrate, or check that your clip starts with 5 s at the centre. |
| Compile error in `App.java`, `FaceOverlay.java` or `ReplayRunner.java` | Send me the first error line. |

## Step 9: Commit and push

Update the README. Change:

```
- [ ] Week 6 - Calibration and tuning
```
to
```
- [x] Week 6 - Calibration and tuning
```

And add these lines to the Structure section:

```
  calibration/        per-candidate baseline
  engine/             decision pipeline (pose, calibration, rules)
  eval/               replay tool and error-rate evaluation
```

Then, in the IntelliJ terminal, inside the `ai-proctor` folder:

```
git status
git add .
git commit -m "feat(calibration,eval): per-candidate calibration, replay tool and error-rate evaluation"
git push
git tag week-6
git push --tags
```

`git status` must **not** list `testdata/`, `data/` or any video files. The small labels files are in `testdata/` too, so they stay local as well. If you want to share one example, keep `docs/example.labels.csv`.

## Week 6 checklist

- [ ] All tests pass (previous total + 35)
- [ ] Calibration works live, and Recalibrate works
- [ ] A big head turn reports Looking Away, not No Face
- [ ] At least 6 clips recorded and labelled
- [ ] The replay tool prints your error table
- [ ] Settings tuned, with some clips kept out for the final check
- [ ] `docs/week-6-results.md` written
- [ ] README updated, committed, pushed, tagged `week-6`

## Next: Week 7

The AI report. The saved events and risk score from a session are turned into a short written report: what happened, when, how serious it is, and what a human reviewer should check. It is built from the database tables you made in Week 5.
