# Ça roule — Open Questions

Questions set aside while building, to be decided one by one. Ideas for later come from using the app: they are
not listed here.

## To check on real rides (US2)

- [ ] Forgotten ride (US10): are 2 h without a point ("interrompu") and 12 h after the start (ended by the server)
  the right delays?
- [ ] Accuracy threshold of the tracking page (> 30 m).
- [ ] Aberrant GPS jumps (a point far off, then back): no filter for now, handle it if real rides show some.
- [ ] Elevation gain (US15): is the 3 m climb threshold right, compared with the watch?
- [ ] After the process is killed, the service restarts itself (START_STICKY); Android 14+ may refuse to restart a
  location service from the background.
- [ ] Battery optimisation / Doze may delay uploads with the screen off. Ask to exempt the app from battery
  optimisation?
- [ ] GPS: one point every 2 s, high accuracy. Battery impact over a long ride?
- [ ] The ride screen uses 25 to 45 % of a CPU core on the emulator while it is shown (the pulsing ring is an
  endless animation, redrawn at every frame), and 0 % with the screen off or the app in the background. Matters
  only if the screen stays on during a ride (phone on the handlebar): then make the animation sparser (a pulse
  every few seconds).

## Partly answered

- [ ] If the app is killed and Android does not restart the service, the ride stays open on the server, and
  starting a new ride creates a new one. Since US10 the server ends it 12 h after its start; resuming it is US22.
- [ ] minSdk 29 (Android 10): fine on the Honor Magic6 Pro; to check on the second cyclist's phone.
- [ ] The app is in French only (like the tracking page). An English version would only need
  `values-en/strings.xml`, if ever needed.
