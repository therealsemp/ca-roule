# US22 — Resume after a crash

**Role:** Cyclist

**Status:** not started.

As a cyclist, if the app or the phone crashes during a ride, I want tracking to resume on the same ride without
having to do anything, so that my loved ones keep following me.

## What already works

- If Android kills the app during a ride, it restarts the tracking service, which resumes the ride in progress
  (same link, unsent packets kept).

## Ideas to explore

- After the phone restarts (crash, empty battery then charged), resume the ride in progress at boot
  (`BOOT_COMPLETED`), or at least when the app is opened.
- When the app is opened with a ride stored but no tracking running, resume it instead of showing the home screen.
- The ride figures in the app restart from zero after a restart (see `docs/open-questions.md`): reload them from
  the server?
- How to tell the cyclist that tracking was interrupted, and for how long?
- To check on a real phone: what Android does with a location service after a crash (Android 14+ restrictions).
