package com.ecumonitor.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.Manifest;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Collections;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    WebView w;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (android.os.Build.VERSION.SDK_INT >= 28)
            getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        w = new WebView(this);
        w.setBackgroundColor(0xFF07080B);
        setContentView(w);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return open(r.getUrl());
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView v, boolean d, boolean u, Message m) {
                WebView t = new WebView(MainActivity.this);
                t.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView x, WebResourceRequest r) {
                        open(r.getUrl());
                        return true;
                    }
                });
                ((WebView.WebViewTransport) m.obj).setWebView(t);
                m.sendToTarget();
                return true;
            }
        });
        w.loadUrl("file:///android_asset/index.html");
        startGps();
    }

    // ---- real GPS from the phone, pushed into the page ----
    LocationManager lm; boolean gpsOn = false;
    void js(final String s) { if (w != null) w.post(new Runnable() { public void run() { w.evaluateJavascript(s, null); } }); }
    final LocationListener locL = new LocationListener() {
        public void onLocationChanged(Location l) {
            js("ECU.gps({lat:" + l.getLatitude() + ",lon:" + l.getLongitude() + ",spd:" + (l.hasSpeed() ? l.getSpeed() * 3.6 : 0)
                + ",hdg:" + (l.hasBearing() ? l.getBearing() : -1) + ",alt:" + (l.hasAltitude() ? l.getAltitude() : 0)
                + ",acc:" + (l.hasAccuracy() ? l.getAccuracy() : 999) + "})");
        }
        public void onProviderEnabled(String p) {}
        public void onProviderDisabled(String p) {}
        public void onStatusChanged(String p, int s, Bundle b) {}
    };
    final GnssStatus.Callback gnss = new GnssStatus.Callback() {
        @Override public void onSatelliteStatusChanged(GnssStatus s) {
            int used = 0; ArrayList<Integer> cn = new ArrayList<Integer>();
            for (int i = 0; i < s.getSatelliteCount(); i++) if (s.usedInFix(i)) { used++; cn.add((int) s.getCn0DbHz(i)); }
            Collections.sort(cn, Collections.reverseOrder());
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < cn.size() && i < 12; i++) b.append(i > 0 ? "," : "").append(cn.get(i));
            js("ECU.sat(" + used + "," + b + "])");
        }
    };
    void startGps() {
        if (gpsOn) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            return;
        }
        try {
            lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, locL);
            lm.registerGnssStatusCallback(gnss, new Handler(Looper.getMainLooper()));
            gpsOn = true;
        } catch (Exception e) { }
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { startGps(); }
    @Override protected void onDestroy() {
        super.onDestroy();
        if (lm != null) { try { lm.removeUpdates(locL); lm.unregisterGnssStatusCallback(gnss); } catch (Exception e) { } }
    }

    // Links to Google Maps (and any web link) open in the phone's own app
    boolean open(Uri u) {
        if ("file".equals(u.getScheme())) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
        return true;
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) w.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    // Back closes the admin screens first; otherwise the app goes to background
    @Override public void onBackPressed() {
        w.evaluateJavascript("window.ECUback?ECUback():false", new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if (!"true".equals(v)) moveTaskToBack(true); }
        });
    }
}
