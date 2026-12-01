# US20 — Notify my contacts by SMS at start

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want to pick in one tap per person who gets the tracking link by SMS when I start, so that my
loved ones are told without me sharing the link by hand. I start with gloves on, between my watch and my bike
computer: it must take as few taps as possible, with big targets.

Replaces the e-mail at start (former US6 and US7).

## Acceptance criteria

- The home screen shows, above the start button, the contacts already added (4 to 6), as big round faces (contact
  photo, or the initial) with their first name, under "Prévenir par SMS". Each face is at least 64 dp.
- Nobody is selected by default, not even the people notified last time: the people change a lot from one ride
  to the next. One tap selects or unselects a face, with a clearly visible check mark.
- A "+" button opens Android's contact picker; the app keeps the name, the number and a copy of the photo of the
  chosen contact (no access to the whole address book).
- A long press on a face opens a small dialog to remove that contact from the list.
- No groups: the list holds individual contacts only.
- Pressing "Démarrer" sends one SMS to each selected contact, from the phone, as soon as the server has created
  the ride. The text is the one of the manual share: "Suis ma sortie à vélo en direct : <lien>" (no name: the
  SMS comes from the cyclist's phone).
- The ride screen shows who the SMS was sent to and who it failed for, with the reason. A "Renvoyer" button sends
  the failed ones again; no automatic retry.
- The "Partager le lien" button (US5) stays for one-off shares.

## Notes

- Needs the `SEND_SMS` permission: the Play Store keeps it for messaging apps, which does not matter outside the
  store (US18). For an app installed outside the store, recent Android versions may require allowing
  "restricted settings" in the app info once: to check on the phone.
- SMS go through the mobile network, without mobile data.
