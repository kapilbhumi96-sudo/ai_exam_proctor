# Week 7 Guide: The AI Report

**Goal:** turn a saved session into a clear, readable report for a human reviewer. An AI model (Gemini) writes the explanation from the event summary, and if the AI is unavailable, a fixed-wording generator writes it instead, so a report is always produced.

**Time:** about 1 week at 8-10 hours. Getting an API key, trying the report on several sessions, and checking the AI's wording take the most time.

**What you will have at the end**
- A report page `reports/session-N.html` with the session details, risk level, event totals, the full event log, and a written explanation.
- An AI-written explanation (Gemini) when an API key is set, and a rules-written one otherwise.
- At the end of every session, a question: "Create the report for this session?"
- `ReportRunner`, a tool that makes a report for any saved session.
- Commit and tag `week-7`.

---

## The idea (read once)

1. A session is saved in the database (Week 5): its events, times and risk.
2. `ReportInputBuilder` loads it and works out the totals.
3. `PromptBuilder` turns the facts into a prompt. It tells the model to use only the given facts, never to say the candidate cheated, to write five fixed sections, and to stay under 300 words.
4. `GeminiReportGenerator` sends the prompt to the Gemini API and reads the answer.
5. `ReportRenderer` puts the answer in an HTML page, **next to tables that the program itself writes** (session details, totals, event log). The AI writes only the explanation, so numbers in the tables can never be invented.
6. A fixed disclaimer is always added by the program: the report is a screening aid, not proof, and a person decides.

**Why a fallback?** The AI service can be offline, out of quota or misconfigured. `ReportService` then uses `RuleBasedReportGenerator`, which writes the same five sections with fixed wording and says in a note at the bottom why. The same happens when there is no key, or when a session has no events (no AI call is needed).

**What is sent to the AI service:** the session length, the risk level and score, the event counts and durations, and each event's type, time, duration and peak angles. **Not sent:** video, images, and (by default) the candidate's name.

## Step 0: Prepare (5 minutes)

1. Make sure Week 6 is committed, pushed and tagged `week-6`.
2. Add this line to the end of `.gitignore`:
   ```
   reports/
   ```
   Reports contain candidate names and must not be pushed. Check that `data/` and `testdata/` are still there too.

## Step 1: Add the Week 7 files (10 minutes)

Unzip `ai-proctor-week7-files.zip` **into the project root**, the folder that contains `pom.xml`, and choose **Replace** when asked. No new libraries are needed, so `pom.xml` does not change.

| File | What it does |
|---|---|
| `report/ReportConfig.java` | Settings: key, model, timeout. Reads environment variables. The key is hidden in logs. |
| `report/ReportInput.java`, `ReportInputBuilder.java` | Loads a session and its risk from the database. |
| `report/PromptBuilder.java` | Builds the instructions and the facts sent to the model. |
| `report/GeminiProtocol.java`, `MiniJson.java` | Builds the request and reads the answer. A small JSON reader, so no extra library. |
| `report/HttpTransport.java`, `JavaHttpTransport.java` | Sends the request. A fake version is used in tests. |
| `report/GeminiReportGenerator.java` | Calls Gemini, retries temporary errors (429, 5xx, network). |
| `report/RuleBasedReportGenerator.java` | Writes the report without AI. |
| `report/ReportService.java` | Chooses AI or rules, and falls back safely. |
| `report/SimpleMarkdown.java`, `Html.java`, `ReportRenderer.java` | Builds the HTML page. All text is escaped. |
| `report/ReportRunner.java` | Writes the file, opens the browser, and works as a stand-alone tool. |
| `App.java` | **Replaces your file.** Offers the report at the end of a session. |
| 12 test files | 59 new tests. |

Reload Maven afterwards.

## Step 2: Run the tests (5 minutes)

Your total should be your Week 6 total plus **59**. For example, 107 becomes 166.

Three of the new tests start a small web server on your own computer to test the real HTTP code. If Windows shows a firewall question, you can safely cancel it: the test only talks to `127.0.0.1`, which is your own machine.

## Step 3: Try a report without AI (15 minutes)

1. Run `App`. Enter a name, finish calibration, and trigger a few events (cover the camera, turn away, bring a second face).
2. Close the window. The summary dialog appears, then a question: **Create the report for this session?** Click Yes.
3. Your browser opens `reports/session-N.html`. At the bottom it says: "No API key is set (GEMINI_API_KEY), so the report was written by fixed rules." Check the tables and the five sections.

You can also make a report for any old session: right-click `ReportRunner.java` in the `report` package and choose **Run 'ReportRunner.main()'**. It uses the newest session. To pick another, add the session number as a **program argument**.

## Step 4: Get a Gemini API key and use it (20 minutes)

