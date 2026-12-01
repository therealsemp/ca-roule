# US2 — Be tracked continuously

**Role:** Cyclist

As a cyclist, I want my position to be sent automatically, with the screen off, throughout the ride.

## Acceptance criteria

- Position measured every 2 s, sent in packets every 30 s (see US16 to revisit these values).
- Tracking survives a locked screen and the app in the background for at least 5 hours.
- Unsent packets are kept locally and resent in order when the network comes back.
