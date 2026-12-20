# TV Capture Studio — lightweight browser receiver

This adds a browser dashboard to the existing TCL Android TV screen-capture prototype. The Windows receiver uses only Python's standard library; no Android Studio or OpenCV is needed on the laptop.

## Important: what this does and does not do

- The browser page displays incoming frames and records them as WebM using the browser's MediaRecorder API.
- The TV still needs the companion Android app (`android/`) to request Android's screen-capture permission and send frames over Wi-Fi. A website on the laptop cannot capture the TV by itself.
- Google Cast built into the TV is not a reverse TV-to-laptop screen stream.
- Protected/DRM video may appear black. TV firmware may reject MediaProjection or sideloaded apps.
- This is prototype source code, not a prebuilt or tested APK.

## Laptop setup (Windows 11)

1. Install Python 3.10+ from https://www.python.org/downloads/ and select **Add Python to PATH**.
2. Extract this project ZIP.
3. Open Command Prompt in `TV-Capture-Studio/windows`.
4. Run `py web_receiver.py`.
5. If Windows Firewall asks, allow Python on **Private networks only**.
6. Open Chrome and visit `http://localhost:8780`.
7. Find your laptop's Wi-Fi IPv4 address with `ipconfig`.

## TV setup

1. Build/install the companion APK from `android/` using a trusted Android build environment.
2. Keep the TV and laptop on the same Wi-Fi network (not guest Wi-Fi).
3. Open TV Capture Studio on the TV, enter the laptop IPv4 address, and use port 8765.
4. Start capture and accept Android's screen-sharing prompt.
5. The browser page should show the TV image. Press **Start recording** then **Stop recording** to download a WebM file.

## Why no prebuilt APK is included

An Android APK must be compiled and tested against the TV's firmware. This environment has not verified a working APK or the TV's MediaProjection support, so the project does not claim that installation or capture is guaranteed.