1. Sign in to Google AI Studio (aistudio.google.com) and create an API key. Free usage may be available with limits, so check Google's current terms.
2. In IntelliJ, open **Run > Edit Configurations**, select `App` (and `ReportRunner` if you use it), click **Modify options**, tick **Environment variables**, and enter:
   ```
   GEMINI_API_KEY=your-key-here
   ```
3. **Never put the key in code, in the README, or in a commit.** IntelliJ keeps run settings in `.idea/`, which your `.gitignore` already excludes. Keep it that way.
4. The default model is `gemini-3.5-flash`. Model names change over time. If the console says the model was not found, look up a current model name in Google's documentation and set it:
   ```
   GEMINI_API_KEY=your-key-here;GEMINI_MODEL=the-model-name
   ```
   (Use `;` between variables on Windows in IntelliJ's field.)
5. Run again and create a report. The note at the bottom should now read "Written by the AI model ...".

## Step 5: Check the AI's work (the main task of this week)

AI text must be checked, not trusted. Create reports for at least **three sessions** (an honest one, one with a few glances, and one with deliberate events), and for each one:

1. Compare every claim in the explanation with the event table above it. The table is correct by construction. Mark any sentence that states something not in the table.
2. Check the tone: it must describe observations and never say or imply that the candidate cheated.
3. Check that the five section headings are present and the length is reasonable.
4. Save your findings in `docs/week-7-notes.md`: what was good, what was wrong, how often. This is evidence for your report's evaluation chapter.

If the model keeps breaking a rule, change the wording in `PromptBuilder.systemPrompt()` and try again. The tests check the prompt's key rules, so update them if you change those lines.

## Step 6: Test the failures (10 minutes)

| Do this | Expected |
|---|---|
| Set a wrong key | The report is written by rules, and the note says `HTTP 400: API key not valid ...`. |
| Turn off Wi-Fi | After a few retries (several seconds), the rules report appears, and the note names the network problem. |
| Run a session with no events | Rules report, no AI call. |

In every case a report must still be created. If any of these crash the app, send me the console text.

## Step 7: Privacy (read once)

- The AI service receives an **event summary only**. The name is left out unless you set `PROCTOR_REPORT_INCLUDE_NAME=true`. Leave it off.
- The report file on your disk does contain the candidate name, so `reports/` stays out of Git.
- In a real exam the candidate must be told that data goes to an external AI service, and your institution may need to approve that. Say this in your report's limitations.
- Sending data to Google's service means it leaves your computer. The no-AI version never does.

## Step 8: Save as PDF (2 minutes)

Open the report in your browser, press **Ctrl+P**, choose **Save as PDF**. The page has print styling, so it comes out clean. Keep one example in `docs/` for your project submission, with the candidate name changed to a made-up one.

## Step 9: Troubleshooting

| Problem | Fix |
|---|---|
| The report always says "No API key is set" | The environment variable is not reaching the program. Check the run configuration you actually started. |
| `HTTP 400 ... API key not valid` | Wrong or expired key. Create a new one. |
| `HTTP 404 ... model ... not found` | Set `GEMINI_MODEL` to a current model name. |
| `HTTP 429` | Too many requests or quota used up. Wait, or use the rules report. |
| The browser does not open | Open `reports/session-N.html` yourself. The console prints its full path. |
| `SessionDump` and `ReportRunner` find no database | Set the **Working directory** of the run configuration to the project folder that contains `data/`. |
| Compile error in `App.java` | Send me the first error line. |

## Step 10: Commit and push

Update the README. Change:

```
- [ ] Week 7 - AI report
```
to
```
- [x] Week 7 - AI report
```

And add this line to the Structure section:

```
  report/             AI and rule-based session reports
```

Then, in the IntelliJ terminal, inside the `ai-proctor` folder:

```
git status
git grep -i "AIza"
git add .
git commit -m "feat(report): AI session reports with Gemini and a rule-based fallback"
git push
git tag week-7
git push --tags
```

- `git status` must **not** list `reports/`, `data/`, `testdata/` or any `.env` file.
- `git grep -i "AIza"` must print nothing. Google API keys start with `AIza`, so any output means a key is in your code. Remove it, and **create a new key**, because the old one is no longer safe.

## Week 7 checklist

- [ ] All tests pass (previous total + 59)
- [ ] A report is created without a key, and the note says it was written by rules
- [ ] With a key, a report is created and the note says it was written by the AI model
- [ ] A wrong key or no internet still gives a report
- [ ] Three sessions checked, with notes in `docs/week-7-notes.md`
- [ ] `reports/` is in `.gitignore`, and `git grep -i "AIza"` prints nothing
- [ ] README updated, committed, pushed, tagged `week-7`

## Next: Week 8

Quality check and release: clean up unused files (the old Week 2 detector), run the whole app for a long session and watch speed and memory, finish the README with screenshots and setup steps, update the diagrams (the AI report is now built), record a short demo video, and publish `v1.0`.
