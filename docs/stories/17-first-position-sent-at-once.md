# US17 — First position sent at once

**Role:** Cyclist

**Status:** not started.

As a cyclist, I want my first position to be sent as soon as the phone has a GPS fix, so that my loved ones see
where I am right away instead of waiting up to 30 s after the start.

## Acceptance criteria

- As soon as the first accurate point is measured after the start (accuracy of 30 m or better, the threshold
  used for the stats), a packet holding the points measured so far is sent without waiting for the 30 s send
  interval. Less accurate points measured before it do not trigger this send.
- The regular send every 30 s then goes on as before (see US2).
- If the network is unavailable, this first packet is queued and resent like any other one, in order.
- The tracking page shows the cyclist's position from this first packet on.
