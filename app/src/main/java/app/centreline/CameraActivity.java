package app.centreline;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.util.Base64;
import android.util.Range;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.pedro.common.ConnectChecker;
import com.pedro.encoder.input.video.CameraHelper;
import com.pedro.encoder.input.sources.audio.MicrophoneSource;
import com.pedro.encoder.input.sources.video.Camera2Source;
import com.pedro.encoder.input.sources.video.VideoSource;
import com.pedro.library.generic.GenericStream;
import com.pedro.library.util.BitrateAdapter;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The camera phone. It films, draws the score at the bottom left and streams to YouTube. Once hung up, nobody needs to touch it. */
public class CameraActivity extends Activity implements ConnectChecker, Radio.Ear, Booth.Host {
  private static final String YOUTUBE = "rtmps://a.rtmps.youtube.com:443/live2/";
  private static final int WIDTH = 1280, HEIGHT = 720, VIDEO = 4000000, SOUND = 128000;
  private static final long RECENT = 30 * 60 * 1000L;

  private final Handler ui = new Handler(Looper.getMainLooper());
  private SharedPreferences prefs;
  private GenericStream stream;
  private Camera2Source camera;
  private Layer overlay;
  private Show show;
  /** The players and the match, until the scorer closes it. */
  private Fade opening;
  /** When the match clock in the view was right, on this phone's own clock. */
  private long clockAt;
  private Live online;
  private float zoom = 1;
  private long zoomSent;
  private LinearLayout lens;
  private View zoomRow, codes;
  private TextView level, micButton, keyButton, keyNote;
  /** The USB camera while it is the one filming, else null. */
  private Usb usb;
  private MicrophoneSource mic;
  private AudioManager audio;
  /** In iPhone mode: the camera's buttons are on the screen instead of the two codes. */
  private boolean setup;
  private String note = "";
  private volatile long rate;
  private ScaleGestureDetector pinch;
  private BitrateAdapter bitrate;
  private Booth booth;
  private Radio radio;
  private Booth guest;
  private Door door;
  private Hotspot wifi;
  private int port;
  private boolean iphone;
  private LinearLayout guestCard;
  private ImageView joinQr, pageQr;
  private TextView joinText, pageText;
  private View settings;
  private SurfaceView preview;
  private LinearLayout card;
  private View keyCard, guide, findKey;
  private EditText key;
  private TextView code, line, dim, off;
  private boolean running, paired, unlocked, picture;
  private String radioTrouble = "";
  private Map<String, Object> view = Json.of();
  private Jingle jingle = new Jingle(new byte[0]);
  private boolean stats;
  private final Tracker tracker = new Tracker((l, p) -> ui.post(() -> landed(l, p)));
  private Splash dot;
  private int serve;
  private final Map<String, Bitmap> photos = new LinkedHashMap<>();
  private String shown = "";
  private ImageView court;
  private boolean wanted, accepted;
  private volatile boolean sending;
  private int fails;
  private String error = "";

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    prefs = getSharedPreferences("centreline", MODE_PRIVATE);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true); // after a press of the power button, this screen comes back without unlocking the phone
    if (Build.VERSION.SDK_INT >= 28) getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    build();
    String[] need = Radio.missing(this, Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO);
    if (need.length == 0) begin(); else requestPermissions(need, 1);
  }

  @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
    if (names.length == 0) return;
    if (Radio.missing(this, Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).length == 0) begin();
    else line.setText("Allow everything Centreline asks for in this phone’s settings, then open it again.");
  }

  /* ---------- screen ---------- */

  private void build() {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.BLACK);
    preview = new SurfaceView(this);
    root.addView(preview, new FrameLayout.LayoutParams(-1, -1));
    int m = Ui.dp(this, 16);

    court = new ImageView(this);
    court.setImageResource(R.drawable.court);
    court.setScaleType(ImageView.ScaleType.CENTER_CROP);
    court.setVisibility(View.GONE);
    root.addView(court, new FrameLayout.LayoutParams(-1, -1));

    line = Ui.text(this, "Starting the camera", 16, Color.WHITE, true);
    line.setBackground(Ui.box(this, Ui.NAVY));
    line.setPadding(m, m / 2, m, m / 2);
    root.addView(line, place(-2, Gravity.TOP | Gravity.START, m));

    off = Ui.button(this, "Turn off camera", Color.WHITE, Ui.INK, v -> { live(false); finish(); });
    root.addView(off, place(-2, Gravity.TOP | Gravity.END, m));

    card = Ui.column(this, 16);
    card.setBackground(Ui.box(this, Ui.NAVY));
    card.addView(Ui.text(this, "Code for the scoring phone", 18, Color.WHITE, true));
    code = Ui.text(this, "", 50, Ui.INK, true); // a white score cell, like the points on the scoreboard
    code.setBackground(Ui.box(this, Color.WHITE));
    code.setGravity(Gravity.CENTER);
    card.addView(code, Ui.wide(this, 8));
    TextView how = Ui.text(this, "On the other phone, choose Scoring phone and enter this code. You only do this once.", 15, Color.WHITE, false);
    how.setGravity(Gravity.CENTER);
    card.addView(how, Ui.wide(this, 8));
    card.addView(Ui.button(this, "Score with an iPhone", 0x2EFFFFFF, Color.WHITE, v -> mode(true)), Ui.wide(this, 10));
    root.addView(card, place(Ui.dp(this, 290), Gravity.BOTTOM | Gravity.END, m));

    guestCard = new LinearLayout(this);
    guestCard.setBackground(Ui.box(this, Ui.NAVY));
    guestCard.setPadding(m, m, m, m);
    joinQr = new ImageView(this);
    pageQr = new ImageView(this);
    joinText = step("1. Join this Wi-Fi", joinQr);
    pageText = step("2. Open the scoring page", pageQr);
    LinearLayout side = Ui.column(this, 0);
    TextView tip = Ui.text(this, "Point the iPhone’s camera at each code, one after the other. Tell it to stay joined if it says there is no internet.", 15, Color.WHITE, false);
    side.addView(tip, Ui.wide(this, 0));
    settings = Ui.button(this, "Hotspot settings", Ui.BALL, Ui.INK, v -> {
      try { startActivity(new Intent("android.settings.TETHER_SETTINGS")); }
      catch (ActivityNotFoundException | SecurityException e) { startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); }
    });
    side.addView(settings, Ui.wide(this, 10));
    side.addView(Ui.button(this, "Camera, mic and key", 0x2EFFFFFF, Color.WHITE, v -> { setup = true; refresh(); }), Ui.wide(this, 10));
    side.addView(Ui.button(this, "Use an Android phone", 0x2EFFFFFF, Color.WHITE, v -> mode(false)), Ui.wide(this, 8));
    guestCard.addView(side, new LinearLayout.LayoutParams(Ui.dp(this, 190), -2));
    root.addView(guestCard, place(-2, Gravity.BOTTOM | Gravity.END, m));

    LinearLayout both = new LinearLayout(this), type = Ui.column(this, 0);
    both.setPadding(m, m, m, m);
    guide = guide();
    LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1.15f);
    half.rightMargin = Ui.dp(this, 20);
    both.addView(guide, half);
    both.addView(type, new LinearLayout.LayoutParams(0, -2, 1));
    ScrollView sheet = new ScrollView(this);
    sheet.setBackground(Ui.box(this, Ui.NAVY));
    sheet.addView(both);
    keyCard = sheet;
    type.addView(Ui.text(this, "Your stream key", 20, Color.WHITE, true), Ui.wide(this, 0));
    keyNote = Ui.text(this, "", 15, Color.WHITE, false);
    type.addView(keyNote, Ui.wide(this, 2));
    key = new EditText(this);
    key.setSingleLine();
    key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    key.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
    key.setTextColor(Ui.INK);
    key.setHintTextColor(Ui.RED);
    key.setBackground(Ui.box(this, Color.WHITE));
    key.setPadding(m, m * 3 / 4, m, m * 3 / 4);
    type.addView(key, Ui.wide(this, 10));
    LinearLayout two = new LinearLayout(this);
    two.addView(Ui.button(this, "Save key", Ui.BALL, Ui.INK, v -> saveKey()), new LinearLayout.LayoutParams(0, -2, 1));
    LinearLayout.LayoutParams no = new LinearLayout.LayoutParams(0, -2, 1);
    no.leftMargin = Ui.dp(this, 8);
    two.addView(Ui.button(this, "Cancel", 0x2EFFFFFF, Color.WHITE, v -> shutKey()), no);
    type.addView(two, Ui.wide(this, 10));
    findKey = Ui.button(this, "How to find it", 0x2EFFFFFF, Color.WHITE, v -> guide(true));
    type.addView(findKey, Ui.wide(this, 8));
    type.addView(Ui.text(this, "Never share your key. Anyone who has it can stream to your channel.", 14, 0xD9FFFFFF, false), Ui.wide(this, 10));
    root.addView(keyCard, new FrameLayout.LayoutParams(Ui.dp(this, 360), -2, Gravity.CENTER));

    lens = Ui.column(this, 10);
    lens.setBackground(Ui.box(this, 0xCC0B2F3A));
    LinearLayout size = new LinearLayout(this);
    size.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams each = new LinearLayout.LayoutParams(Ui.dp(this, 60), -2);
    View out = Ui.button(this, "\u2013", 0x2EFFFFFF, Color.WHITE, v -> step(false)), in = Ui.button(this, "+", 0x2EFFFFFF, Color.WHITE, v -> step(true));
    out.setContentDescription("Zoom out");
    in.setContentDescription("Zoom in");
    level = Ui.text(this, "1.0x", 18, Color.WHITE, true);
    level.setGravity(Gravity.CENTER);
    size.addView(out, each);
    size.addView(level, new LinearLayout.LayoutParams(Ui.dp(this, 64), -2));
    size.addView(in, each);
    zoomRow = size;
    lens.addView(size);
    lens.addView(Ui.button(this, "Switch camera", 0x2EFFFFFF, Color.WHITE, v -> pickCamera()), Ui.wide(this, 6));
    micButton = Ui.button(this, "Mic", 0x2EFFFFFF, Color.WHITE, v -> pickMic());
    lens.addView(micButton, Ui.wide(this, 6));
    keyButton = Ui.button(this, "YouTube key", 0x2EFFFFFF, Color.WHITE, v -> askKey());
    lens.addView(keyButton, Ui.wide(this, 6));
    codes = Ui.button(this, "Show the iPhone codes", 0x2EFFFFFF, Color.WHITE, v -> { setup = false; refresh(); });
    lens.addView(codes, Ui.wide(this, 6));
    for (View b : new View[]{micButton, keyButton}) { ((TextView) b).setSingleLine(); ((TextView) b).setEllipsize(android.text.TextUtils.TruncateAt.END); }
    for (int i = 0; i < lens.getChildCount(); i++) { lens.getChildAt(i).setMinimumHeight(Ui.dp(this, 44)); if (lens.getChildAt(i) instanceof TextView) { ((TextView) lens.getChildAt(i)).setMinHeight(Ui.dp(this, 44)); ((TextView) lens.getChildAt(i)).setTextSize(16); } }
    lens.setVisibility(View.GONE);
    root.addView(lens, place(Ui.dp(this, 212), Gravity.BOTTOM | Gravity.START, m));
    pinch = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
      @Override public boolean onScale(ScaleGestureDetector d) { zoom(zoom * d.getScaleFactor()); return true; }
    });

    dim = Ui.text(this, "Filming. The screen is dark to save battery, but the phone is awake.\nHold for 2 seconds to unlock.", 16, 0x99FFFFFF, false);
    dim.setGravity(Gravity.CENTER);
    dim.setBackgroundColor(0xF2000000);
    dim.setVisibility(View.GONE);
    root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
    setContentView(root);
    card.setVisibility(View.GONE);
    guestCard.setVisibility(View.GONE);
    keyCard.setVisibility(View.GONE);
  }

  /** Where a new user finds the stream key. */
  private View guide() {
    LinearLayout l = Ui.column(this, 0);
    l.addView(Ui.text(this, "Connect your YouTube channel", 22, Color.WHITE, true), Ui.wide(this, 0));
    String[] steps = {"Open studio.youtube.com in a browser and sign in. A computer is easiest. On a phone, choose “Desktop site” in the browser’s menu.", "Choose Create, then Go live.", "Open the Stream tab. Find Stream key and choose Copy.", "Come back here, paste the key and tap Save key."};
    for (int i = 0; i < steps.length; i++) {
      LinearLayout row = new LinearLayout(this);
      TextView n = Ui.text(this, String.valueOf(i + 1), 16, Ui.INK, true);
      n.setGravity(Gravity.CENTER);
      n.setBackground(Ui.box(this, Ui.BALL));
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26));
      p.rightMargin = Ui.dp(this, 10);
      row.addView(n, p);
      row.addView(Ui.text(this, steps[i], 15, Color.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1));
      l.addView(row, Ui.wide(this, 9));
    }
    l.addView(Ui.text(this, "You only do this once. The key stays on this phone. If you change or reset it in YouTube Studio, tap YouTube key on this screen and paste the new one.", 14, 0xD9FFFFFF, false), Ui.wide(this, 11));
    l.addView(Ui.text(this, "New to live streaming? YouTube can take up to 24 hours to turn it on the first time.", 14, 0xD9FFFFFF, false), Ui.wide(this, 6));
    return l;
  }

  /** The steps beside the field, or only the field when the key is known already. */
  private void guide(boolean on) {
    guide.setVisibility(on ? View.VISIBLE : View.GONE);
    findKey.setVisibility(on ? View.GONE : View.VISIBLE);
    FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) keyCard.getLayoutParams();
    int edge = Ui.dp(this, 12), all = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
    p.width = Math.min(Ui.dp(this, on ? 760 : 380), all - 2 * edge);
    p.setMargins(edge, edge, edge, edge);
    keyCard.setLayoutParams(p);
  }

  /** One of the two things an iPhone has to do: a title, a QR code and the same thing in words. */
  private TextView step(String title, ImageView qr) {
    LinearLayout l = Ui.column(this, 0);
    l.addView(Ui.text(this, title, 17, Color.WHITE, true));
    qr.setBackgroundColor(Color.WHITE);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(this, 160), Ui.dp(this, 160));
    p.topMargin = p.bottomMargin = Ui.dp(this, 6);
    l.addView(qr, p);
    TextView t = Ui.text(this, "", 14, Color.WHITE, false);
    t.setGravity(Gravity.CENTER);
    l.addView(t);
    LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(Ui.dp(this, 200), -2);
    q.rightMargin = Ui.dp(this, 14);
    guestCard.addView(l, q);
    return t;
  }

  private static void qr(ImageView at, String text) {
    at.setVisibility(text == null ? View.GONE : View.VISIBLE);
    if (text == null || text.equals(at.getTag())) return;
    at.setTag(text);
    boolean[][] q = Qr.of(text);
    int edge = 4, size = q.length + 2 * edge, big = Math.max(1, 600 / size);
    int[] dots = new int[size * big * size * big];
    for (int y = 0; y < size * big; y++) for (int x = 0; x < size * big; x++) {
      int a = x / big - edge, b = y / big - edge;
      dots[y * size * big + x] = a >= 0 && b >= 0 && a < q.length && b < q.length && q[b][a] ? Color.BLACK : Color.WHITE;
    }
    at.setImageBitmap(Bitmap.createBitmap(dots, size * big, size * big, Bitmap.Config.ARGB_8888));
  }

  /** What the iPhone needs right now. It changes when the Wi-Fi starts, and when the address or the code changes. */
  private void invite() {
    String at = wifi.address(), name = wifi.name();
    boolean own = !name.isEmpty();
    qr(joinQr, own ? wifi.join() : null);
    joinText.setText(own ? name + "\nPassword " + wifi.pass() : at != null ? "Join this phone’s hotspot, or the Wi-Fi it is on." : wifi.trouble().isEmpty() ? "Starting the Wi-Fi" : wifi.trouble() + "\nYou can turn on this phone’s hotspot instead.");
    settings.setVisibility(own || wifi.trouble().isEmpty() ? View.GONE : View.VISIBLE);
    qr(pageQr, at == null || port == 0 ? null : "http://" + at + ":" + port + "/" + prefs.getString("door", ""));
    pageText.setText(port == 0 ? "The scoring page can’t start. Restart this phone." : at == null ? "Do step 1 first." : "Or open " + at + ":" + port + "\nand enter " + guest.pin());
  }

  private static FrameLayout.LayoutParams place(int width, int gravity, int margin) {
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(width, -2, gravity);
    p.setMargins(margin, margin, margin, margin);
    return p;
  }

  private void saveKey() {
    String k = key.getText().toString().trim();
    key.setText("");
    if (!k.matches("[A-Za-z0-9-]{10,64}")) { key.setHint("That isn’t a stream key. Copy it again."); return; }
    prefs.edit().putString("yt", k).apply();
    error = "";
    shutKey();
  }

  private void askKey() {
    if (wanted) { say("Tap Stop YouTube on the scoring phone first, then change the key."); return; }
    String k = youtubeKey();
    keyNote.setText(k.isEmpty() ? "Paste it here. You can add it later too, before you stream." : "The saved key ends in " + tail(k) + ". Paste a new one to change it.");
    guide(k.isEmpty());
    key.setHint("");
    keyCard.setVisibility(View.VISIBLE);
    refresh();
  }

  /** Enough of the key to compare it with YouTube Studio, and too little to use it. */
  private static String tail(String k) { return k.substring(Math.max(0, k.length() - 4)); }

  private void shutKey() {
    key.setText("");
    keyCard.setVisibility(View.GONE);
    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(key.getWindowToken(), 0);
    full();
    refresh();
  }

  /** A short message in the corner, gone after a while. */
  private void say(String what) {
    note = what;
    refresh();
    ui.removeCallbacks(unsay);
    ui.postDelayed(unsay, 12000);
  }

  private final Runnable unsay = () -> { note = ""; refresh(); };

  private void choose(String title, List<String> names, int now, IntConsumer then) {
    new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(title)
        .setSingleChoiceItems(names.toArray(new String[0]), now, (d, i) -> { d.dismiss(); then.accept(i); })
        .setNegativeButton("Cancel", null).setOnDismissListener(d -> full()).show();
  }

  @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) full(); }

  private void full() {
    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  }

  private boolean asking() { return keyCard.getVisibility() == View.VISIBLE; }

  private boolean locked() { return (paired || wanted) && !unlocked && !asking(); }

  /** Once a scoring phone is connected, or a match is live, touches do nothing except a 2-second hold. */
  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    if (!locked()) {
      if (unlocked) { ui.removeCallbacks(relock); ui.postDelayed(relock, 20000); } // not while somebody is setting the picture
      if (running && !asking()) pinch.onTouchEvent(e);
      return super.dispatchTouchEvent(e);
    }
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) { bright(); ui.postDelayed(unlock, 2000); }
    else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) ui.removeCallbacks(unlock);
    return true;
  }

  private final Runnable relock = () -> { unlocked = false; bright(); refresh(); };
  private final Runnable unlock = () -> { unlocked = true; setup = paired; refresh(); ui.removeCallbacks(relock); ui.postDelayed(relock, 20000); };
  private final Runnable darken = () -> { if (locked()) { dim.setVisibility(View.VISIBLE); brightness(0.01f); } };

  private void bright() {
    dim.setVisibility(View.GONE);
    brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
    ui.removeCallbacks(darken);
    ui.postDelayed(darken, 60000);
  }

  private void brightness(float v) {
    WindowManager.LayoutParams p = getWindow().getAttributes();
    p.screenBrightness = v;
    getWindow().setAttributes(p);
  }

  @Override public void onBackPressed() { if (!locked()) { live(false); super.onBackPressed(); } }

  private void refresh() {
    if (!running) return;
    boolean lock = locked();
    card.setVisibility(lock || iphone || asking() ? View.GONE : View.VISIBLE);
    guestCard.setVisibility(lock || !iphone || setup || asking() ? View.GONE : View.VISIBLE);
    if (iphone && !lock) invite();
    off.setVisibility(lock ? View.GONE : View.VISIBLE);
    lens.setVisibility(lock || asking() || iphone && !setup ? View.GONE : View.VISIBLE);
    zoomRow.setVisibility(usb == null ? View.VISIBLE : View.GONE);
    codes.setVisibility(iphone ? View.VISIBLE : View.GONE);
    micButton.setText("Mic: " + micName());
    keyButton.setText(youtubeKey().isEmpty() ? "Add YouTube key" : "YouTube key: " + tail(youtubeKey()));
    court.setVisibility(asking() ? View.VISIBLE : View.GONE);
    line.setBackground(Ui.box(this, sending ? 0xE6C4171C : Ui.NAVY)); // red while live, like the Live tag
    code.setText(booth.pin());
    String now = !picture ? "Starting the camera" : sending ? "Sending video to YouTube" + (rate > 0 ? String.format(java.util.Locale.US, ", %.1f Mb/s", rate / 1e6) : "") : wanted ? "Connecting to YouTube" : "Camera phone";
    if (paired) now += "\nScoring phone connected";
    else if (!radioTrouble.isEmpty()) now += "\n" + radioTrouble;
    else if (lock) now += "\nLooking for the scoring phone";
    if (lock) now += "\nLocked. Hold for 2 seconds to unlock";
    if (!error.isEmpty()) now += "\n" + error;
    if (!note.isEmpty()) now += "\n" + note;
    line.setText(now);
  }

  /* ---------- start and stop ---------- */

  private void begin() {
    camera = new Camera2Source(this);
    stream = new GenericStream(this, this, camera, sound());
    stream.getGlInterface().setAutoHandleOrientation(true);
    if (!prepare()) { line.setText("This phone’s camera can’t film in 720p, so it can’t be the camera phone."); return; }
    audio = getSystemService(AudioManager.class);
    audio.registerAudioDeviceCallback(plugs, ui);
    useMic();
    bitrate = new BitrateAdapter(b -> stream.setVideoBitrateOnFly(Math.max(600000, b)));
    bitrate.setMaxBitrate(VIDEO + SOUND);

    String pass = prefs.getString("cameraPass", "");
    if (pass.isEmpty()) { pass = Booth.secret(); prefs.edit().putString("cameraPass", pass).apply(); }
    online = new Live(() -> ui.post(() -> { if (running) tellScorer(); }));
    booth = new Booth(this, pass, prefs.getString("lastLive", ""));
    boolean recent = System.currentTimeMillis() - prefs.getLong("savedAt", 0) < RECENT;
    if (recent) try { view = Json.map(Json.parse(prefs.getString("view", "{}"))); } catch (RuntimeException e) { view = Json.of(); }
    clockAt = SystemClock.elapsedRealtime() - Math.max(0, System.currentTimeMillis() - prefs.getLong("viewAt", System.currentTimeMillis()));
    ui.postDelayed(second, 1000);
    shown = Json.str(Json.map(view.get("brk")).get("id")); // after a restart, open stats come back without the music
    stats = !shown.isEmpty();
    tracker.want(tracking());
    online.set(Json.map(view.get("share")));

    running = true;
    preview.getHolder().addCallback(new SurfaceHolder.Callback() {
      @Override public void surfaceCreated(SurfaceHolder h) { film(); }
      @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { stream.getGlInterface().setPreviewResolution(w, hh); }
      @Override public void surfaceDestroyed(SurfaceHolder h) { if (stream.isOnPreview()) stream.stopPreview(); }
    });
    if (preview.getHolder().getSurface().isValid()) film();
    if (youtubeKey().isEmpty()) askKey();
    radio = new Radio(this, true, this);
    if (prefs.getString("door", "").isEmpty()) prefs.edit().putString("door", Booth.secret()).apply();
    guest = new Booth(this, prefs.getString("door", ""), "");
    door = new Door(prefs.getString("door", ""), visitor(), Hotspot::near);
    wifi = new Hotspot(this, ui, this::refresh);
    mode(prefs.getBoolean("iphone", false));
    bright();
    ui.postDelayed(watch, 1500);
    if (recent && prefs.getBoolean("wanted", false)) live(true); // the app was closed by accident during a match
    refresh();
  }

  private MicrophoneSource sound() {
    mic = new MicrophoneSource();
    try (DataInputStream in = new DataInputStream(getAssets().open("break.pcm"))) {
      byte[] all = new byte[in.available()];
      in.readFully(all);
      jingle = new Jingle(all);
    } catch (IOException e) { jingle = new Jingle(new byte[0]); } // the stats still show, without music
    mic.setAudioEffect(jingle);
    return mic;
  }

  private String youtubeKey() { return prefs.getString("yt", ""); }

  private boolean prepare() {
    try { return stream.prepareVideo(WIDTH, HEIGHT, VIDEO, 30, 2) && stream.prepareAudio(44100, true, SOUND); }
    catch (RuntimeException e) { return false; }
  }

  /** After a stop, the encoders can refuse to get ready again. Then everything is set up from the start. */
  private void again(boolean ready) {
    if (ready || stream.isStreaming()) return;
    if (stream.isOnPreview()) stream.stopPreview();
    prepare();
    if (preview.getHolder().getSurface().isValid()) film();
  }

  private void film() {
    if (stream.isOnPreview()) return;
    boolean on = stream.isStreaming(); // then the score is already on the picture and must stay on it
    stream.startPreview(preview);
    if (!on) mount();
  }

  /** Puts the score on the picture. It is painted first, so no frame goes out without it. */
  private void mount() {
    overlay = new Layer(R.raw.layer);
    show = null;
    paint();
    overlay.setScale(100f, 100f);
    overlay.setPosition(0f, 0f);
    stream.getGlInterface().clearFilters();
    stream.getGlInterface().addFilter(overlay);
    dot = null;
    opening = null;
    if (tracking()) dots();
    if (stats) open();
    players();
  }

  /** The opening screen comes on over everything else, and only fades when the scorer closes it. */
  private void players() {
    boolean on = view.containsKey("open");
    if (!on) { if (opening != null) opening.on(false); return; }
    if (overlay == null) return;
    boolean first = opening == null;
    if (first) opening = new Fade(R.raw.opening);
    opening.setImage(ScoreBoard.opening(view, WIDTH, HEIGHT, photos));
    if (first) stream.getGlInterface().addFilter(opening);
    opening.on(true);
  }

  /** The match clock on the picture, empty between games. It stops by itself when no point has come for a while. */
  private String clock() {
    if (!view.containsKey("ck")) return "";
    long now = Json.num(view.get("ck"), 0) + Math.max(0, SystemClock.elapsedRealtime() - clockAt) / 1000;
    return ScoreBoard.clock(Math.min(now, Json.num(view.get("ckm"), 0)));
  }

  private String clockShown = "";
  private final Runnable second = new Runnable() {
    @Override public void run() {
      if (!running) return;
      if (!clock().equals(clockShown) && (stream.isStreaming() || stream.isOnPreview())) paint();
      ui.postDelayed(this, 1000 - (SystemClock.elapsedRealtime() - clockAt) % 1000);
    }
  };

  /** Brings the stats on, softly, on a layer above everything else. Closing them only tells that layer to fade. */
  private void open() {
    if (overlay == null) return;
    float[] shape = new float[6];
    Bitmap b = ScoreBoard.stats(view, WIDTH, HEIGHT, photos, shape);
    boolean first = show == null;
    if (first) show = new Show();
    show.shape(shape);
    show.lights(!hot());
    show.setImage(b);
    if (first) stream.getGlInterface().addFilter(show);
    show.on(true);
  }

  /* ---------- zoom and the other camera ---------- */

  private boolean front() { return camera != null && camera.getCameraFacing() == CameraHelper.Facing.FRONT; }

  private void zoom(float to) {
    if (usb != null || camera == null || !camera.isRunning()) return;
    Range<Float> r = camera.getZoomRange();
    float low = Math.max(.5f, r.getLower()), high = Math.min(8, r.getUpper());
    zoom = Math.max(low, Math.min(Math.max(low, high), to));
    if (Math.abs(zoom - 1) < .04f) zoom = 1;
    long now = SystemClock.elapsedRealtime();
    if (now - zoomSent > 40) { zoomSent = now; camera.setZoom(zoom); }
    ui.removeCallbacks(settle);
    ui.postDelayed(settle, 250);
    level.setText(String.format(java.util.Locale.US, "%.1fx", zoom));
  }

  private void step(boolean in) {
    float to = in ? zoom * 1.25f : zoom / 1.25f;
    zoom(zoom < 1 && to > 1 || zoom > 1 && to < 1 ? 1 : to); // never skips the normal view
  }

  /** After the last pinch: the exact zoom, and the ball tracker looks for the court again. */
  private final Runnable settle = () -> { if (!running || usb != null) return; camera.setZoom(zoom); tracker.lens(front(), zoom); };

  /** Works while live too: the stream carries on and viewers see the picture stand still for a moment. */
  private void turnAround() {
    try { camera.switchCamera(); } catch (RuntimeException e) { try { camera.switchCamera(); } catch (RuntimeException f) { /* watch() starts it again */ } }
    zoom = 1;
    level.setText("1.0x");
    tracker.lens(front(), zoom);
  }

  /** Two cameras: one tap changes them. With a USB camera plugged in, there is a list. */
  private void pickCamera() {
    if (usb == null && Usb.find(this) == null) { turnAround(); return; }
    choose("Camera", Arrays.asList("Back camera", "Front camera", "USB camera"), usb != null ? 2 : front() ? 1 : 0, i -> {
      if (i == 2) { if (usb == null) plugIn(); return; }
      boolean turn = front() != (i == 1);
      if (usb != null) unplug(turn); else if (turn) turnAround();
    });
  }

  private void plugIn() {
    if (Usb.find(this) == null) { say("No USB camera found. Unplug it and plug it in again."); return; }
    Usb u = new Usb(this, () -> { picture = true; say("The USB camera is filming."); tellScorer(); }, why -> { unplug(false); say(why); });
    usb = u; // before the change, so nothing tries to start the phone's own camera again
    tracker.usb(true);
    try { stream.changeVideoSource(u); ensure(u); }
    catch (RuntimeException e) { unplug(false); say("The USB camera can’t start."); return; }
    say("Starting the USB camera. Tap OK if this phone asks.");
  }

  /** Back to the phone's own camera. The USB camera gets a moment to let go of the picture first. */
  private void unplug(boolean turn) {
    Usb u = usb;
    if (u == null) return;
    u.stop();
    picture = false;
    refresh();
    ui.postDelayed(() -> {
      if (!running || usb != u) return;
      usb = null;
      try { stream.changeVideoSource(camera); if (turn) camera.switchCamera(); ensure(camera); }
      catch (RuntimeException e) { /* watch() starts it again */ }
      zoom = 1;
      level.setText("1.0x");
      tracker.usb(false);
      tracker.lens(front(), zoom);
      refresh();
    }, 800);
  }

  /** The library only starts a new camera if the old one was running at that moment. */
  private void ensure(VideoSource v) {
    if (!v.isRunning() && (stream.isOnPreview() || stream.isStreaming())) v.start(stream.getGlInterface().getSurfaceTexture());
  }

  /* ---------- the microphone ---------- */

  private static final List<Integer> PHONE = Arrays.asList(AudioDeviceInfo.TYPE_BUILTIN_MIC), USB_MIC = Arrays.asList(AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY), WIRED = Arrays.asList(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG);

  /** The mics that can be chosen now, one of each name. The first built-in one stands for the phone. */
  private Map<String, AudioDeviceInfo> mics() {
    Map<String, AudioDeviceInfo> all = new LinkedHashMap<>();
    if (audio == null) return all;
    for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
      int t = d.getType();
      CharSequence n = d.getProductName();
      String name = PHONE.contains(t) ? "This phone" : WIRED.contains(t) ? "Plugged-in mic" : USB_MIC.contains(t) ? "USB " + (n == null || n.length() == 0 ? "mic" : n) : null;
      if (name != null) all.putIfAbsent(name, d);
    }
    return all;
  }

  private String micName() {
    String m = prefs.getString("mic", "");
    return m.isEmpty() ? "Automatic" : m;
  }

  /** Works while live too. A chosen mic that isn't plugged in leaves the choice to the phone until it is back. */
  private void useMic() { if (mic != null) mic.setPreferredDevice(mics().get(prefs.getString("mic", ""))); }

  private void pickMic() {
    List<String> names = new ArrayList<>(Arrays.asList("Automatic"));
    names.addAll(mics().keySet());
    choose("Mic for the stream", names, names.indexOf(micName()), i -> {
      prefs.edit().putString("mic", i == 0 ? "" : names.get(i)).apply();
      useMic();
      refresh();
    });
  }

  private final AudioDeviceCallback plugs = new AudioDeviceCallback() {
    @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { useMic(); }
    @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) {
      useMic();
      String m = prefs.getString("mic", "");
      if (running && !m.isEmpty() && !mics().containsKey(m)) say(m + " was unplugged. The phone chooses the mic until it is back.");
    }
  };

  private boolean tracking() { return Boolean.TRUE.equals(view.get("ball")); }

  /** The landing mark has a layer of its own, so it can move without drawing the score again. */
  private void dots() {
    if (dot != null || overlay == null) return;
    dot = new Splash();
    stream.getGlInterface().addFilter(dot);
  }

  private void landed(Ball.Landing l, Pitch p) {
    if (!running || !tracking() || Boolean.TRUE.equals(view.get("warm"))) return; // before the match nothing is measured
    double[] m = new double[2], a = new double[2], b = new double[2];
    if (dot != null && !stats && !view.containsKey("end") && p.project(l.x, l.y, 0, m) && p.project(l.x - .2, l.y, 0, a) && p.project(l.x + .2, l.y, 0, b)) {
      double wide = Math.max(12, Math.abs(b[0] - a[0]) / 2), tall = 4; // as if painted on the court, but never too small to see
      if (p.project(l.x, l.y - .2, 0, a) && p.project(l.x, l.y + .2, 0, b)) tall = Math.max(4, Math.abs(b[1] - a[1]) / 2);
      dot.land((float) m[0], (float) m[1], (float) wide, (float) tall, l.in(Boolean.TRUE.equals(view.get("dbl"))));
    }
    if (l.serve) {
      serve = (int) Math.round(l.speed);
      paint();
      ui.removeCallbacks(quiet);
      ui.postDelayed(quiet, 4000);
    }
  }

  private final Runnable quiet = () -> { serve = 0; paint(); };
  private boolean hot() { return Build.VERSION.SDK_INT >= 29 && getSystemService(PowerManager.class).getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE; }

  @SuppressWarnings("deprecation") private int turn() { return getWindowManager().getDefaultDisplay().getRotation(); }

  private void paint() { clockShown = clock(); if (overlay != null) overlay.setImage(ScoreBoard.draw(view, WIDTH, HEIGHT, stats, serve, clockShown, photos)); }

  @Override protected void onResume() { super.onResume(); if (running) Filming.start(this); if (running && usb == null && stream.isOnPreview() && !camera.isRunning()) camera.restart(); }

  @Override protected void onDestroy() {
    super.onDestroy();
    running = false;
    wanted = false;
    Filming.stop(this);
    if (audio != null) audio.unregisterAudioDeviceCallback(plugs);
    if (online != null) online.stop();
    if (radio != null) { radio.stop(); door.stop(); wifi.stop(); }
    ui.removeCallbacksAndMessages(null);
    if (stream != null) { if (stream.isStreaming()) stream.stopStream(); stream.release(); }
  }

  private final Runnable watch = new Runnable() {
    @Override public void run() {
      picture = usb != null ? usb.live() : camera.isRunning();
      if (usb == null && !picture && (stream.isOnPreview() || stream.isStreaming())) try { camera.restart(); } catch (RuntimeException e) { /* another app has the camera, try again soon */ }
      if (usb == null && picture && Math.abs(camera.getZoom() - zoom) > .03f) camera.setZoom(zoom); // a camera that restarts forgets its zoom
      if (usb == null && !front()) tracker.check(camera, CameraActivity.this, turn(), hot());
      if (show != null) show.lights(!hot());
      if (wanted) prefs.edit().putLong("savedAt", System.currentTimeMillis()).apply();
      tellScorer();
      refresh();
      ui.postDelayed(this, 4000);
    }
  };

  /* ---------- the scoring phone ---------- */

  /** Either an Android phone over the direct link, or an iPhone over Wi-Fi. Only one of them can score at a time. */
  private void mode(boolean on) {
    iphone = on;
    setup = false;
    prefs.edit().putBoolean("iphone", on).apply();
    if (on) { radio.stop(); radioTrouble = ""; port = door.start(); wifi.start(); }
    else { door.stop(); wifi.stop(); radio.start(); }
    refresh();
  }

  private void tellScorer() { booth.report(); guest.report(); }

  /** An iPhone's scoring page. Its players and past matches are kept on this phone, together with this phone's own. */
  private Door.Host visitor() { return new Door.Host() {
    private final Store shared = new Store(new File(getFilesDir(), "scores")), own = new Store(new File(getFilesDir(), "iphone"));

    @Override public String page() {
      Map<String, Object> all = own.load();
      for (Map.Entry<String, Object> e : shared.load().entrySet()) if (e.getKey().contains(":")) all.put(e.getKey(), e.getValue());
      String start = "<script>const CL=" + Json.write(Json.of("token", prefs.getString("door", ""), "data", all)).replace("<", "\\u003c") + "</script><script>" + asset("browser.js") + "</script>";
      String html = asset("scorer.html");
      for (String f : new String[]{"live.js", "voice.js", "manual.js"}) html = html.replace("<script src=\"" + f + "\"></script>", "<script>" + asset(f) + "</script>");
      return html.replaceFirst("<script>", java.util.regex.Matcher.quoteReplacement(start + "<script>"));
    }

    @Override public boolean keep(String key, String value) {
      boolean both = key.contains(":");
      if (both) ScorerActivity.stale = true;
      return (both ? shared : own).keep(key, value);
    }

    @Override public boolean code(String typed) { boolean ok = guest.code(typed); ui.post(CameraActivity.this::refresh); return ok; }

    @Override public void open(Consumer<String> say) { ui.post(() -> guest.open(say)); }

    @Override public void hear(String text) { ui.post(() -> { if (running) { guest.hear(text); refresh(); } }); }

    @Override public void closed() { ui.post(() -> guest.closed()); }
  }; }

  private String asset(String name) {
    try (InputStream in = getAssets().open(name)) {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      byte[] b = new byte[16384];
      for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    } catch (IOException e) { return ""; }
  }

  @Override public void open(Consumer<String> say) { radioTrouble = ""; booth.open(say); }

  @Override public void hear(String text) { booth.hear(text); refresh(); }

  @Override public void closed() { booth.closed(); }

  @Override public void trouble(String why) { radioTrouble = why; refresh(); }

  @Override public void paired(boolean on) { paired = on; radioTrouble = ""; unlocked = false; if (running) { bright(); refresh(); } }

  @Override public void view(Map<String, Object> v) {
    view = v;
    clockAt = SystemClock.elapsedRealtime();
    prefs.edit().putString("view", Json.write(v)).putLong("savedAt", System.currentTimeMillis()).putLong("viewAt", System.currentTimeMillis()).apply();
    String id = Json.str(Json.map(v.get("brk")).get("id"));
    boolean fresh = !id.isEmpty() && !id.equals(shown);
    shown = id;
    stats = !id.isEmpty(); // they stay until the scorer closes them
    if (fresh) jingle.play(); else if (!stats) jingle.stop();
    if (!Boolean.TRUE.equals(v.get("pho"))) photos.clear();
    online.set(Json.map(v.get("share")));
    tracker.want(tracking());
    if (tracking()) dots();
    paint();
    if (stats) open(); else if (show != null) show.on(false);
    players();
  }

  /** Kept only while this screen is open, and only while the scorer shows photos. */
  @Override public void photo(String key, String data) {
    if (!Boolean.TRUE.equals(view.get("pho"))) return;
    try {
      byte[] jpeg = Base64.decode(data, Base64.DEFAULT);
      Bitmap b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
      if (b == null) return;
      if (photos.size() >= 8) photos.remove(photos.keySet().iterator().next());
      photos.put(key, b);
      if (view.containsKey("end")) paint(); else if (view.containsKey("open")) players(); else if (stats) open();
    } catch (IllegalArgumentException e) { /* a damaged photo: the initials show instead */ }
  }

  @Override public Map<String, Object> report() {
    BatteryManager b = getSystemService(BatteryManager.class);
    return Json.of("picture", picture, "batt", b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), "chg", b.isCharging(), "hot", hot(), "ball", tracker.state(), "has", new ArrayList<Object>(photos.keySet()), "net", online.state(), "tok", online.token(),
        "yt", !wanted ? "off" : sending ? "live" : accepted ? "retry" : "starting", "error", error);
  }

  /* ---------- YouTube ---------- */

  @Override public void live(boolean ask) {
    boolean on = ask && !youtubeKey().isEmpty();
    error = ask && !on ? "The camera phone has no YouTube key yet." : "";
    if (booth != null) prefs.edit().putBoolean("wanted", on).putString("lastLive", booth.lastLive()).putLong("savedAt", System.currentTimeMillis()).apply();
    if (on != wanted) {
      wanted = on;
      sending = accepted = false;
      fails = 0;
      rate = 0;
      if (on) go(); else if (stream.isStreaming()) again(stream.stopStream());
    }
    refresh();
  }

  private void go() {
    if (!wanted || stream.isStreaming()) return;
    boolean bare = !stream.isOnPreview();
    stream.getStreamClient().setReTries(1000000);
    try { stream.startStream(YOUTUBE + youtubeKey()); if (bare) mount(); }
    catch (RuntimeException e) { fail("The camera phone couldn’t start its video encoder. Close other apps and try again."); }
  }

  private void fail(String why) { live(false); error = why; tellScorer(); refresh(); }

  @Override public void onConnectionStarted(String url) { }

  @Override public void onConnectionSuccess() { ui.post(() -> { if (!wanted) return; sending = accepted = true; fails = 0; tellScorer(); refresh(); }); }

  @Override public void onConnectionFailed(String reason) {
    ui.post(() -> {
      if (!wanted) return;
      sending = false;
      fails++;
      if (!accepted && fails > 4) { fail("YouTube didn’t accept the stream. Check the camera phone’s internet, that live streaming is turned on for the channel, and that the key is the newest one from YouTube Studio."); return; }
      if (!stream.getStreamClient().reTry(Math.min(fails, 5) * 3000L, reason, null)) { again(stream.stopStream()); ui.postDelayed(this::go, 5000); }
      tellScorer();
      refresh();
    });
  }

  @Override public void onDisconnect() { }

  @Override public void onAuthError() { ui.post(() -> { if (wanted) fail("YouTube refused the stream key. On the camera phone, tap YouTube key and paste the key from YouTube Studio again."); }); }

  @Override public void onAuthSuccess() { }

  @Override public void onNewBitrate(long b) { rate = b; if (sending) bitrate.adaptBitrate(b, stream.getStreamClient().hasCongestion()); }
}
