# US20 — Notify my contacts by SMS at start

**Role:** Cyclist

**Status:** done; receiving the SMS is still to be checked on a real phone.

As a cyclist, I want to pick in one tap per person who gets the tracking link by SMS when I start, so that my
loved ones are told without me sharing the link by hand. I start with gloves on, between my watch and my bike
computer: it must take as few taps as possible, with big targets.

Replaces the e-mail at start (former US6 and US7).

## Acceptance criteria

- The home screen shows, just above the start button and well apart from the title, the contacts already added,
  as big round faces (contact photo, or the initial) with their first name, under "Prévenir au départ". Each face
  is 58 dp, so that "+" and 4 faces fit on a phone; "+" comes first and stays in place, and beyond that the faces
  scroll sideways, the cut edge fading out.
- Without any contact, a text next to "+" explains the feature: "Ajoute les proches à prévenir : ils recevront un
  SMS avec le lien de ton suivi quand tu démarres." It goes away once a contact is added.
- Nobody is selected by default, not even the people notified last time: the people change a lot from one ride
  to the next. One tap selects or unselects a face, with a clearly visible check mark. The only exception: a
  contact just added (or picked again while already in the list) is selected at once.
- The start button says who will be notified: "Démarrer ma sortie" with nobody selected, "Démarrer et prévenir
  Émilie" with one contact, "Démarrer et prévenir 3 proches" with several.
- A "+" button opens Android's contact picker; the app keeps the name, the number and a copy of the photo of the
  chosen contact. A number already in the list is not added twice.
- Reading the photo needs the contacts permission (Android gives the picked contact's name and number only): it
  is asked at the first "+", before the picker opens. If it is refused, the contact is added with its initial.
- A long press on a face opens a small dialog to remove that contact from the list.
- No groups: the list holds individual contacts only.
- The SMS permission is asked at the first start with a contact selected; if it is refused, the ride starts
  anyway and the ride screen says the SMS could not be sent.
- Pressing "Démarrer" sends one SMS to each selected contact, from the phone, as soon as the server has created
  the ride. The text is the one of the manual share: "Suis ma sortie à vélo en direct : <lien>" (no name: the
  SMS comes from the cyclist's phone).
- The ride screen shows the SMS once, in a bubble above the share button: "Envoi des SMS…" while sending, then
  "SMS envoyé à Marie et Paul" (about 4 s), or, if one failed, who and why with "partage le lien à la main"
  (about 10 s). It fades out by itself or on a tap and does not come back. No retry: after a failure, the cyclist
  shares the link by hand.
- The "Partager le lien" button (US5) stays for one-off shares.

## Notes

- Needs the `SEND_SMS` permission: the Play Store keeps it for messaging apps, which does not matter outside the
  store (US18). Android blocks it for an app installed outside the store until "restricted settings" are allowed
  in the app info, once (seen on the developer's phone): the download page `/app` gives the steps.
- SMS go through the mobile network, without mobile data.
