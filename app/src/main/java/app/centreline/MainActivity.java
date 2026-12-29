package app.centreline;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** First screen: sign in with Google once, then choose what this phone does. */
public class MainActivity extends Activity {
  private Account account;
  private MediaPlayer music;
  private Button mute;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    account = new Account(this);
    show();
  }

  private void show() {
    quiet();
    if (account.needed()) { welcome(); return; }
    LinearLayout l = Ui.column(this, 24);
    l.setGravity(Gravity.START);
    roles(l);
    ScrollView s = new ScrollView(this);
    s.setBackgroundColor(Ui.BAND);
    s.setFitsSystemWindows(true);
    s.addView(l);
    setContentView(s);
  }

  /** The front page looks and sounds like the end of the advert. */
  private void welcome() {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(0xFF04161A);
    ImageView court = new ImageView(this);
    court.setImageResource(R.drawable.court);
    court.setScaleType(ImageView.ScaleType.CENTER_CROP);
    root.addView(court, new FrameLayout.LayoutParams(-1, -1));

    LinearLayout l = Ui.column(this, 24);
    l.setGravity(Gravity.CENTER);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.logo);
    l.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 120), Ui.dp(this, 120)));
    TextView name = centre("Centreline", 60, Color.WHITE);
    name.setTypeface(Typeface.DEFAULT_BOLD);
    name.setMaxLines(1);
    name.setAutoSizeTextTypeUniformWithConfiguration(28, 60, 2, TypedValue.COMPLEX_UNIT_SP);
    l.addView(name, tall(76, 14));
    TextView line = centre("Live Tennis, Live Score, Live Analytics", 21, Color.WHITE);
    line.setMaxLines(1);
    line.setAutoSizeTextTypeUniformWithConfiguration(12, 21, 1, TypedValue.COMPLEX_UNIT_SP);
    l.addView(line, tall(30, 2));

    boolean google = account.google();
    TextView problem = centre("", 17, Ui.BALL);
    Button go = Ui.button(this, google ? "Continue with Google" : "Start", google ? Color.WHITE : Ui.BALL, Ui.INK, null);
    go.setOnClickListener(v -> {
      if (!google) { account.started(); show(); return; }
      go.setEnabled(false);
      problem.setText("");
      account.signIn(this, why -> {
        if (isFinishing() || isDestroyed()) return;
        if (why == null) { show(); return; }
        go.setEnabled(true);
        problem.setText(why);
      });
    });
    l.addView(go, Ui.wide(this, 36));
    l.addView(problem, Ui.wide(this, 12));
    if (google) l.addView(centre("New here? This signs you up too. Centreline keeps your name and email on this phone and never sees your password.", 15, 0xDDFFFFFF), Ui.wide(this, 6));

    ScrollView s = new ScrollView(this);
    s.setFillViewport(true);
    s.setFitsSystemWindows(true);
    s.addView(l);
    root.addView(s, new FrameLayout.LayoutParams(-1, -1));
    FrameLayout top = new FrameLayout(this);
    top.setFitsSystemWindows(true);
    mute = Ui.button(this, "Mute", 0x33FFFFFF, Color.WHITE, v -> quiet());
    FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
    corner.setMargins(0, Ui.dp(this, 12), Ui.dp(this, 12), 0);
    top.addView(mute, corner);
    root.addView(top, new FrameLayout.LayoutParams(-1, -2));
    setContentView(root);

    logo.setScaleX(0.7f);
    logo.setScaleY(0.7f);
    logo.setAlpha(0f);
    logo.animate().scaleX(1).scaleY(1).alpha(1).setDuration(500);
    for (TextView t : new TextView[]{name, line}) {
      t.setAlpha(0f);
      t.setTranslationY(Ui.dp(this, 30));
      t.animate().alpha(1).translationY(0).setStartDelay(t == name ? 150 : 500).setDuration(500);
    }
    play();
  }

  private TextView centre(String s, float size, int color) {
    TextView t = Ui.text(this, s, size, color, false);
    t.setGravity(Gravity.CENTER);
    return t;
  }

  private LinearLayout.LayoutParams tall(int height, int top) {
    LinearLayout.LayoutParams p = Ui.wide(this, top);
    p.height = Ui.dp(this, height);
    return p;
  }

  /* ---------- the advert's music, once, on the front page only ---------- */

  private void play() {
    if (getSystemService(AudioManager.class).getRingerMode() != AudioManager.RINGER_MODE_NORMAL) { quiet(); return; } // the phone is on silent
    setVolumeControlStream(AudioManager.STREAM_MUSIC);
    music = MediaPlayer.create(this, R.raw.theme);
    if (music == null) { quiet(); return; }
    music.setVolume(0.7f, 0.7f);
    music.setOnCompletionListener(m -> quiet());
    music.start();
  }

  private void quiet() {
    if (music != null) { music.release(); music = null; }
    if (mute != null) mute.setVisibility(View.GONE);
  }

  @Override protected void onPause() { super.onPause(); quiet(); }

  private void roles(LinearLayout l) {
    l.addView(Ui.text(this, "What will this phone do?", 32, Color.WHITE, true), Ui.wide(this, 24));
    l.addView(choice("Camera phone", "Films the court and streams to YouTube. Hang it behind the baseline.", CameraActivity.class), Ui.wide(this, 20));
    l.addView(choice("Scoring phone", "Enters the score. Keep it in your hand.", ScorerActivity.class), Ui.wide(this, 14));
    if (account.name().isEmpty()) return;
    l.addView(Ui.text(this, "Signed in as " + account.name(), 16, 0xCCFFFFFF, false), Ui.wide(this, 32));
    l.addView(Ui.button(this, "Sign out", 0x24FFFFFF, Color.WHITE, v -> account.signOut(this, this::show)), Ui.wide(this, 10));
  }

  private LinearLayout choice(String title, String about, Class<?> screen) {
    LinearLayout b = Ui.column(this, 24);
    b.setGravity(Gravity.START);
    b.setBackground(Ui.box(this, Color.WHITE));
    b.addView(Ui.text(this, title, 30, Ui.INK, true));
    b.addView(Ui.text(this, about, 17, Ui.INK, false));
    b.setContentDescription(title + ". " + about);
    b.setFocusable(true);
    b.setClickable(true);
    b.setOnClickListener(v -> startActivity(new Intent(this, screen)));
    return b;
  }
}
