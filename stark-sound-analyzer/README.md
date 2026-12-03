# STARK SOUND ANALYZER — Church AV Edition

Mission 01 Android source project.

- Live microphone capture at 44.1 kHz mono
- FFT spectrum visualization
- Peak-frequency estimate
- Low / mid / high band energy
- Relative input level in dBFS
- Simple strong-peak warning heuristic

Accuracy notes: dBFS is not calibrated acoustic dB SPL. The feedback warning is not a guaranteed feedback detector and must not replace proper RTA, gain staging, or safe monitoring practice. Phone microphone processing varies by device.
