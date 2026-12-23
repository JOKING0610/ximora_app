package com.joking.jstudio_app.device.root;

import android.os.ParcelFileDescriptor;
import android.view.Surface;

interface IRootDevice {
    void enableNodeService();
    int createDisplay(in Surface surface);
    void releaseDisplay(int displayId);
    String launchApp(int displayId, String packageName);
    void gesture(int displayId, int x1, int y1, int x2, int y2, int durationMs);
    void pressKey(int displayId, int keyCode);
    ParcelFileDescriptor captureMain();
    long clearPackageCache(String packageName);
}
