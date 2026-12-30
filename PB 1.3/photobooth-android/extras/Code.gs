/**
 * PHOTOBOOTH → GOOGLE DRIVE UPLOADER (Google Apps Script)
 *
 * Folder structure it creates in your Google Drive:
 *   Photobooth/
 *     <Event name>/
 *       Public/    ← shared "anyone with the link can view" (the event gallery)
 *       Private/   ← NOT shared (your backup of guests who kept photos private)
 *
 * Setup: see README.md (Deploy → New deployment → Web app → Execute as: Me, Who has access: Anyone)
 */

// 1) Change this to your own random text, and type the same text into Admin → Sharing → Secret key.
const SECRET = 'change-me-to-something-random';

// 2) Name of the main folder in your My Drive.
const ROOT_FOLDER_NAME = 'Photobooth';

function doGet() {
  return json({ ok: true, msg: 'Photobooth uploader is running. The booth talks to it with POST requests.' });
}

function doPost(e) {
  try {
    const req = JSON.parse(e.postData.contents);
    if (req.secret !== SECRET) return json({ ok: false, error: 'Wrong secret key' });
    switch (req.action) {
      case 'ping': return json({ ok: true, root: ROOT_FOLDER_NAME });
      case 'upload': return json(upload(req));
      case 'move': return json(move(req));
      case 'folders': return json(folders(req));
      default: return json({ ok: false, error: 'Unknown action' });
    }
  } catch (err) {
    return json({ ok: false, error: String(err && err.message || err) });
  }
}

function json(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}

function getOrCreate(parent, name) {
  const it = parent.getFoldersByName(name);
  return it.hasNext() ? it.next() : parent.createFolder(name);
}

/** Finds (or creates once) the Public/Private folders for an event. Remembers them by event id. */
function eventFolders(req) {
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const props = PropertiesService.getScriptProperties();
    const key = 'ev_' + req.eventId;
    const saved = props.getProperty(key);
    if (saved) {
      try {
        const ids = JSON.parse(saved);
        return { event: DriveApp.getFolderById(ids.event), pub: DriveApp.getFolderById(ids.pub), priv: DriveApp.getFolderById(ids.priv) };
      } catch (e) { /* folder was deleted — create again below */ }
    }
    const root = getOrCreate(DriveApp.getRootFolder(), ROOT_FOLDER_NAME);
    const ev = getOrCreate(root, String(req.eventName || 'Event').replace(/[\\/]/g, '-'));
    const pub = getOrCreate(ev, 'Public');
    const priv = getOrCreate(ev, 'Private');
    try { pub.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW); } catch (e) { }
    props.setProperty(key, JSON.stringify({ event: ev.getId(), pub: pub.getId(), priv: priv.getId() }));
    return { event: ev, pub: pub, priv: priv };
  } finally {
    lock.releaseLock();
  }
}

function upload(req) {
  const f = eventFolders(req);
  const blob = Utilities.newBlob(Utilities.base64Decode(req.data), req.mime || 'image/jpeg', req.filename || (req.code + '.jpg'));
  const file = (req.gallery ? f.pub : f.priv).createFile(blob);
  file.setDescription('Photobooth photo code ' + req.code);
  if (req.link) {
    try { file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW); } catch (e) { }
  }
  return {
    ok: true,
    fileId: file.getId(),
    url: req.link ? 'https://drive.google.com/file/d/' + file.getId() + '/view' : '',
    galleryUrl: f.pub.getUrl()
  };
}

function move(req) {
  const f = eventFolders(req);
  DriveApp.getFileById(req.fileId).moveTo(req.toPublic ? f.pub : f.priv);
  return { ok: true };
}

function folders(req) {
  const f = eventFolders(req);
  return { ok: true, galleryUrl: f.pub.getUrl(), eventUrl: f.event.getUrl() };
}

/** Run this once from the editor (▶ Run) to approve Drive permissions. */
function authorize() {
  getOrCreate(DriveApp.getRootFolder(), ROOT_FOLDER_NAME);
}
