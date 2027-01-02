package app.centreline;

import android.annotation.SuppressLint;
import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.Map;
import java.util.function.Consumer;

/** The app's pages: choosing what this phone does, players, past matches and scoring. Only scoring uses the link to the camera phone. */
public class ScorerActivity extends Activity implements Radio.Ear {
  private final Handler ui = new Handler(Looper.getMainLooper());
  private SharedPreferences prefs;
  private WebView web;
  private Radio radio;
  private Desk desk;
  private Store store;
  private Umpire umpire;
  private Recorder recorder;
  private Speaker speaker;
  private java.util.List<Object> places;
  private String place = "";
  private java.util.List<Object> voices;
  private boolean solo, scoring;
  /** An iPhone added players or matches on this phone while it was filming, so the page has to read them again. */
  static volatile boolean stale;
  private Account account;
  private ValueCallback<Uri[]> photo;

  @SuppressLint("SetJavaScriptEnabled")
  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    prefs = getSharedPreferences("centreline", MODE_PRIVATE);
    desk = new Desk(prefs.getString("pass", ""), this::tell, t -> prefs.edit().putString("pass", t).apply());
    radio = new Radio(this, false, this);
    account = new Account(this);
    scoring = saved != null && saved.getBoolean("scoring");
    Ui.night(this);
    store = new Store(new java.io.File(getFilesDir(), "scores"));
    setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
    speaker = new Speaker(this, ui, prefs.getString("sound", ""), this::said, (list, now) -> { places = list; place = now; tellPlaces(); });
    umpire = new Umpire(this, ui, speaker, list -> { voices = list; tell(Json.of("t", "voices", "list", list)); }, this::said);
    recorder = new Recorder(this, ui, (st, data) -> tell(Json.of("t", "rec", "st", st, "data", data)));
    web = new WebView(this);
    web.setBackgroundColor(Ui.NIGHT);
    web.setFitsSystemWindows(true);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setMediaPlaybackRequiresUserGesture(false); // the umpire's recorded calls
    web.addJavascriptInterface(new Phone(), "Phone");
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest q) { return true; }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> to, FileChooserParams how) {
        photo(null);
        photo = to;
        if (!how.isCaptureEnabled()) launch(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), CHOOSE);
        else if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA);
        return true;
      }
    });
    setContentView(web);
    web.loadUrl("file:///android_asset/scorer.html");
  }

  private void said(String id) { if (!id.startsWith("score")) tell(Json.of("t", "said", "id", id)); }

  private void tellPlaces() { if (places != null) tell(Json.of("t", "outs", "list", places, "now", place)); }

  /** One or more recorded calls, joined by the page. */
  private void play(String id, String data) {
    try { speaker.play(id, Base64.decode(data.substring(data.indexOf(',') + 1), Base64.DEFAULT)); }
    catch (IllegalArgumentException e) { said(id); }
  }

  /** What the page can ask for. */
  private final class Phone {
    @JavascriptInterface public String load() { return Json.write(store.load()); }

    @JavascriptInterface public boolean keep(String key, String value) { return store.keep(key, value); }

    @JavascriptInterface public void post(String text) {
      ui.post(() -> {
        if (web == null) return;
        Map<String, Object> m = Json.map(Json.parse(text));
        switch (Json.str(m.get("t"))) {
          case "hello": solo = Boolean.TRUE.equals(m.get("solo")); tell(Json.of("t", "start", "paired", desk.ready(), "name", account.name(), "scoring", scoring, "save", Build.VERSION.SDK_INT >= 29)); if (voices != null) tell(Json.of("t", "voices", "list", voices)); tellPlaces(); break;
          case "role": scoring = true; permit(); break;
          case "camera": rest(); startActivity(new Intent(ScorerActivity.this, CameraActivity.class)); break;
          case "signout": rest(); account.signOut(ScorerActivity.this, () -> { startActivity(new Intent(ScorerActivity.this, MainActivity.class)); finish(); }); break;
          case "say": umpire.say(Json.str(m.get("text")), Json.str(m.get("voice")), Boolean.TRUE.equals(m.get("add")), Json.str(m.get("id"))); break;
          case "rec": record(Boolean.TRUE.equals(m.get("on"))); break;
          case "hush": umpire.hush(); speaker.hush(); break;
          case "play": play(Json.str(m.get("id")), Json.str(m.get("data"))); break;
          case "out": speaker.choose(Json.str(m.get("name"))); prefs.edit().putString("sound", Json.str(m.get("name"))).apply(); speaker.tell(); break;
          case "solo": solo = Boolean.TRUE.equals(m.get("on")); if (solo) { ui.removeCallbacks(beat); radio.stop(); } else permit(); break;
          case "image": image("share".equals(m.get("how")), Json.str(m.get("name")), Json.str(m.get("data"))); break;
          case "pin": solo = false; desk.pin(Json.str(m.get("pin"))); radio.drop(false); radio.again(); permit(); break;
          case "view": desk.view(Json.map(m.get("view"))); break;
          case "pics": desk.pics(Json.list(m.get("list"))); break;
          case "live": desk.live(Boolean.TRUE.equals(m.get("on"))); break;
          case "online": online.set(Json.map(m.get("share"))); break;
          case "open": watch(Json.str(m.get("url"))); break;
          case "send": send(Json.str(m.get("text"))); break;
          case "close": finish(); break;
          default:
        }
      });
    }
  }

  /** Holding the button the first time brings up Android's question instead, so the page asks for another try. */
  private void record(boolean on) {
    if (!on) { recorder.stop(); return; }
    umpire.hush();
    speaker.hush();
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { recorder.start(); return; }
    tell(Json.of("t", "rec", "st", "ask", "data", ""));
    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC);
  }

  private final Live online = new Live(() -> ui.post(() -> tellNet()));

  /** How sending the score is going, when this phone does it itself because there is no camera phone. */
  private void tellNet() { tell(Json.of("t", "net", "net", online.state(), "tok", online.token())); }

  private void watch(String url) {
    if (!url.startsWith("https://www.youtube.com/")) return;
    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (ActivityNotFoundException e) { /* no browser and no YouTube */ }
  }

  /** Opens WhatsApp with the message ready to send, or the phone's own share list without it. */
  private void send(String text) {
    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("whatsapp://send?text=" + Uri.encode(text)))); }
    catch (ActivityNotFoundException e) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share live link")); }
  }

  /** Leaves the link to the camera phone alone, before this phone becomes the camera itself. */
  private void rest() { scoring = false; ui.removeCallbacks(beat); radio.stop(); }

  @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putBoolean("scoring", scoring); }

  private void permit() {
    if (!scoring || solo || !desk.ready()) return;
    String[] need = Radio.missing(this);
    if (need.length == 0) go(); else requestPermissions(need, 1);
  }

  private static final int CHOOSE = 2, CAMERA = 3, MIC = 4;

  /** A player's photo, from this phone's camera or its gallery. */
  private void camera() {
    try {
      Uri to = Pictures.shot(this);
      Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, to).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
      i.setClipData(ClipData.newRawUri("", to));
      launch(i, CAMERA);
    } catch (java.io.IOException e) { photo(null); tell(Json.of("t", "photo", "text", "The camera can’t save a photo. Check that this phone has free space.")); }
  }

  private void launch(Intent i, int request) {
    try { startActivityForResult(i, request); }
    catch (ActivityNotFoundException e) { photo(null); tell(Json.of("t", "photo", "text", "This phone has no app for that. Try the other photo button.")); }
  }

  /** Hands the photo to the page. The page must always get an answer, or its photo buttons stop working. */
  private void photo(Uri[] got) {
    ValueCallback<Uri[]> to = photo;
    photo = null;
    if (to != null) to.onReceiveValue(got);
  }

  @Override protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == CHOOSE) photo(WebChromeClient.FileChooserParams.parseResult(result, data));
    else if (request == CAMERA) photo(result == RESULT_OK ? Pictures.taken(this) : null);
  }

  @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
    if (request == CAMERA) {
      if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) { camera(); return; }
      photo(null);
      tell(Json.of("t", "photo", "text", "Allow Centreline to use the camera in this phone’s settings, or choose a photo."));
      return;
    }
    if (request == MIC) { if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) tell(Json.of("t", "rec", "st", "no", "data", "")); return; }
    if (names.length == 0) return;
    if (Radio.missing(this).length == 0) permit(); else tell(Json.of("t", "blocked"));
  }

  /** The match picture: straight to WhatsApp or another app, or into this phone's gallery. */
  private void image(boolean share, String name, String data) {
    String file = name.replaceAll("[^\\p{L}\\p{M}\\p{N} ._-]", "");
    try {
      byte[] jpeg = Base64.decode(data.substring(data.indexOf(',') + 1), Base64.DEFAULT);
      if (share) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, Pictures.keep(this, file, jpeg)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("", send.getParcelableExtra(Intent.EXTRA_STREAM)));
        startActivity(Intent.createChooser(send, "Share image"));
      } else {
        Pictures.toGallery(this, file, jpeg);
        tell(Json.of("t", "image", "text", "Saved to your gallery."));
      }
    } catch (Exception e) { tell(Json.of("t", "image", "text", "The image couldn’t be " + (share ? "shared" : "saved") + ". Check that this phone has free space.")); }
  }

  private void go() { radio.start(); ui.removeCallbacks(beat); ui.postDelayed(beat, 3000); }

  private final Runnable beat = new Runnable() { @Override public void run() { desk.push(); ui.postDelayed(this, 3000); } };

  private void tell(Map<String, Object> m) { ui.post(() -> { if (web != null) web.evaluateJavascript("phone(" + Json.write(m) + ")", null); }); }

  @Override public void open(Consumer<String> line) { desk.open(line); }

  @Override public void hear(String text) { if (!desk.hear(text)) radio.drop(true); }

  @Override public void closed() { desk.closed(); }

  @Override public void trouble(String why) { tell(Json.of("t", "trouble", "text", why)); }

  /** Back from the phone's settings, perhaps with the missing permission. */
  @Override protected void onResume() {
    super.onResume();
    if (stale) { stale = false; web.reload(); }
    if (scoring && !solo && desk.ready() && Radio.missing(this).length == 0) { tell(Json.of("t", "trouble", "text", "")); go(); }
  }

  @Override public void onBackPressed() { tell(Json.of("t", "back")); }

  @Override protected void onDestroy() {
    ui.removeCallbacksAndMessages(null);
    WebView w = web;
    web = null;
    radio.stop();
    online.stop();
    recorder.drop();
    umpire.close();
    speaker.close();
    super.onDestroy();
    w.destroy();
  }
}
