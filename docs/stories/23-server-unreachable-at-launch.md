# US23 — Server unreachable at launch

**Role:** Cyclist

**Status:** done.

As a cyclist, I want the app to tell me at launch when the server cannot be reached, and to let me try again,
rather than letting me start a ride that will fail.

## Acceptance criteria

- When the sign-in check at launch (US14) cannot reach the server, the home screen shows that the server cannot
  be reached ("Le serveur est injoignable. Vérifie ta connexion, puis réessaie.", in a red card like the problems
  of a start). As no ride can start, the card stands alone in place of the contacts, the ride types and the start
  button (changed with US16: the disabled button, the contacts and the types made the screen too busy).
- A "Réessayer" button in the card, as large as the start button, runs the check again; the wait is shown while it
  runs (the spinner of the launch check). Once the server answers, the card goes away and the contacts, the ride
  types and the start button come back.
- A refused token is not concerned: it still leads to the sign-in screen.
- A ride in progress is not concerned: the app does not check the server then (US14), and the home screen is not
  shown.

## Notes

- Today the home screen shows normally and only the start reports the problem (`StartFailed`). This story
  replaces the rule of `docs/specifications.md` "If the server cannot be reached (within 10 s), the home screen
  shows anyway: starting a ride will tell".
- A start can still fail if the network drops between the check and the start: `StartFailed` stays.
- Spotted while testing US19 with the local server stopped.
- The update check (US19) is not run again by "Réessayer": it is done once per launch.
