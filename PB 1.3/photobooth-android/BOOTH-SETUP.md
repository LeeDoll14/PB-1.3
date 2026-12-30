# 📸 Photobooth: Setup Guide

**What's in this folder**

| File | What it is |
|---|---|
| `index.html` | The whole booth app: front page, camera, editing, QR, and admin |
| `Code.gs` | The Google Apps Script that saves photos to your Google Drive |
| `templates/` | Frame template guides (300 DPI) to design your own borders |

---

## 1. Put the booth online (5 min)

Browsers only allow camera access on **https://** pages, so host `index.html` on a free static host:

- **Netlify Drop (easiest):** go to app.netlify.com/drop and drag this folder onto the page. You get an https link right away.
- **GitHub Pages:** create a repository, upload `index.html`, then turn on Settings → Pages.

On the tablet, open the link in **Chrome** (Android) or **Safari** (iPad), then **Add to Home Screen** so it opens like an app.

## 2. Connect Google Drive (10 min, one time only)

1. Go to **script.google.com** → **New project**.
2. Delete the sample code and paste in everything from `Code.gs`.
3. Change `SECRET` at the top to your own random text, like `ana-booth-7731`.
4. Select the `authorize` function and click **▶ Run**, then approve the Drive permissions. Google will warn that the app is unverified, which is normal for your own script: choose **Advanced → Go to project**.
5. Click **Deploy → New deployment → ⚙ → Web app**:
   - Execute as: **Me**
   - Who has access: **Anyone**
6. Click **Deploy** and copy the **Web app URL** (it ends in `/exec`).
7. On the booth, open Admin → **Sharing**, paste the URL and your secret, then tap **Test connection**.

If you change the script later, use **Deploy → Manage deployments → ✏ Edit → New version**, so the URL stays the same.

**What it creates in your Drive**
```
Photobooth/
  <Event name>/
    Public/    ← event gallery, shared with anyone who has the link
    Private/   ← your backup copy, not shared
```
- **Add to event gallery** saves the photo to *Public*.
- Otherwise the photo goes to *Private*.
- **Get my photo** shares only that one photo's link, which is what the QR code opens.

## 3. Open the admin page

- On the front page, **press and hold the curved tab on the right edge for 3 seconds**.
- Enter the PIN. The default is **1234**, so change it right away in **Hardware → PIN**.

## 4. Connect the OBSBOT Tiny 4K

1. Plug it into the tablet. A **powered USB-C hub** is strongly recommended, because the camera's motors draw a lot of power.
2. Go to Admin → **Hardware → 🔍 Detect cameras** and choose the OBSBOT.
3. Tap **▶ Test camera**.
4. Start with **1080p**. 4K is heavy on tablets.
5. Tip: in the OBSBOT app, turn off gesture control and lock the framing before the event.

If the OBSBOT doesn't appear in the list, the tablet's browser doesn't support USB cameras. Use a laptop or mini PC running the booth instead, with the tablet as the screen.

## 5. Before each event

1. **Events → ＋ New event**, or **Duplicate** a past one.
2. **Front page:** title, date, colors, fonts, background, logo, and event stickers.
3. **Frames:** pick which borders to offer and the default. Set the motif colors, or add your own frame set.
4. **Session:** layouts, countdown, camera framing, retake and timers.
5. **Sharing:** guest choices and defaults. Use **Event gallery QR** for a printable table card.
6. **Events tab:** copy the **booth link** and open it on the tablet. A refresh always returns to this event.

## 6. Designing your own frames

Use the guides in `templates/`. Export a **PNG with transparent photo windows**:

| Layout | Trim size | With bleed |
|---|---|---|
| Classic strip (4) / Trio strip (3) | 600×1800 | 676×1876 |
| Grid 2×2 / Duo | 1200×1800 | 1276×1876 |
| Single | 1800×1200 | 1876×1276 |

Either size works, because bleed is trimmed automatically. Upload frames in **Frames → Your frame sets** (one PNG per layout).
The **branding area** (the bottom band) is protected, so guest stickers can't cover it.

## Good to know

- **Settings and photos are saved on the device.** To move an event to another tablet, use **Events → Export**, then **Import** on the other device.
- **No internet?** Photos are saved on the booth and upload automatically when the connection returns. Guests get a photo code to ask staff with.
- Use **Gallery** to search by code, re-download photos, show a photo's QR again, or move a private photo into the event gallery.
- **Auto-center on faces** only works in browsers with face detection (some Chrome builds). Otherwise photos start centered.
- Google Fonts need internet the first time they load.
- **Printing:** turn on Hardware → Print button. Strips print 2-up on 4×6 paper.
