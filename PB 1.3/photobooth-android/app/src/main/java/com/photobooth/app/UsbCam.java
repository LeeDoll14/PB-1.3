package com.photobooth.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.util.Log;

import com.herohan.uvcapp.CameraException;
import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.serenegiant.usb.Size;
import com.serenegiant.usb.UVCCamera;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * USB (UVC) webcam support, e.g. OBSBOT, using the UVCAndroid library.
 * The newest frame is kept in memory and handed to the booth page as a JPEG.
 */
class UsbCam {
    private static final String TAG = "UsbCam";

    private final Context context;
    private ICameraHelper helper;
    private int wantW = 1920, wantH = 1080;

    private final Object lock = new Object();
    private byte[] rgba;          // newest frame, RGBA
    private int frameW, frameH;
    private long frameNo, encodedNo = -1;
    private byte[] jpeg;
    private Bitmap bitmap;
    private volatile String status = "idle";

    UsbCam(Context context) { this.context = context; }

    /** True when a USB video device is plugged in. */
    boolean isPresent() { return find() != null; }

    String name() {
        UsbDevice d = find();
        if (d == null) return "";
        String n = null;
        try { n = d.getProductName(); } catch (SecurityException ignored) { }
        return n == null || n.isEmpty() ? "USB camera" : n;
    }

    String status() { return status; }

    private UsbDevice find() {
        UsbManager m = (UsbManager) context.getSystemService(Context.USB_SERVICE);
        if (m == null) return null;
        for (UsbDevice d : m.getDeviceList().values()) {
            if (d.getDeviceClass() == UsbConstants.USB_CLASS_VIDEO) return d;
            for (int i = 0; i < d.getInterfaceCount(); i++) {
                if (d.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_VIDEO) return d;
            }
        }
        return null;
    }

    /** Must be called on the main thread, after the Android camera permission is granted. */
    void start(int width, int height) {
        stop();
        wantW = width;
        wantH = height;
        final UsbDevice device = find();
        if (device == null) { status = "error: no USB camera plugged in"; return; }
        status = "starting";
        final ICameraHelper h = new CameraHelper();
        helper = h;
        h.setStateCallback(new ICameraHelper.StateCallback() {
            private boolean selected;

            @Override public void onAttach(UsbDevice d) {
                if (!selected && d.getDeviceId() == device.getDeviceId()) {
                    selected = true;
                    h.selectDevice(d);   // shows Android's "allow USB device" pop-up
                }
            }
            @Override public void onDeviceOpen(UsbDevice d, boolean first) { h.openCamera(); }
            @Override public void onCameraOpen(UsbDevice d) {
                try {
                    Size best = pick(h.getSupportedSizeList());
                    if (best != null) h.setPreviewSize(best);
                    h.startPreview();
                    final Size size = best != null ? best : h.getPreviewSize();
                    if (size == null) { status = "error: camera reported no video size"; return; }
                    h.setFrameCallback(frame -> onFrame(frame, size.width, size.height), UVCCamera.PIXEL_FORMAT_RGBX);
                } catch (Exception e) {
                    Log.e(TAG, "open", e);
                    status = "error: " + e.getMessage();
                }
            }
            @Override public void onCameraClose(UsbDevice d) { }
            @Override public void onDeviceClose(UsbDevice d) { }
            @Override public void onDetach(UsbDevice d) { status = "error: USB camera was unplugged"; }
            @Override public void onCancel(UsbDevice d) { status = "error: USB permission was not allowed"; }
            @Override public void onError(UsbDevice d, CameraException e) {
                status = "error: the camera is busy or not responding. Unplug it and plug it back in";
            }
        });
    }

    /** Closest to the requested size, preferring MJPEG and the right shape. */
    private Size pick(List<Size> sizes) {
        if (sizes == null) return null;
        Size best = null;
        long bestScore = Long.MAX_VALUE;
        for (Size s : sizes) {
            long score = Math.abs((long) s.width * s.height - (long) wantW * wantH);
            if (Math.abs((double) s.width / s.height - (double) wantW / wantH) > 0.05) score += 10_000_000L;
            if (s.type != UVCCamera.UVC_VS_FRAME_MJPEG) score += 20_000_000L;
            if (score < bestScore) { bestScore = score; best = s; }
        }
        return best;
    }

    private void onFrame(ByteBuffer frame, int w, int h) {
        int n = w * h * 4;
        if (frame.remaining() < n) return;
        synchronized (lock) {
            if (rgba == null || rgba.length != n) rgba = new byte[n];
            frame.get(rgba, 0, n);
            frameW = w;
            frameH = h;
            frameNo++;
        }
        status = "live";
    }

    /** Newest frame as JPEG, or null if nothing has arrived yet. Called off the main thread. */
    byte[] jpeg() {
        synchronized (lock) {
            if (rgba == null || frameNo == 0) return null;
            if (encodedNo != frameNo) {
                if (bitmap == null || bitmap.getWidth() != frameW || bitmap.getHeight() != frameH) {
                    bitmap = Bitmap.createBitmap(frameW, frameH, Bitmap.Config.ARGB_8888);
                }
                bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(rgba));
                bitmap.setHasAlpha(false);
                ByteArrayOutputStream out = new ByteArrayOutputStream(frameW * frameH / 4);
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
                jpeg = out.toByteArray();
                encodedNo = frameNo;
            }
            return jpeg;
        }
    }

    /** Must be called on the main thread. */
    void stop() {
        ICameraHelper h = helper;
        helper = null;
        if (h != null) {
            try { h.release(); } catch (Exception e) { Log.w(TAG, "release", e); }
        }
        synchronized (lock) {
            rgba = null;
            jpeg = null;
            frameNo = 0;
            encodedNo = -1;
        }
        status = "idle";
    }
}
