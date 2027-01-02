package app.centreline;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Draws the TV-style score at the bottom left of the picture, on a see-through image the size of the video. */
final class ScoreBoard {
  private static final int DARK = Color.rgb(11, 47, 58), MID = Color.rgb(43, 75, 85), BALL = Color.rgb(230, 240, 74), CLAY = Color.rgb(255, 150, 105), DIM = 0xCCFFFFFF,
      GLASS = 0xB30B2F3A, GLASS_NOW = 0xBF3A5660, GLASS_WHITE = 0xB3FFFFFF; // the score lets 30% of the court through
  private static final String DOWNLOAD = "Download to", STREAM = "stream your match";

  private static final class Column {
    final float width; final String[] text; final int back; final int[] ink;
    Column(float width, String a, String b, int back, int inkA, int inkB) { this.width = width; text = new String[]{a, b}; this.back = back; ink = new int[]{inkA, inkB}; }
  }

  /**
   * The match stats between games, on an image of their own that Show moves the lights over. The score stays visible below.
   * shape gets the left and right edge of the stats, then the top and bottom of each row of photos. The two faces of the sign
   * are at the bottom: the name where it belongs, the message beside it for Show to fetch.
   */
  static Bitmap stats(Map<String, Object> v, int w, int h, Map<String, Bitmap> photos, float[] shape) {
    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bmp);
    float u = h / 720f;
    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), r = new Paint(Paint.ANTI_ALIAS_FLAG);
    t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    stats(c, v, w, u, t, r, photos, shape);
    float top = 634.5f * u, tall = 62 * u, wide = 213 * u, left = 1035.5f * u, back = 793.5f * u;
    r.setColor(GLASS);
    c.drawRoundRect(left, top, left + wide, top + tall, 10 * u, 10 * u, r);
    logo(c, left + 9 * u, top + 9 * u, 44 * u, r);
    text(c, t, "Centreline", left + 64 * u, top + 42 * u, 31 * u, Color.WHITE, Paint.Align.LEFT, wide - 74 * u);
    r.setColor(BALL);
    c.drawRoundRect(back, top, back + wide, top + tall, 10 * u, 10 * u, r);
    text(c, t, DOWNLOAD, back + wide / 2, top + 27 * u, 23 * u, 0xFF17230A, Paint.Align.CENTER, wide - 16 * u);
    text(c, t, STREAM, back + wide / 2, top + 51 * u, 23 * u, 0xFF17230A, Paint.Align.CENTER, wide - 16 * u);
    return bmp;
  }

  private static void stats(Canvas c, Map<String, Object> v, int w, float u, Paint t, Paint r, Map<String, Bitmap> photos, float[] shape) {
    Map<String, Object> b = Json.map(v.get("brk"));
    List<Object> rows = Json.list(b.get("rows")), names = Json.list(v.get("n")), flags = Json.list(v.get("fl"));
    if (rows.isEmpty() || names.size() != 2) return;
    List<Object> pics = Json.list(b.get("pics"));
    float width = (pics.isEmpty() ? 720 : 688) * u, x = (w - width) / 2, y = 30 * u, pad = 34 * u, in = width - 2 * pad, row = (rows.size() > 6 ? 54 : 62) * u, head = 116 * u;
    shape[0] = x / u;
    shape[1] = (x + width) / u;
    shape[2] = shape[3] = shape[4] = shape[5] = 0;
    if (pics.size() == 2 || pics.size() == 4) {
      float all = (head + rows.size() * row + 14 * u) / u, each = pics.size() / 2, one = (all - (each - 1) * 8) / each, face = one - (each == 1 ? 62 : 46) - 9;
      shape[2] = 30; shape[3] = 30 + face;
      if (each == 2) { shape[4] = 30 + one + 8; shape[5] = shape[4] + face; }
    }
    if (pics.size() == 2 || pics.size() == 4) for (int i = 0; i < pics.size(); i++) card(c, Json.map(pics.get(i)), i, pics.size() / 2, x, width, y, head + rows.size() * row + 14 * u, u, t, r, photos);
    r.setColor(0xF20B2F3A);
    c.drawRoundRect(x, y, x + width, y + head + rows.size() * row + 14 * u, 14 * u, 14 * u, r);
    String title = Json.str(b.get("t")), took = Json.str(b.get("d"));
    t.setTextSize(26 * u);
    float said = t.measureText(title), pill = took.isEmpty() ? 0 : t.measureText(took) + 22 * u, from = x + (width - said - (pill == 0 ? 0 : pill + 16 * u)) / 2;
    text(c, t, title, from, y + 42 * u, 26 * u, 0xCCFFFFFF, Paint.Align.LEFT, in);
    if (pill > 0) { // how long the match has been going
      r.setColor(Color.WHITE);
      c.drawRoundRect(from + said + 16 * u, y + 16 * u, from + said + 16 * u + pill, y + 50 * u, 5 * u, 5 * u, r);
      text(c, t, took, from + said + 16 * u + pill / 2, y + 42 * u, 26 * u, DARK, Paint.Align.CENTER, pill);
    }
    text(c, t, pics.isEmpty() ? flagged(names.get(0), flag(flags, 0)) : Json.str(names.get(0)), x + pad, y + 86 * u, 38 * u, BALL, Paint.Align.LEFT, in * 0.48f);
    text(c, t, pics.isEmpty() ? flagged(names.get(1), flag(flags, 1)) : Json.str(names.get(1)), x + width - pad, y + 86 * u, 38 * u, CLAY, Paint.Align.RIGHT, in * 0.48f);
    for (int i = 0; i < rows.size(); i++) {
      List<Object> k = Json.list(rows.get(i));
      if (k.size() != 5) continue;
      float line = y + head + i * row + 28 * u, bar = line + 10 * u, gap = 6 * u;
      text(c, t, Json.str(k.get(1)), x + pad, line, 32 * u, Color.WHITE, Paint.Align.LEFT, in / 4);
      text(c, t, Json.str(k.get(2)), x + width - pad, line, 32 * u, Color.WHITE, Paint.Align.RIGHT, in / 4);
      text(c, t, Json.str(k.get(0)), x + width / 2, line, 26 * u, Color.WHITE, Paint.Align.CENTER, in / 2);
      int one = Json.num(k.get(3), 0), all = one + Json.num(k.get(4), 0);
      float mid = x + pad + (in - gap) * (all == 0 ? 0.5f : (float) one / all);
      r.setColor(all == 0 ? MID : BALL);
      c.drawRect(x + pad, bar, mid, bar + 9 * u, r);
      r.setColor(all == 0 ? MID : CLAY);
      c.drawRect(mid + gap, bar, x + width - pad, bar + 9 * u, r);
    }
  }

  /** One photo filling a box, or the player's initials. */
  private static void face(Canvas c, Map<String, Object> p, float left, float top, float wide, float tall, Paint t, Paint r, Map<String, Bitmap> photos) {
    r.setColor(0xFFCFE0DD);
    c.drawRect(left, top, left + wide, top + tall, r);
    Bitmap b = photos.get(Json.str(p.get("k")));
    if (b != null) {
      float z = Math.max(wide / b.getWidth(), tall / b.getHeight()); // what sticks out is cut off, more from the bottom than from the head
      int w = Math.min(b.getWidth(), Math.round(wide / z)), h = Math.min(b.getHeight(), Math.round(tall / z)), a = (b.getWidth() - w) / 2, d = (b.getHeight() - h) / 5;
      c.drawBitmap(b, new Rect(a, d, a + w, d + h), new RectF(left, top, left + wide, top + tall), new Paint(Paint.FILTER_BITMAP_FLAG));
    } else {
      float size = Math.min(wide, tall) * .37f;
      text(c, t, Json.str(p.get("i")), left + wide / 2, top + tall / 2 + size * .36f, size, 0xFF0F4F4B, Paint.Align.CENTER, wide * .8f);
    }
  }

  /** One side of the thank-you screen, standing on the strip at floor: one player, or two partners side by side. Returns its right edge. */
  private static float side(Canvas c, List<Object> pics, int who, String label, boolean big, float x, float floor, float u, Paint t, Paint r, Map<String, Bitmap> photos) {
    int each = pics.size() / 2;
    boolean two = each == 2;
    float wide = (big ? two ? 213 : 287 : two ? 147 : 180) * u, tall = (big ? two ? 247 : 313 : two ? 157 : 180) * u, gap = 4 * u, edge = big ? 5 * u : 0;
    float name = (big ? two ? 27 : 36 : two ? 20 : 25) * u, sub = (big ? 25 : 19) * u, all = wide * each + gap * (each - 1);
    float foot = name * 1.45f + (label.isEmpty() ? 6 * u : sub * 1.45f), top = floor - foot - tall, left = x + edge;
    if (big) { r.setColor(BALL); c.drawRoundRect(x, top - edge, left + all + edge, floor + 30 * u, 15 * u, 15 * u, r); }
    c.save();
    Path round = new Path();
    round.addRoundRect(new RectF(left, top, left + all, floor + 30 * u), 12 * u, 12 * u, Path.Direction.CW);
    c.clipPath(round);
    r.setColor(DARK);
    c.drawRect(left, top, left + all, floor, r);
    for (int i = 0; i < each; i++) {
      Map<String, Object> p = Json.map(pics.get(who + 2 * i));
      float a = left + i * (wide + gap);
      face(c, p, a, top, wide, tall, t, r, photos);
      text(c, t, flagged(p.get("n"), Json.str(p.get("f"))), a + wide / 2, top + tall + name * 1.15f, name, Color.WHITE, Paint.Align.CENTER, wide - 12 * u);
    }
    if (!label.isEmpty()) text(c, t, label, left + all / 2, top + tall + name * 1.4f + sub, sub, big ? BALL : 0xC8FFFFFF, Paint.Align.CENTER, all);
    c.restore();
    return left + all + edge;
  }

  /** After the match: who won, the score and a thank you along the bottom, the players above it, and the court still in view. */
  private static void end(Canvas c, Map<String, Object> v, int w, int h, float u, Paint t, Paint r, Map<String, Bitmap> photos) {
    Map<String, Object> e = Json.map(v.get("end"));
    List<Object> pics = Json.list(e.get("pics"));
    int won = Json.num(e.get("w"), 0) == 1 ? 1 : 0;
    float floor = h - 167 * u;
    if (pics.size() == 2 || pics.size() == 4) {
      boolean two = pics.size() == 4, last = Boolean.TRUE.equals(e.get("last"));
      float x = side(c, pics, won, two ? "Winners" : "Winner", true, 60 * u, floor, u, t, r, photos);
      side(c, pics, 1 - won, e.containsKey("lo") ? Json.str(e.get("lo")) : !last ? "" : two ? "Runners-up" : "Runner-up", false, x + 14 * u, floor, u, t, r, photos);
    }
    r.setColor(DARK);
    c.drawRect(0, floor, w, h, r);
    r.setColor(BALL);
    c.drawRect(0, floor, w, floor + 5 * u, r);
    // the thank you
    float mid = floor + 86 * u, bw = 496 * u, bx = w - 32 * u - bw, icon = 80 * u, ix = bx + 16 * u, iy = mid - icon / 2, tx = ix + icon + 18 * u, room = bx + bw - 20 * u - tx;
    c.drawRoundRect(bx, mid - 56 * u, bx + bw, mid + 56 * u, 14 * u, 14 * u, r);
    logo(c, ix, iy, icon, r);
    text(c, t, "Thank you for watching", tx, mid - 4 * u, 34 * u, 0xFF17230A, Paint.Align.LEFT, room);
    text(c, t, "Centreline, coming soon to Google Play", tx, mid + 28 * u, 22 * u, 0xFF17230A, Paint.Align.LEFT, room);
    // the result, on one line when it fits
    String title = Json.str(e.get("t")), score = Json.str(e.get("sc")), event = Json.str(v.get("ev"));
    float x = 60 * u, space = bx - 26 * u - x;
    t.setTextSize(58 * u);
    float a = t.measureText(title), b = t.measureText(score);
    if (a + b + 18 * u <= space) {
      float y = mid + (event.isEmpty() ? 20 : 4) * u;
      text(c, t, title, x, y, 58 * u, Color.WHITE, Paint.Align.LEFT, space);
      text(c, t, score, x + a + 18 * u, y, 58 * u, BALL, Paint.Align.LEFT, space);
      if (!event.isEmpty()) text(c, t, event, x, mid + 42 * u, 26 * u, 0xD0FFFFFF, Paint.Align.LEFT, space);
    } else {
      float y = mid - (event.isEmpty() ? 4 : 18) * u;
      text(c, t, title, x, y, 48 * u, Color.WHITE, Paint.Align.LEFT, space);
      text(c, t, score, x, y + 44 * u, 40 * u, BALL, Paint.Align.LEFT, space);
      if (!event.isEmpty()) text(c, t, event, x, y + 76 * u, 22 * u, 0xD0FFFFFF, Paint.Align.LEFT, space);
    }
  }

  /** The app's icon: a court seen from above and a ball. */
  private static void logo(Canvas c, float x, float y, float s, Paint r) {
    r.setColor(0xFF1D766F);
    c.drawRoundRect(x, y, x + s, y + s, s * .22f, s * .22f, r);
    float l = x + s * .24f, e = x + s * .76f, a = y + s * .13f, b = y + s * .87f, k = s * .03f, mid = y + s * .5f, m = x + s * .5f;
    r.setColor(Color.WHITE);
    c.drawRect(l - k, a - k, e + k, b + k, r);
    r.setColor(0xFF2D6AB5);
    c.drawRect(l, a, e, b, r);
    r.setColor(Color.WHITE);
    c.drawRect(l, y + s * .3f, e, y + s * .3f + k, r);
    c.drawRect(l, y + s * .7f - k, e, y + s * .7f, r);
    c.drawRect(m - k / 2, y + s * .3f, m + k / 2, y + s * .7f, r);
    c.drawRect(x + s * .18f, mid - k / 2, x + s * .82f, mid + k / 2, r);
    r.setColor(BALL);
    c.drawCircle(x + s * .64f, y + s * .635f, s * .095f, r);
  }

  /** A player's photo beside the stats, or the initials: the first side on the left, the second on the right, partners one above the other. */
  private static void card(Canvas c, Map<String, Object> p, int i, int each, float x, float width, float y, float height, float u, Paint t, Paint r, Map<String, Bitmap> photos) {
    float gap = 8 * u, wide = 227 * u, tall = (height - (each - 1) * gap) / each, left = i % 2 == 0 ? x - gap - wide : x + width + gap, top = y + i / 2 * (tall + gap), strip = (each == 1 ? 62 : 46) * u, face = tall - strip - 9 * u;
    c.save();
    Path round = new Path();
    round.addRoundRect(new RectF(left, top, left + wide, top + tall), 14 * u, 14 * u, Path.Direction.CW);
    c.clipPath(round);
    face(c, p, left, top, wide, face, t, r, photos);
    r.setColor(DARK);
    c.drawRect(left, top + face, left + wide, top + tall, r);
    text(c, t, flagged(p.get("n"), Json.str(p.get("f"))), left + wide / 2, top + face + strip * .68f, (each == 1 ? 31 : 26) * u, Color.WHITE, Paint.Align.CENTER, wide - 20 * u);
    r.setColor(i % 2 == 0 ? BALL : CLAY);
    c.drawRect(left, top + tall - 9 * u, left + wide, top + tall, r);
    c.restore();
  }

  private static void text(Canvas c, Paint t, String s, float x, float y, float size, int ink, Paint.Align align, float room) {
    t.setTextSize(size);
    float wide = t.measureText(s);
    if (wide > room) t.setTextSize(size * room / wide);
    t.setColor(ink);
    t.setTextAlign(align);
    c.drawText(s, x, y, t);
  }

  private static String flag(List<Object> flags, int i) { return i < flags.size() ? Json.str(flags.get(i)) : ""; }

  private static String flagged(Object name, String flag) { return flag.isEmpty() ? Json.str(name) : Json.str(name) + " " + flag; }

  /** Before the match: who plays whom. Opening blurs the court behind it. */
  static Bitmap opening(Map<String, Object> v, int w, int h, Map<String, Bitmap> photos) {
    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bmp);
    float u = h / 720f, mid = w / 2f;
    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), r = new Paint(Paint.ANTI_ALIAS_FLAG);
    t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    Map<String, Object> o = Json.map(v.get("open"));
    String title = Json.str(o.get("t")), sub = Json.str(o.get("s"));
    if (title.isEmpty() && !sub.isEmpty()) { title = sub; sub = ""; }
    if (title.isEmpty()) title = "Centreline tennis";
    text(c, t, title, mid, (sub.isEmpty() ? 104 : 84) * u, 56 * u, Color.WHITE, Paint.Align.CENTER, w - 120 * u);
    if (!sub.isEmpty()) text(c, t, sub, mid, 126 * u, 30 * u, BALL, Paint.Align.CENTER, w - 120 * u);
    List<Object> pics = Json.list(o.get("pics"));
    int each = pics.size() / 2;
    float wide = 374 * u, top = 158 * u, tall = 466 * u, foot = (each == 2 ? 60 : 74) * u, edge = 11 * u, gap = 4 * u;
    if (pics.size() == 2 || pics.size() == 4) for (int i = 0; i < 2; i++) {
      float left = i == 0 ? 140 * u : w - 140 * u - wide, one = (wide - gap * (each - 1)) / each;
      c.save();
      Path round = new Path();
      round.addRoundRect(new RectF(left, top, left + wide, top + tall), 15 * u, 15 * u, Path.Direction.CW);
      c.clipPath(round);
      r.setColor(DARK);
      c.drawRect(left, top, left + wide, top + tall, r);
      StringBuilder n = new StringBuilder();
      String f = Json.str(Json.map(pics.get(i)).get("f"));
      for (int k = 0; k < each; k++) {
        Map<String, Object> p = Json.map(pics.get(i + 2 * k));
        face(c, p, left + k * (one + gap), top, one, tall - foot - edge, t, r, photos);
        n.append(k > 0 ? " / " : "").append(Json.str(p.get("n")));
        if (!f.equals(Json.str(p.get("f")))) f = "";
      }
      text(c, t, flagged(n.toString(), f), left + wide / 2, top + tall - edge - foot * .29f, (each == 2 ? 34 : 42) * u, Color.WHITE, Paint.Align.CENTER, wide - 24 * u);
      r.setColor(i == 0 ? BALL : CLAY);
      c.drawRect(left, top + tall - edge, left + wide, top + tall, r);
      c.restore();
    }
    float y = top + (tall - foot - edge) / 2 + 14 * u;
    r.setColor(0x40FFFFFF);
    c.drawCircle(mid, y, 83 * u, r);
    r.setColor(Color.WHITE);
    c.drawCircle(mid, y, 73 * u, r);
    text(c, t, "vs", mid, y + 25 * u, 82 * u, DARK, Paint.Align.CENTER, 130 * u);
    text(c, t, Json.str(o.get("f")), mid, 682 * u, 27 * u, Color.WHITE, Paint.Align.CENTER, 560 * u);
    float a = 1035.5f * u, b = 640 * u;
    r.setColor(GLASS);
    c.drawRoundRect(a, b, a + 213 * u, b + 58 * u, 10 * u, 10 * u, r);
    logo(c, a + 8 * u, b + 8 * u, 42 * u, r);
    text(c, t, "Centreline", a + 62 * u, b + 40 * u, 31 * u, Color.WHITE, Paint.Align.LEFT, 140 * u);
    return bmp;
  }

  /** What the match clock says, such as 1:04:09. */
  static String clock(long sec) { return String.format(java.util.Locale.US, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60); }

  /** serve is a speed in km/h for the top right corner, or 0. With stats, the photos need that corner. clock is empty between games. */
  static Bitmap draw(Map<String, Object> v, int w, int h, boolean stats, int serve, String clock, Map<String, Bitmap> photos) {
    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bmp);
    float u = h / 720f;
    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), r = new Paint(Paint.ANTI_ALIAS_FLAG);
    t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    if (!Boolean.TRUE.equals(v.get("go")) || v.containsKey("open")) return bmp;
    if (v.containsKey("end")) { end(c, v, w, h, u, t, r, photos); return bmp; }
    if (serve > 0 && !(stats && !Json.list(Json.map(v.get("brk")).get("pics")).isEmpty())) {
      float right = w - 32 * u, top = 30 * u, wide = 212 * u, tall = 92 * u;
      r.setColor(0xF20B2F3A);
      c.drawRoundRect(right - wide, top, right, top + tall, 10 * u, 10 * u, r);
      text(c, t, "Serve", right - wide + 18 * u, top + 30 * u, 22 * u, Color.WHITE, Paint.Align.LEFT, wide);
      text(c, t, String.valueOf(serve), right - wide + 18 * u, top + 78 * u, 50 * u, BALL, Paint.Align.LEFT, wide / 2);
      text(c, t, "km/h", right - 18 * u, top + 78 * u, 26 * u, Color.WHITE, Paint.Align.RIGHT, wide / 2);
    }
    boolean over = v.get("win") != null, warm = Boolean.TRUE.equals(v.get("warm"));
    {
      List<Object> names = Json.list(v.get("n")), flags = Json.list(v.get("fl")), g = Json.list(v.get("g")), p = Json.list(v.get("p"));
      if (names.size() == 2) {
        float k = .7f * u; // everything in the score box is 30% smaller than it first was, so more of the court shows
        t.setTextSize(33 * k);
        boolean flagged = !flag(flags, 0).isEmpty() || !flag(flags, 1).isEmpty();
        float mark = flagged ? 43 * k : 0, nameWidth = Math.max(t.measureText(Json.str(names.get(0))), t.measureText(Json.str(names.get(1)))) + 58 * k + mark;
        List<Column> cols = new ArrayList<>();
        for (Object o : Json.list(v.get("sets"))) {
          Map<String, Object> s = Json.map(o);
          List<Object> games = Json.list(s.get("g"));
          int won = Json.num(s.get("w"), 0);
          if (games.size() == 2) cols.add(new Column(48 * k, Json.str(games.get(0)), Json.str(games.get(1)), GLASS, won == 0 ? Color.WHITE : DIM, won == 1 ? Color.WHITE : DIM));
        }
        if (!over && !warm && g.size() == 2 && p.size() == 2) {
          cols.add(new Column(50 * k, Json.str(g.get(0)), Json.str(g.get(1)), GLASS_NOW, Color.WHITE, Color.WHITE));
          cols.add(new Column(68 * k, Json.str(p.get(0)), Json.str(p.get(1)), GLASS_WHITE, DARK, DARK));
        }
        String event = Json.str(v.get("ev"));
        boolean timed = Boolean.TRUE.equals(v.get("clk"));
        float row = 52 * k, left = 32 * u, top = h - (event.isEmpty() && !timed ? 24 : 45.5f) * u - 2 * row, drop = -(t.ascent() + t.descent()) / 2, after = left;
        if (!event.isEmpty()) {
          t.setTextSize(13.4f * u);
          float room = 760 * u, wide = Math.min(room, t.measureText(event));
          r.setColor(GLASS);
          c.drawRect(left, top + 2 * row + 2 * u, left + wide + 20 * u, top + 2 * row + 21.5f * u, r);
          text(c, t, event, left + 10 * u, top + 2 * row + 16.3f * u, 13.4f * u, Color.WHITE, Paint.Align.LEFT, room);
          after = left + wide + 20 * u;
        }
        if (timed && !clock.isEmpty()) { // as wide as its figures need, with room for each to change
          t.setTextSize(13.4f * u);
          float wide = t.measureText(clock.replaceAll("[0-9]", "0")) + 16 * u;
          r.setColor(0xE0FFFFFF);
          c.drawRect(after, top + 2 * row + 2 * u, after + wide, top + 2 * row + 21.5f * u, r);
          text(c, t, clock, after + 8 * u, top + 2 * row + 16.3f * u, 13.4f * u, DARK, Paint.Align.LEFT, wide);
        }
        String tab = warm ? "Warm-up" : over ? "" : Json.str(v.get("imp"));
        if (!tab.isEmpty()) { // one point from a break, the set or the match
          boolean big = Boolean.TRUE.equals(v.get("top"));
          t.setTextSize(20.7f * u);
          float wide = t.measureText(tab) + 27 * u, high = 30.7f * u;
          Path shape = new Path();
          shape.addRoundRect(new RectF(left, top - high, left + wide, top), new float[]{5 * u, 5 * u, 5 * u, 5 * u, 0, 0, 0, 0}, Path.Direction.CW);
          r.setColor(big ? 0xFFD3201C : BALL);
          c.drawPath(shape, r);
          text(c, t, tab, left + 13.5f * u, top - 8.2f * u, 20.7f * u, big ? Color.WHITE : 0xFF17230A, Paint.Align.LEFT, wide);
        }
        t.setTextSize(33 * k);
        float x = left;
        r.setColor(GLASS);
        c.drawRect(x, top, x + nameWidth, top + 2 * row, r);
        for (Column q : cols) { r.setColor(q.back); c.drawRect(x + nameWidth, top, x + nameWidth + q.width, top + 2 * row, r); x += q.width; }
        for (int i = 0; i < 2; i++) {
          x = left;
          float mid = top + i * row + row / 2;
          t.setTextAlign(Paint.Align.LEFT);
          t.setColor(Color.WHITE);
          if (flagged) { t.setTextSize(27 * k); c.drawText(flag(flags, i), x + 14 * k, mid + drop * .86f, t); t.setTextSize(33 * k); }
          c.drawText(Json.str(names.get(i)), x + 14 * k + mark, mid + drop, t);
          if (!over && !warm && Json.num(v.get("srv"), 0) == i) { r.setColor(BALL); c.drawCircle(x + nameWidth - 20 * k, mid, 7 * k, r); }
          x += nameWidth;
          t.setTextAlign(Paint.Align.CENTER);
          for (Column q : cols) { t.setColor(q.ink[i]); c.drawText(q.text[i], x + q.width / 2, mid + drop, t); x += q.width; }
        }
        r.setColor(0x3DFFFFFF);
        c.drawRect(left, top + row - u / 2, left + nameWidth, top + row + u / 2, r);
      }
    }
    String say = Json.str(v.get("cap"));
    if (!say.isEmpty() && over) {
      t.setTextSize(40 * u);
      t.setTextAlign(Paint.Align.RIGHT);
      t.setColor(Color.WHITE);
      t.setShadowLayer(8 * u, 0, 2 * u, 0xCC000000);
      c.drawText(say, w - 32 * u, h - 44 * u, t);
    }
    return bmp;
  }
}
