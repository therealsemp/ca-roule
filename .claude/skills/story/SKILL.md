---
name: story
description: Implement user stories of Ça roule end to end (code, tests, checks, docs) and have the developer review them in difit with review comments, then handle their comments. One story is left uncommitted on main; several stories each get their own branch, reviewed one after the other. Use when the user asks to work on, implement or process one or more stories (e.g. "/story US17", "/story US17 US20 US10", "attaque l'US20").
argument-hint: <story id> [<story id>…], e.g. US17 or US17 US20 US10
---

# Implement stories, review in difit

Two modes, chosen from the arguments (`$ARGUMENTS`):

- **One story** (`/story US17`): built on `main` and left **uncommitted**; the developer reviews the working tree
  in difit and says when to commit.
- **Several stories** (`/story US17 US20 US10`): built one after the other, each on its own branch
  `story/us17-<short-name>` from `main`, with a work commit on that branch; then reviewed branch by branch. No
  commit on `main` and no merge without the developer's word. Never push unless asked.

Never work on two stories at once: they share the working tree, the emulator and the build.

## 1. Prepare (each story)

- `git status --short` must be clean. If not, stop and ask what to do with the pending changes.
- Several stories: `git switch main`, then `git switch -c story/us17-<short-name>`. A story that depends on
  another one of the batch (e.g. US21 after US20) starts from that story's branch: say so in the report.
- Find the story in `docs/stories/` (`US17` → `17-*.md`) and read it, then `docs/specifications.md`, `docs/api.md`
  if the API is involved, `docs/open-questions.md`, and the code it touches.
- Follow `CLAUDE.md` and `.claude/rules/` (Android structure, testing without touching the developer's data).
- A choice that changes what the user sees or a product rule, and that the story and specifications do not
  settle, is the developer's: ask before coding (short, with a recommendation). In a batch, ask all such
  questions for all the stories at the start, before building the first one. Technical choices are yours: make
  them and explain them in a review comment.

## 2. Build

- Simplest version that meets every acceptance criterion; no work beyond the story.
- A test for each acceptance criterion where it can be tested automatically (domain JVM tests with fakes,
  adapter tests, Compose tests, server Vitest tests). An API change updates `docs/api.md`, `server/test/api.test.ts`
  and the test of the app's HTTP adapter (`HttpRideApiTest`…) together.
- Texts in `strings.xml` (app) or the page sources (tracking page), in French.

## 3. Check

- Android, from `android/`: `./gradlew assembleDebug testDebugUnitTest lintDebug`.
- Server, from `server/`: `npm test && npm run typecheck`.
- Run the side(s) the story touches; both if the API changes. Everything must pass.
- If the story changes something visible or depends on the real platform (GPS, notification, SMS, network), check
  it for real:
  - app: `tools/emulator.sh` (`--no-build` after a Gradle build), screenshots with `adb exec-out screencap -p`
    into the scratchpad. The developer may be using the emulator: if a ride may be running, ask before
    reinstalling.
  - server: your own `wrangler dev --port 8788 --persist-to <scratch dir>` as described in
    `.claude/rules/testing.md`; never port 8787 or the developer's local database. Stop it and delete the dir after.
- Say plainly what could not be checked (e.g. needs a real phone).

## 4. Update the docs

- The story: `**Status:**` line, and acceptance criteria if the implementation settled a detail.
- `docs/stories/README.md`: the story's status in its role list, and in the "Next, in order" list.
- `docs/specifications.md` for any new or changed product rule; `docs/open-questions.md` for questions set aside
  (and remove the ones the story answered); `docs/architecture.md` if the design changed.

## 5. Self-review

Read the whole diff (and new files) as a reviewer: leftovers, debug code, names, dead code, comments that
describe the past, missing tests. Fix before showing it.

## 6. Review comments

Write your comments for the developer, in French, short, one subject per thread:

- on the story file: a summary, and each acceptance criterion with how it is checked (test name, emulator,
  not checkable here);
- on the code: the tricky parts, the technical choices and their reason, what deserves a careful look;
- questions for the developer, starting with "Question :".

Each comment is `{"type":"thread","filePath":"<path from the repo root>","position":{"side":"new","line":<n>},"body":"…"}`
on a line that is part of the diff (a reply to a thread: `"type":"reply"`, same file and position).

Comments are kept per story in `.git/story-review/<story>.json` (e.g. `us17.json`; local, never versioned), in
the format of `difit comment get --format json` (`{"threads":[…]}`).
`node .claude/skills/story/comments-to-import.mjs <file>` turns such a file into the JSON array that `--comment`
and `difit comment add` take.

- **One story**: open difit now (step 7) with the comments.
- **Several stories**: commit the story on its branch (`git add -A && git commit -m "WIP US17: <title>"` with the
  co-author line), write the comments to `.git/story-review/us17.json` as `{"threads":[{"filePath":…,"position":…,"messages":[{"body":…}]}]}`,
  then go back to step 1 for the next story. When all are built, report in the chat the list of branches, what
  each does and its open questions, then open the review of the first one (step 7).

## 7. Open the review in difit

```bash
# One story: the working tree
difit . --include-untracked --background --clean --port 4966 --comment "$COMMENTS"
# Several stories: everything the branch adds to main
difit story/us17-<short-name> main --merge-base --background --clean --port 4966 --comment "$COMMENTS"
```

`$COMMENTS` is the JSON array of comments; for a branch, the output of `comments-to-import.mjs` on its saved file.
`--background` prints `{"port":…,"url":…,"pid":…}`: keep the port and the pid (the port falls back to the next
free one if 4966 is taken). Right after starting, run `difit comment get --port <port> --format json` and note
the ids of your own threads, so that the developer's threads and replies can be told apart.

Report in the chat, in French and briefly: the difit URL, the story (and branch), what was done, what was checked
and how, the questions. Stop there and wait.

## 8. Handle the review

When the developer says they are done commenting ("j'ai commenté", "regarde mes commentaires"…):

- `difit comment get --port <port> --format json`. Their threads are the ones not in your list, plus replies in
  your threads.
- For each: change the code (then re-run the checks of step 3), or answer. Answer with
  `difit comment add --port <port> '{"type":"reply",…}'`, and resolve the threads that are dealt with:
  `difit comment resolve --port <port> <threadId>…`.
- Several stories: commit the fixes on the story's branch (`Fix US17: <what>`).
- Save the remaining threads: `difit comment get --port <port> --format json > .git/story-review/<story>.json`.
- Restart difit on the same port (`kill <pid>`, then step 7 with the saved file) so the diff and the comments are
  current, and tell the developer to reload the page. A comment whose line moved may land on the wrong line: check
  them and move the ones that matter.
- Summarise in the chat what changed and what is still open.

## 9. Finish

Only when the developer says so:

- **One story**: commit on `main` (one commit, or a few by subject), English message following the repository's
  conventions.
- **Several stories**: merge the branch into `main` (`git switch main && git merge --squash story/… && git commit`,
  one commit with a proper message, unless the developer wants the history kept), delete the branch (`git branch -D`
  after a squash) and its
  `.git/story-review/` file. Then rebase each remaining branch on the new `main`
  (`git rebase main story/…`), solve the conflicts, re-run the checks of the stories touched, and review the next
  branch (step 7).

Then stop difit (`kill <pid>`) and give the commit hash. Never push unless asked.
