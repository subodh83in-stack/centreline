package app.centreline;

import android.Manifest;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.AdvertisingOptions;
import com.google.android.gms.nearby.connection.ConnectionInfo;
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback;
import com.google.android.gms.nearby.connection.ConnectionOptions;
import com.google.android.gms.nearby.connection.ConnectionResolution;
import com.google.android.gms.nearby.connection.ConnectionType;
import com.google.android.gms.nearby.connection.ConnectionsClient;
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo;
import com.google.android.gms.nearby.connection.DiscoveryOptions;
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback;
import com.google.android.gms.nearby.connection.Payload;
import com.google.android.gms.nearby.connection.PayloadCallback;
import com.google.android.gms.nearby.connection.PayloadTransferUpdate;
import com.google.android.gms.nearby.connection.Strategy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Direct link between the two phones through Google's Nearby Connections: no internet, no hotspot, no account. */
final class Radio {
  interface Ear {
    void open(Consumer<String> line);
    void hear(String text);
    void closed();
    /** What stops the link, in words for the person holding this phone. Empty when it works again. */
    void trouble(String why);
  }

  private static final String SERVICE = "app.centreline.tennis";
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final ConnectionsClient nearby;
  private final boolean camera;
  private final Context context;
  private final Ear ear;
  private final Set<String> skip = new HashSet<>();
  private String peer, asking;
  private long heard, askedAt;
  private boolean on;

  Radio(Context c, boolean camera, Ear ear) { context = c.getApplicationContext(); nearby = Nearby.getConnectionsClient(context); this.camera = camera; this.ear = ear; }

