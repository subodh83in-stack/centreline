package app.centreline;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
  static final int BAND = Color.rgb(15, 79, 75), INK = Color.rgb(14, 43, 51), BALL = Color.rgb(230, 240, 74), RED = Color.rgb(201, 66, 28);

  static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

  static GradientDrawable box(Context c, int color) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(c, 8));
    return d;
  }

  static TextView text(Context c, String s, float size, int color, boolean bold) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    if (bold) t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    return t;
  }

  static Button button(Context c, String s, int back, int color, View.OnClickListener tap) {
    Button b = new Button(c);
    b.setText(s);
    b.setAllCaps(false);
    b.setTextSize(17);
    b.setTextColor(color);
    b.setBackground(box(c, back));
    b.setMinHeight(dp(c, 52));
    b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
    b.setOnClickListener(tap);
    return b;
  }

  static LinearLayout column(Context c, int pad) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setGravity(Gravity.CENTER_HORIZONTAL);
    int p = dp(c, pad);
    l.setPadding(p, p, p, p);
    return l;
  }

  static LinearLayout.LayoutParams wide(Context c, int top) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    p.topMargin = dp(c, top);
    return p;
  }
}
