# PROJECT STARK — Mission 01

Mobile-first holographic hand-control prototype for Android.

Mission 01 goals: camera-based hand tracking, pinch-to-resize, hand movement to rotate a virtual hologram, and two-hand spread gestures to animate explode/reassemble states.

This is a browser prototype, not an APK. Camera access requires HTTPS (GitHub Pages) and first launch requires an internet connection for the hand-tracking library.


## Mission 03 — Multi-angle object capture

The web app now includes a guided rear-camera capture flow at `capture.html`.
It guides the user through 12 viewpoints and exports the captured JPEG images plus capture metadata as a ZIP package.

**Important limitation:** this mission prepares a multi-view image set; it does not yet reconstruct a 3D mesh. A photogrammetry/3D reconstruction engine must process the exported image set before the resulting model can be loaded into the gesture-controlled Three.js viewer. A single photo cannot reveal unseen surfaces accurately. The Android WebView wrapper loads the GitHub Pages web app, so the capture page is available through the live web experience when deployed.


## Mission 04 — Load reconstructed 3D models

The hologram viewer now accepts local `.glb` and `.gltf` files using Three.js GLTFLoader. Use **LOAD 3D MODEL** on the home screen. Imported models replace the demo object and can be rotated with one-hand tracking and scaled with the pinch gesture. Two-hand spread animates mesh parts outward where the imported model has separable mesh nodes.

For the most reliable phone import, use a self-contained `.glb` file (textures embedded). The importer also accepts a `.gltf` file when you select its companion `.bin` and texture files together.

**Current boundary:** Mission 03 captures and exports multi-angle photos; Mission 04 loads an already reconstructed 3D file. These missions do not yet perform photogrammetry reconstruction on the phone. That requires a reconstruction engine or processing service capable of turning the photo set into a mesh.


## Mission 05 — Reconstruction workflow bridge (experimental)

STARK now includes a guided handoff to WebSfM, a free and open-source browser photogrammetry project. WebSfM processes images locally in the browser (no photo upload), can build dense point clouds and textured meshes, and can export meshes as glTF. It is a beta project and is primarily documented/tested on mapping datasets, so close-range object scans must be treated as experimental.

Phone workflow:
1. Capture overlapping views in STARK and export the ZIP.
2. Extract the ZIP in the phone's Files app.
3. Open the WebSfM reconstruction link from STARK, create a project, and import the extracted photos.
4. Run the image alignment, dense reconstruction and mesh/texture stages; export a glTF mesh.
5. Return to STARK HOLO and use LOAD 3D MODEL. Prefer a self-contained GLB if your export tool offers it; separate-file glTF packages may need all companion files together.

The reconstruction is not yet embedded inside the STARK APK. WebSfM is a separate browser-based engine, is in beta, and large projects may exceed phone memory or GPU limits. Its output should be checked before relying on it. Photos remain on the device when processed in WebSfM.