  private static String[] permissions() {
    if (Build.VERSION.SDK_INT >= 33) return new String[]{Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION};
    if (Build.VERSION.SDK_INT >= 31) return new String[]{Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION};
    return new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION};
  }

  static String[] missing(Context c, String... extra) {
    List<String> l = new ArrayList<>();
    for (String p : permissions()) if (c.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) l.add(p);
    // Android ignores a request for precise location that doesn't name approximate location too
    if (l.contains(Manifest.permission.ACCESS_FINE_LOCATION) && !l.contains(Manifest.permission.ACCESS_COARSE_LOCATION)) l.add(Manifest.permission.ACCESS_COARSE_LOCATION);
    for (String p : extra) if (c.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) l.add(p);
    return l.toArray(new String[0]);
  }

  void start() { if (on) return; on = true; look(); ui.postDelayed(check, 5000); }

  void stop() {
    if (!on) return; // the camera phone's own link must survive when the scoring page closes
    on = false;
    ui.removeCallbacksAndMessages(null);
    nearby.stopAdvertising();
    nearby.stopDiscovery();
    nearby.stopAllEndpoints();
    lost();
  }

  /** Try every camera phone again, for example after a new code was typed. */
  void again() { skip.clear(); restart(0); }

  /** avoid: this camera phone refused us, so try a different one, such as on the next court. */
  void drop(boolean avoid) {
    String p = peer;
    if (p == null) return;
    if (avoid) skip.add(p);
    nearby.disconnectFromEndpoint(p);
    lost();
    restart(500);
  }

  private void quiet() { if (camera) nearby.stopAdvertising(); else nearby.stopDiscovery(); asking = null; }

  private final Runnable look = this::look;

  private void restart(long wait) {
    if (!on || peer != null) return;
    quiet();
    ui.removeCallbacks(look);
    ui.postDelayed(look, wait);
  }

  private void look() {
    if (!on || peer != null) return;
    if (camera) nearby.startAdvertising("Centreline", SERVICE, life, new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnSuccessListener(v -> fine()).addOnFailureListener(this::later);
    else nearby.startDiscovery(SERVICE, find, new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnSuccessListener(v -> fine()).addOnFailureListener(this::later);
  }

  /** With a Bluetooth speaker on this phone, the link must not take the radio away from it. Without one, it may use all it needs for range. */
  private final ConnectionOptions gentle = new ConnectionOptions.Builder().setConnectionType(ConnectionType.NON_DISRUPTIVE).build();

  /** The phones find each other over Bluetooth, and Android no longer turns it on by itself. */
  private boolean silent() {
    BluetoothManager b = context.getSystemService(BluetoothManager.class);
    try { return b != null && b.getAdapter() != null && !b.getAdapter().isEnabled(); } catch (SecurityException e) { return false; }
  }

  private boolean told;
  private void fine() { if (on) { told = silent(); ear.trouble(told ? "Turn on Bluetooth on this phone." : ""); } }

  private void later(Exception e) {
    if (!on) return;
    int code = e instanceof ApiException ? ((ApiException) e).getStatusCode() : 0;
    if (code == 8001 || code == 8002) { fine(); return; } // already advertising or searching
    ear.trouble(why(code));
    restart(4000);
  }

  private String why(int code) {
    if (code >= 8029 && code <= 8039) return "Allow nearby devices and precise location for Centreline in this phone’s settings (code " + code + ").";
    if (silent()) return "Turn on Bluetooth on this phone.";
    LocationManager l = context.getSystemService(LocationManager.class);
    if (Build.VERSION.SDK_INT >= 28 && l != null && !l.isLocationEnabled()) return "Turn on location on this phone.";
    return "The phones can’t link yet. Trying again (code " + code + ").";
  }

  private void send(String text) { String p = peer; if (p != null) nearby.sendPayload(p, Payload.fromBytes(text.getBytes(StandardCharsets.UTF_8))); }

  private void lost() {
    boolean was = peer != null;
    peer = null;
    asking = null;
    if (was) ear.closed();
  }

  /** Bluetooth can take a long time to notice a lost phone, so 16 seconds of silence counts as lost. */
  private final Runnable check = new Runnable() {
    @Override public void run() {
      long now = System.currentTimeMillis();
      if (peer != null && now - heard > 16000) drop(false);
      else if (peer == null && asking != null && now - askedAt > 30000) restart(0);
      if (peer == null && told != silent()) { fine(); restart(0); }
      ui.postDelayed(this, 4000);
    }
  };

  private final EndpointDiscoveryCallback find = new EndpointDiscoveryCallback() {
    @Override public void onEndpointFound(String id, DiscoveredEndpointInfo info) {
      if (!on || peer != null || asking != null || skip.contains(id)) return;
      asking = id;
      askedAt = System.currentTimeMillis();
      (Speaker.wireless(context) ? nearby.requestConnection("Centreline", id, life, gentle) : nearby.requestConnection("Centreline", id, life)).addOnFailureListener(e -> restart(2000));
    }
    @Override public void onEndpointLost(String id) { }
  };

  private final ConnectionLifecycleCallback life = new ConnectionLifecycleCallback() {
    @Override public void onConnectionInitiated(String id, ConnectionInfo info) {
      if (peer != null && !peer.equals(id)) nearby.rejectConnection(id); else nearby.acceptConnection(id, words);
    }

    @Override public void onConnectionResult(String id, ConnectionResolution r) {
      if (!r.getStatus().isSuccess()) { restart(2000); return; }
      quiet();
      peer = id;
      heard = System.currentTimeMillis();
      ear.open(Radio.this::send);
    }

    @Override public void onDisconnected(String id) { if (!id.equals(peer)) return; lost(); restart(500); }
  };

  private final PayloadCallback words = new PayloadCallback() {
    @Override public void onPayloadReceived(String id, Payload p) {
      byte[] b = p.asBytes();
      if (!id.equals(peer) || b == null) return;
      heard = System.currentTimeMillis();
      ear.hear(new String(b, StandardCharsets.UTF_8));
    }
    @Override public void onPayloadTransferUpdate(String id, PayloadTransferUpdate u) { }
  };
}
