package com.photobooth.app;

import android.Manifest;
import android.app.Activity;
import com.serenegiant.utils.UVCUtils;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;

/**
 * Photobooth kiosk wrapper.
 * The booth page is bundled inside the APK (assets/www) and served from
 * https://appassets.androidplatform.net/ — a secure origin, so the camera works
 * without hosting the page anywhere.
 */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final int REQ_CAMERA = 11;
    private static final int REQ_FILE = 12;

    private WebView web;
    private WebView printView; // kept so it isn't garbage-collected while printing
    private PermissionRequest pendingPermission;
    private ValueCallback<Uri[]> fileCallback;
    private UsbCam usb;
    private Runnable afterCameraPermission;
    private static final int REQ_USB_CAMERA = 13;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        UVCUtils.init(getApplication());
        usb = new UsbCam(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        setContentView(web);
        hideSystemUi();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        WebView.setWebContentsDebuggingEnabled(true);

        web.addJavascriptInterface(new Bridge(), "AndroidBridge");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!HOST.equals(u.getHost())) return null; // internet requests (fonts, Google Drive) go out normally
                String path = u.getPath();
                if (path == null || path.equals("/") || path.isEmpty()) path = "/index.html";
                if (path.equals("/uvc/frame.jpg")) {
                    byte[] jpg = usb.jpeg();
                    HashMap<String, String> h = new HashMap<>();
                    h.put("Cache-Control", "no-store");
                    if (jpg == null) return new WebResourceResponse("text/plain", "utf-8", 503, "No frame yet", h, new ByteArrayInputStream(new byte[0]));
                    return new WebResourceResponse("image/jpeg", null, 200, "OK", h, new ByteArrayInputStream(jpg));
                }
                try {
                    InputStream in = getAssets().open("www" + path);
                    HashMap<String, String> headers = new HashMap<>();
                    headers.put("Cache-Control", "no-cache");
                    return new WebResourceResponse(mime(path), "utf-8", 200, "OK", headers, in);
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                            new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException ignored) { }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    if (hasCamera()) {
                        request.grant(request.getResources());
                    } else {
                        if (pendingPermission != null) pendingPermission.deny();
                        pendingPermission = request;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                String[] types = params.getAcceptTypes();
                if (types != null && types.length > 0 && types[0] != null && types[0].startsWith("image")) i.setType("image/*");
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(i, "Choose file"), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(START_URL);
    }

    private boolean hasCamera() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    /** Android only allows USB access to a camera once the app holds the Camera permission. */
    private void startUsbCamera(final int w, final int h) {
        Runnable go = () -> usb.start(w, h);
        if (hasCamera()) { go.run(); return; }
        afterCameraPermission = go;
        requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, REQ_USB_CAMERA);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_USB_CAMERA && afterCameraPermission != null) {
            if (hasCamera()) afterCameraPermission.run();
            else toast("Camera permission is needed for the USB camera");
            afterCameraPermission = null;
        }
        if (requestCode == REQ_CAMERA && pendingPermission != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) pendingPermission.grant(pendingPermission.getResources());
            else {
                pendingPermission.deny();
                toast("Camera permission is needed for the photobooth");
            }
            pendingPermission = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE || fileCallback == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                result = new Uri[n];
                for (int k = 0; k < n; k++) result[k] = data.getClipData().getItemAt(k).getUri();
            } else if (data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
        }
        fileCallback.onReceiveValue(result);
        fileCallback = null;
    }

    /** Called from the page as window.AndroidBridge */
    private class Bridge {
        @JavascriptInterface
        public boolean isApp() { return true; }

        @JavascriptInterface
        public boolean saveFile(String name, String dataUrl) {
            try {
                int comma = dataUrl.indexOf(',');
                String meta = dataUrl.substring(5, comma); // after "data:"
                String mimeType = meta.split(";")[0];
                byte[] bytes = meta.endsWith(";base64")
                        ? Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
                        : Uri.decode(dataUrl.substring(comma + 1)).getBytes("UTF-8");
                String where = saveBytes(name, mimeType, bytes);
                toast("Saved to " + where);
                return true;
            } catch (Exception e) {
                toast("Could not save: " + e.getMessage());
                return false;
            }
        }

        @JavascriptInterface
        public void printImage(final String dataUrl, final int widthMils, final int heightMils, final int copies, final boolean fill) {
            runOnUiThread(() -> doPrint(dataUrl, widthMils, heightMils, copies, fill));
        }

        @JavascriptInterface
        public String usbName() { return usb.name(); }

        @JavascriptInterface
        public String usbStatus() { return usb.status(); }

        @JavascriptInterface
        public void usbStart(final int w, final int h) { runOnUiThread(() -> startUsbCamera(w, h)); }

        @JavascriptInterface
        public void usbStop() { runOnUiThread(() -> usb.stop()); }
    }

    private String saveBytes(String name, String mimeType, byte[] bytes) throws IOException {
        boolean image = mimeType.startsWith("image/");
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            String rel = (image ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS) + "/Photobooth";
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
            Uri collection = image ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI : MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            Uri item = getContentResolver().insert(collection, v);
            if (item == null) throw new IOException("storage unavailable");
            try (OutputStream out = getContentResolver().openOutputStream(item)) {
                if (out == null) throw new IOException("storage unavailable");
                out.write(bytes);
            }
            return rel;
        } else {
            File dir = new File(getExternalFilesDir(null), "Photobooth");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("cannot create folder");
            try (FileOutputStream out = new FileOutputStream(new File(dir, name))) { out.write(bytes); }
            return dir.getAbsolutePath();
        }
    }

    /** Paper size is in thousandths of an inch. */
    private void doPrint(String dataUrl, int widthMils, int heightMils, int copies, boolean fill) {
        final int w = Math.max(1000, widthMils), h = Math.max(1000, heightMils);
        printView = new WebView(this);
        printView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                PrintDocumentAdapter adapter = view.createPrintDocumentAdapter("Photobooth");
                PrintAttributes attrs = new PrintAttributes.Builder()
                        .setMediaSize(new PrintAttributes.MediaSize("PB_" + w + "x" + h, "Photobooth paper", w, h))
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build();
                pm.print("Photobooth", adapter, attrs);
            }
        });
        String size = (w / 1000.0) + "in " + (h / 1000.0) + "in";
        String page = "<div><img src=\"" + dataUrl + "\"></div>";
        StringBuilder pages = new StringBuilder();
        for (int i = 0; i < Math.max(1, Math.min(copies, 10)); i++) pages.append(page);
        String html = "<!DOCTYPE html><html><head><style>@page{size:" + size + ";margin:0}html,body{margin:0}"
                + "div{width:" + (w / 1000.0) + "in;height:" + (h / 1000.0 - 0.01) + "in;overflow:hidden;break-after:page}"
                + "div:last-child{break-after:auto}img{width:100%;height:100%;display:block;object-fit:" + (fill ? "cover" : "contain") + "}"
                + "</style></head><body>" + pages + "</body></html>";
        printView.loadDataWithBaseURL("https://" + HOST + "/", html, "text/html", "utf-8", null);
    }

    private static String mime(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".ttf")) return "font/ttf";
        return "application/octet-stream";
    }

    private void toast(final String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
    }

    @SuppressWarnings("deprecation")
    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Kiosk: the back button never leaves the booth.
        web.evaluateJavascript("typeof goAttract==='function' && !document.querySelector('#admin.show') && goAttract()", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onPause() { super.onPause(); web.onPause(); }

    @Override
    protected void onResume() { super.onResume(); web.onResume(); hideSystemUi(); }

    @Override
    protected void onDestroy() {
        if (usb != null) usb.stop();
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
