# 📸 Photobooth: Android app (APK)

This app wraps the booth in a full-screen kiosk app. The booth page is **bundled inside the APK** and served from a built-in secure address (`https://appassets.androidplatform.net`), so the camera works with **no web hosting and no https setup**.

What the app adds:
- Asks for camera permission once, then stays fullscreen with the screen kept awake. The back button returns to the front page instead of closing the app.
- Admin **⬇ Download** saves photos to `Pictures/Photobooth`, and event exports go to `Download/Photobooth`.
- The **🖨️ Print** button uses Android printing (4×6).
- Google Drive uploads and Google Fonts still use the internet as usual.

---

## Option A: Build it online with GitHub (no installs, about 10 min)

1. Create a free account at github.com, then click **New repository** (Private is fine) → **Create**.
2. Click **uploading an existing file** and drag in **everything inside this folder**, including the hidden `.github` folder and the `gradle` folder. Then click **Commit changes**.
   - If your file manager hides `.github`, turn on "show hidden files," or create the file `.github/workflows/build-apk.yml` on GitHub with **Add file → Create new file** and paste in its contents.
3. Open the **Actions** tab. The **Build APK** job runs automatically and takes about 3–5 minutes.
4. When it shows a green ✓, click the run → **Artifacts → photobooth-apk** to download a zip that contains `app-debug.apk`.

## Option B: Build it on your PC with Android Studio

1. Install **Android Studio** from developer.android.com/studio.
2. **File → Open** this folder, then wait for "Gradle sync" to finish (the first time downloads tools).
3. Go to **Build → Build App Bundle(s) / APK(s) → Build APK(s)**, then click **locate** in the popup.
   - The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Installing on the tablet

1. Copy `app-debug.apk` to the tablet (USB, Google Drive or Messenger all work) and tap it.
2. Allow **"Install unknown apps"** for the app you opened it from when asked.
3. Open **Photobooth** and allow camera access.

## Updating the booth later

Upload the new files to the same GitHub repository and let **Build APK** run again.

**Updating from the first version (1.0) to 1.1:** 1.0 was signed with a temporary key, so Android won't install 1.1 over it. In the old app, use **Admin → Events → Export** (and **Gallery → Download all** if you want the photos), uninstall it, install 1.1, then **Import**. After that, new versions install over the old one and keep your data.

## New in 1.4

- **Live preview start:** guests see themselves inside the frame, then **Tap to start** or **Back**. Events with one layout show it too.
- **Retake:** guests can redo the photos they tap, once, within 20 seconds (Admin → Session → Retake stage).
- **Centering:** arrows move the photo and a wheel zooms it.
- **Camera framing:** Admin → Session → Camera framing. Tap **Show camera**, zoom with the wheel, then move the bright area with the arrows. Saved for each event.
- **Filters:** one photo at a time, or tick **Apply to all photos**.
- **File names:** `EventName_012_CODE.jpg` in Google Drive and on the tablet. The number counts up for each event on each tablet.

## OBSBOT (USB camera)

1. Plug the OBSBOT into the tablet, then open the app.
2. **Admin → Hardware → Detect cameras**, then choose **USB: OBSBOT …**.
3. Tap **Test camera**. Allow the Camera and microphone prompts, and tap **OK** on the USB pop-up.
4. Start with 1080p. If the preview is choppy, use 720p.

The booth doesn't record sound. Android asks for the microphone because the webcam has one.

## Printing

In **Admin → Hardware**, turn on **Print button** and set the presets (paper size, copies, fill or fit, two strips side by side). **Test print** opens Android's print screen, where you choose the printer.
Your printer needs its Android print service app installed. Whether it works over a USB cable depends on the printer.
