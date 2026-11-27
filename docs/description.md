# LiveTrack Bike — Project Description

Goal: let family and friends follow a bike ride live, without a Garmin watch, using a home-made Android app and a free backend. The service is used by two cyclists, each with their own profile.

Guiding principle: simple tracking to reassure loved ones, not a sports platform.

## What the service must do

- Start and stop a tracking session from the phone.
- Show the track, current position, start time, distance covered and average speed live.
- Automatically notify contacts by e-mail at start, with the tracking link.
- Automatically delete a ride's data a few days after it ends.

## Out of scope

- Sports analysis (elevation, heart rate, segments), already covered by the watch.
- Open sign-up and account management.
- iOS app.
- Ride history.
- Permanent link per cyclist.
- Group view.

## Volume

About 4 hours of cycling per week per person. With one upload every 30 s, that is about 500 requests per week and a few MB of data per year: free tiers are more than enough.
