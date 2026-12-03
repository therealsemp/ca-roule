# US2 — Be tracked continuously

**Role:** Cyclist

**Status:** built; the 5 hours with the screen off are still to be checked on a real ride.

As a cyclist, I want my position to be sent automatically, with the screen off, throughout the ride.

## Acceptance criteria

- Position measured every 2 s, sent in packets every 30 s (see US16 to revisit these values).
- Tracking survives a locked screen and the app in the background for at least 5 hours.
- Unsent packets are kept locally and resent in order when the network comes back; the app and the notification
  show how many are waiting.
- After a refused token, packets stay on the phone and are retried at each send, like without network (US14).
- If Android restarts the app during a ride, tracking resumes on the same ride.
