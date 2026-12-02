# PROJECT STARK — Mission 01

Mobile-first holographic hand-control prototype for Android.

Mission 01 goals: camera-based hand tracking, pinch-to-resize, hand movement to rotate a virtual hologram, and two-hand spread gestures to animate explode/reassemble states.

This is a browser prototype, not an APK. Camera access requires HTTPS (GitHub Pages) and first launch requires an internet connection for the hand-tracking library.


## Mission 03 — Multi-angle object capture

The web app now includes a guided rear-camera capture flow at `capture.html`.
It guides the user through 12 viewpoints and exports the captured JPEG images plus capture metadata as a ZIP package.

**Important limitation:** this mission prepares a multi-view image set; it does not yet reconstruct a 3D mesh. A photogrammetry/3D reconstruction engine must process the exported image set before the resulting model can be loaded into the gesture-controlled Three.js viewer. A single photo cannot reveal unseen surfaces accurately. The Android WebView wrapper loads the GitHub Pages web app, so the capture page is available through the live web experience when deployed.
