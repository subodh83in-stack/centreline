package app.centreline;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.SoftApConfiguration;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** A small Wi-Fi made by the camera phone for the scoring iPhone. It carries no internet, so it uses none of the mobile data. */
final class Hotspot {
  /** Names Android phones give their Wi-Fi and hotspot. The mobile network has other names and is never served. */
  private static final String NEAR = "(s?wlan|ap|softap|br|wifi|eth|rndis|usb|bt).*";
  private final Context context;
  private final Handler ui;
  private final Runnable changed;
  private WifiManager.LocalOnlyHotspotReservation held;
  private boolean on, asking;
  private int fails;
  private String name = "", pass = "", trouble = "";

  Hotspot(Context c, Handler ui, Runnable changed) { context = c.getApplicationContext(); this.ui = ui; this.changed = changed; }

  String name() { return name; }

  String pass() { return pass; }

  /** Why there is no Wi-Fi of our own, for the person holding this phone. Empty when there is one. */
  String trouble() { return trouble; }

  /** What an iPhone's camera reads to join. */
  String join() { return "WIFI:T:WPA;S:" + safe(name) + ";P:" + safe(pass) + ";;"; }

  private static String safe(String s) { return s.replaceAll("([\\\\;,:\"])", "\\\\$1"); }

  void start() { on = true; ask(); }

  void stop() {
    on = false;
    ui.removeCallbacks(again);
    drop();
  }

  private void drop() {
    WifiManager.LocalOnlyHotspotReservation r = held;
    held = null;
    name = pass = "";
    if (r != null) r.close();
  }

  private final Runnable again = this::ask;

  private void ask() {
    if (!on || asking || held != null) return;
    asking = true;
    try {
      context.getSystemService(WifiManager.class).startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback() {
        @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r) {
          asking = false;
          if (!on) { r.close(); return; }
          held = r;
          fails = 0;
          trouble = "";
          read(r);
          changed.run();
        }
        @Override public void onStopped() { asking = false; drop(); failed("The Wi-Fi for the iPhone stopped. Starting it again."); }
        @Override public void onFailed(int why) { asking = false; failed(why == ERROR_INCOMPATIBLE_MODE ? "" : "This phone couldn’t make its own Wi-Fi."); }
      }, ui);
    } catch (SecurityException e) { asking = false; failed("Turn on location on this phone, so it can make a Wi-Fi for the iPhone."); }
    catch (RuntimeException e) { asking = false; failed("This phone couldn’t make its own Wi-Fi."); }
  }

  @SuppressWarnings("deprecation") private void read(WifiManager.LocalOnlyHotspotReservation r) {
    if (Build.VERSION.SDK_INT >= 30) {
      SoftApConfiguration c = r.getSoftApConfiguration();
      name = c.getSsid() == null ? "" : c.getSsid();
      pass = c.getPassphrase() == null ? "" : c.getPassphrase();
    } else {
      WifiConfiguration c = r.getWifiConfiguration();
      if (c == null) return;
      name = c.SSID == null ? "" : c.SSID;
      pass = c.preSharedKey == null ? "" : c.preSharedKey;
    }
  }

  private void failed(String why) {
    trouble = why;
    if (on) ui.postDelayed(again, Math.min(30, 3 * ++fails) * 1000L);
    changed.run();
  }

  static boolean near(InetAddress a) {
    try {
      NetworkInterface i = NetworkInterface.getByInetAddress(a);
      return i != null && !i.isLoopback() && i.getName().matches(NEAR);
    } catch (SocketException e) { return false; }
  }

  /** This phone's address on its own Wi-Fi or hotspot, else on the Wi-Fi it has joined, else null. */
  @SuppressWarnings("deprecation") String address() {
    Set<String> joined = new HashSet<>();
    ConnectivityManager m = context.getSystemService(ConnectivityManager.class);
    for (Network n : m.getAllNetworks()) { LinkProperties p = m.getLinkProperties(n); if (p != null && p.getInterfaceName() != null) joined.add(p.getInterfaceName()); }
    String other = null;
    try {
      for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!i.isUp() || i.isLoopback() || !i.getName().matches(NEAR)) continue;
        for (InetAddress a : Collections.list(i.getInetAddresses())) {
          if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
          if (!joined.contains(i.getName())) return a.getHostAddress();
          other = a.getHostAddress();
        }
      }
    } catch (SocketException | NullPointerException e) { return null; }
    return held == null ? other : null; // our own Wi-Fi is on but has no address yet
  }
}
