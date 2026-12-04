# US24 — Prepare the phone

**Role:** Cyclist

**Status:** done.

As a cyclist, I want the app to ask for all its permissions once, right after signing in, and to explain how to
unblock the SMS, so that I do not discover a missing permission when starting a ride, and can set up the phone
on my own.

## Acceptance criteria

- Right after the first sign-in with Google, a "Préparer ton téléphone" screen lists the permissions, each with
  one sentence saying what it is for, and an "Autoriser" button or a check mark when granted:
  - Localisation: needed to follow the ride;
  - Notifications: to see that tracking is running;
  - SMS: to notify the contacts at start;
  - Contacts: to pick who to notify and show their photo (optional).
  Notifications only from Android 13, which asks for them; before, they need no permission and the line is not
  shown.
- "Autoriser" asks Android for that permission.
- When Android refuses the SMS without showing anything (app installed outside the store, "restricted
  settings"), the line says "Bloqué par Android", gives the steps of the download page (US18, US20), and offers an
  "Ouvrir les réglages" button that opens the app's info in the phone settings. Back in the app, the line shows
  the new state by itself.
- Another permission that Android no longer asks for (refused twice) says "Refusée", with the same "Ouvrir les
  réglages" button.
- A "Continuer" button always leads home: nothing is blocking, everything can be done later.
- Later, if a permission is missing (Contacts included), the home screen shows a discreet line "Autorisations
  incomplètes", below the start button, that opens this screen again.
- Starting a ride still asks for what is missing, as today, as a last resort.

## Notes

- Android's advice is to ask for a permission when it is needed (as today); a setup screen at first launch is
  the usual exception for an app whose core needs them (GPS tracking). Asking at the start of a ride is the
  worst moment: the cyclist is about to leave.
- The app cannot lift the "restricted settings" block itself: it can only see that the SMS permission was
  refused, and lead to the right settings page.
- Spotted on the first real ride (on foot): the SMS were silently refused; the developer found the way, a less
  technical cyclist might not.
- Not included: asking to exempt the app from battery optimisation (open question of US2), to decide after a
  real 5-hour ride.
