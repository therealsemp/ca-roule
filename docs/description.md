# Ça roule — Project Description

Goal: let family and friends follow a bike ride live, without a Garmin watch, using a home-made Android app and a free backend. The service is used by two cyclists, each with their own profile.

Guiding principle: simple tracking to reassure loved ones, not a sports platform.

## What the service must do

- Start and stop ride tracking from the phone.
- Show the track, current position, start time, distance covered and average speed live.
- Notify chosen contacts by SMS at start, with the tracking link, sent by the phone; the link can also be shared
  by hand.
- Automatically delete a ride's data a few days after it ends.

## Out of scope

- Sports analysis (elevation profile, slope, heart rate, segments), already covered by the watch. The elevation gain
  alone is shown (US15).
- Open sign-up and account management.
- iOS app.
- Ride history.
- Permanent link per cyclist.
- Group view.

## Volume

About 4 hours of cycling per week per person. With one upload every 30 s, that is about 500 requests per week and a few MB of data per year: free tiers are more than enough.
