# TV Capture Studio (prototype source project)

A Wi-Fi screen-capture prototype for a TCL Google TV running Android 11 and a Windows 11 laptop. It uses Android's MediaProjection consent dialog on the TV, then sends JPEG frames over the local Wi-Fi network to a Python receiver on Windows.

## Important limitations

- This is a prototype source project, not a prebuilt or tested APK/EXE. Build the Android APK with Android Studio and run the Windows receiver with Python.
- The TV must allow the app to be installed (sideloaded) and must support Android MediaProjection screen capture. Some TV firmware may block or limit it.
- Android will show a screen-sharing permission prompt. Accept it on the TV.
- Protected video/DRM apps may show a black screen. This tool is for capturing normal UI, settings, and apps that permit screen capture.
- TV and laptop must be on the same local Wi-Fi network. Guest Wi-Fi or router client isolation must be disabled.
- Initial prototype streams JPEG at about 11 fps, 1280 px maximum width, quality 55. It is not a low-latency 1080p encoder.
- The Windows receiver listens on TCP port 8765. Allow Python through Windows Firewall on private networks only.

## Windows 11 setup

1. Install Python 3.10 or newer from https://www.python.org/downloads/ (enable Add Python to PATH).
2. Open Command Prompt in the `windows` folder.
3. Run:

   ```bat
   py -m pip install -r requirements.txt
   py receiver.py
   ```

4. Find the laptop IPv4 address: open another Command Prompt and run `ipconfig`. Use the IPv4 address for the Wi-Fi adapter, for example `192.168.1.25`.
5. If Windows Firewall asks, allow Python on **Private networks** only.

## Build the Android TV APK

1. Install Android Studio on Windows: https://developer.android.com/studio
2. Open the `android` folder as a project.
3. Let Android Studio install the required Android SDK and Gradle components.
4. Select Build > Build Bundle(s) / APK(s) > Build APK(s).
5. The debug APK will normally be at `android/app/build/outputs/apk/debug/app-debug.apk`.
6. Copy the APK to the TV and install it using a trusted file manager/Downloader method. Enable installation from that source if Android asks.

## Use

1. Start `py receiver.py` on the laptop.
2. On Windows, find the laptop's Wi-Fi IPv4 address using `ipconfig`.
3. Open TV Capture Studio on the TV and enter the laptop IPv4 address.
4. Select Start wireless capture and accept Android's screen-capture permission prompt.
5. The live preview should appear on Windows.
6. Press `R` in the preview window to start/stop MP4 recording. Press `Q` to quit.

## Troubleshooting

- No connection: verify same Wi-Fi, correct laptop IPv4, and Windows Firewall access to TCP 8765.
- Permission rejected: accept the TV's Android screen-sharing prompt.
- App cannot be installed: the TV firmware or package installer may reject this prototype; do not bypass security warnings from unknown sources.
- Black/blank image: the TV may block MediaProjection or the selected content may use protected video surfaces.
- Stuttering: close other apps and use a 5 GHz Wi-Fi network if available.
