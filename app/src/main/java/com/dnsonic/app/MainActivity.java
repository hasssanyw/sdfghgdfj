package com.dnsonic.app;

import android.app.Activity;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int REQ_DNS_VPN = 901;
    private String pendingDnsIp = "";
    private WebView web;
    private final ExecutorService pool = Executors.newFixedThreadPool(10);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff101216);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setNavigationBarColor(0xff101216);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setVerticalScrollBarEnabled(true);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        setContentView(web);
        web.requestFocus();
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_DNS_VPN) return;
        if (resultCode == RESULT_OK && !pendingDnsIp.isEmpty()) {
            Intent service = new Intent(this, DnsVpnService.class);
            service.setAction(DnsVpnService.ACTION_START);
            service.putExtra(DnsVpnService.EXTRA_DNS, pendingDnsIp);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            js("window.dnsVpnStateCb(true," + JSONObject.quote(pendingDnsIp) + ",null)");
        } else {
            js("window.dnsVpnStateCb(false,''," + JSONObject.quote("VPN permission was not granted") + ")");
        }
        pendingDnsIp = "";
    }

    private void js(String script) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(script, null); });
    }

    private long dnsQuery(String ip) {
        try {
            byte[] query = new byte[29];
            int id = (int) (System.nanoTime() & 0xffff);
            query[0] = (byte) (id >> 8); query[1] = (byte) id;
            query[2] = 1; query[5] = 1;
            int p = 12;
            for (String part : "example.com".split("\\.")) {
                byte[] label = part.getBytes("US-ASCII");
                query[p++] = (byte) label.length;
                for (byte value : label) query[p++] = value;
            }
            query[p++] = 0; query[p++] = 0; query[p++] = 1; query[p++] = 0; query[p] = 1;
            byte[] buffer = new byte[1500];
            long start = System.nanoTime();
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.setSoTimeout(2500);
                socket.send(new DatagramPacket(query, query.length, InetAddress.getByName(ip), 53));
                DatagramPacket response = new DatagramPacket(buffer, buffer.length);
                socket.receive(response);
                if (response.getLength() < 12 || buffer[0] != query[0] || buffer[1] != query[1]) return -1;
                int flags = ((buffer[2] & 255) << 8) | (buffer[3] & 255);
                if ((flags & 0x8000) == 0 || (flags & 15) != 0) return -1;
                return (System.nanoTime() - start) / 1_000_000;
            }
        } catch (Exception ignored) { return -1; }
    }

    private class Bridge {
        @JavascriptInterface public void setAppTheme(String theme) {
            runOnUiThread(() -> {
                boolean light = "light".equalsIgnoreCase(theme);
                int flags = getWindow().getDecorView().getSystemUiVisibility();
                int lightFlags = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                if (light) {
                    getWindow().setStatusBarColor(0xffe2eaf4);
                    getWindow().setNavigationBarColor(0xffe2eaf4);
                    getWindow().getDecorView().setSystemUiVisibility(flags | lightFlags);
                } else {
                    getWindow().setStatusBarColor(0xff101216);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    getWindow().setNavigationBarColor(0xff101216);
                    getWindow().getDecorView().setSystemUiVisibility(flags & ~lightFlags);
                }
            });
        }

        @JavascriptInterface public void testDns(String ip) {
            pool.execute(() -> js("window.dnsCb(" + JSONObject.quote(ip) + "," + dnsQuery(ip) + ")"));
        }
        @JavascriptInterface public void testDnsSingle(String ip) {
            pool.execute(() -> js("window.dnsSingleCb(" + JSONObject.quote(ip) + "," + dnsQuery(ip) + ")"));
        }
        @JavascriptInterface public void getCurrentDns() {
            pool.execute(() -> {
                String found = "";
                try {
                    ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                    if (cm != null) {
                        Network active = cm.getActiveNetwork();
                        LinkProperties properties = active == null ? null : cm.getLinkProperties(active);
                        if (properties != null) for (InetAddress address : properties.getDnsServers()) {
                            String candidate = address.getHostAddress();
                            if (candidate != null && candidate.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) { found = candidate; break; }
                        }
                    }
                } catch (Exception ignored) { }
                js("window.currentDnsCb(" + JSONObject.quote(found) + ")");
            });
        }
        @JavascriptInterface public void requestDnsVpn(String ip) {
            runOnUiThread(() -> {
                if (!validIPv4(ip)) { js("window.dnsVpnStateCb(false,'','Invalid DNS IP')"); return; }
                pendingDnsIp = ip;
                Intent prepare = VpnService.prepare(MainActivity.this);
                if (prepare != null) startActivityForResult(prepare, REQ_DNS_VPN);
                else onActivityResult(REQ_DNS_VPN, RESULT_OK, null);
            });
        }
        @JavascriptInterface public void stopDnsVpn() {
            runOnUiThread(() -> {
                Intent service = new Intent(MainActivity.this, DnsVpnService.class);
                service.setAction(DnsVpnService.ACTION_STOP);
                startService(service);
                js("window.dnsVpnStateCb(false,'',null)");
            });
        }
        @JavascriptInterface public void getDnsVpnState() {
            js("window.dnsVpnStateCb(" + DnsVpnService.active + "," + JSONObject.quote(DnsVpnService.activeDns) + ",null)");
        }
    }

    private boolean validIPv4(String ip) {
        if (ip == null || !ip.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) return false;
        try { for (String part : ip.split("\\.")) if (Integer.parseInt(part) > 255) return false; return true; }
        catch (Exception ignored) { return false; }
    }

    @Override public void onBackPressed() {
        if (web != null) {
            web.evaluateJavascript("(function(){var m=document.querySelector('.dns-modal.open');if(m){m.classList.remove('open');return 'handled';}return 'exit';})()", value -> {
                if (value == null || !value.contains("handled")) MainActivity.super.onBackPressed();
            });
        } else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        pool.shutdownNow();
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
