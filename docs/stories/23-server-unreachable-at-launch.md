# US23 — Server unreachable at launch

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want the app to tell me at launch when the server cannot be reached, and to let me try again,
rather than letting me start a ride that will fail.

## Acceptance criteria

- When the sign-in check at launch (US14) cannot reach the server, the home screen shows that the server cannot
  be reached, e.g. "Serveur injoignable", and the start button is disabled.
- A "Réessayer" button runs the check again; the wait is shown while it runs. Once the server answers, the
  message goes away and the start button is enabled.
- A refused token is not concerned: it still leads to the sign-in screen.
- A ride in progress is not concerned: the app does not check the server then (US14), and the home screen is not
  shown.

## Notes

- Today the home screen shows normally and only the start reports the problem (`StartFailed`). This story
  replaces the rule of `docs/specifications.md` "If the server cannot be reached (within 10 s), the home screen
  shows anyway: starting a ride will tell".
- A start can still fail if the network drops between the check and the start: `StartFailed` stays.
- Spotted while testing US19 with the local server stopped.
- To settle when building it: the exact texts and place, and how it fits with the US19 update line.
