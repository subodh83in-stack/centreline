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
  private static final int DARK = Color.rgb(11, 47, 58), MID = Color.rgb(43, 75, 85), BALL = Color.rgb(230, 240, 74), CLAY = Color.rgb(255, 150, 105), DIM = 0x99FFFFFF;

  private static final class Column {
    final float width; final String[] text; final int back; final int[] ink;
    Column(float width, String a, String b, int back, int inkA, int inkB) { this.width = width; text = new String[]{a, b}; this.back = back; ink = new int[]{inkA, inkB}; }
  }

  /** The match stats between games, in the middle of the picture. The score stays visible below. */
  private static void stats(Canvas c, Map<String, Object> v, int w, float u, Paint t, Paint r, Map<String, Bitmap> photos) {
    Map<String, Object> b = Json.map(v.get("brk"));
    List<Object> rows = Json.list(b.get("rows")), names = Json.list(v.get("n"));
    if (rows.isEmpty() || names.size() != 2) return;
    List<Object> pics = Json.list(b.get("pics"));
    float width = (pics.isEmpty() ? 720 : 688) * u, x = (w - width) / 2, y = 30 * u, pad = 34 * u, in = width - 2 * pad, row = (rows.size() > 6 ? 54 : 62) * u, head = 116 * u;
    if (pics.size() == 2 || pics.size() == 4) for (int i = 0; i < pics.size(); i++) card(c, Json.map(pics.get(i)), i, pics.size() / 2, x, width, y, head + rows.size() * row + 14 * u, u, t, r, photos);
    r.setColor(0xF20B2F3A);
    c.drawRoundRect(x, y, x + width, y + head + rows.size() * row + 14 * u, 14 * u, 14 * u, r);
    text(c, t, Json.str(b.get("t")), x + width / 2, y + 42 * u, 26 * u, 0xCCFFFFFF, Paint.Align.CENTER, in);
    text(c, t, Json.str(names.get(0)), x + pad, y + 86 * u, 38 * u, BALL, Paint.Align.LEFT, in * 0.48f);
    text(c, t, Json.str(names.get(1)), x + width - pad, y + 86 * u, 38 * u, CLAY, Paint.Align.RIGHT, in * 0.48f);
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

  /** A player's photo beside the stats, or the initials: the first side on the left, the second on the right, partners one above the other. */
  private static void card(Canvas c, Map<String, Object> p, int i, int each, float x, float width, float y, float height, float u, Paint t, Paint r, Map<String, Bitmap> photos) {
    float gap = 8 * u, wide = 227 * u, tall = (height - (each - 1) * gap) / each, left = i % 2 == 0 ? x - gap - wide : x + width + gap, top = y + i / 2 * (tall + gap), strip = (each == 1 ? 62 : 46) * u, face = tall - strip - 9 * u;
    c.save();
    Path round = new Path();
    round.addRoundRect(new RectF(left, top, left + wide, top + tall), 14 * u, 14 * u, Path.Direction.CW);
    c.clipPath(round);
    r.setColor(0xFFCFE0DD);
    c.drawRect(left, top, left + wide, top + face, r);
    Bitmap b = photos.get(Json.str(p.get("k")));
    if (b != null) {
      float z = Math.max(wide / b.getWidth(), face / b.getHeight()); // fills the card; what sticks out is cut off evenly
      int w = Math.round(wide / z), h = Math.round(face / z), a = (b.getWidth() - w) / 2, d = (b.getHeight() - h) / 2;
      c.drawBitmap(b, new Rect(a, d, a + w, d + h), new RectF(left, top, left + wide, top + face), new Paint(Paint.FILTER_BITMAP_FLAG));
    } else {
      float size = (each == 1 ? 84 : 64) * u;
      text(c, t, Json.str(p.get("i")), left + wide / 2, top + face / 2 + size * .36f, size, 0xFF0F4F4B, Paint.Align.CENTER, wide * .8f);
    }
    r.setColor(DARK);
    c.drawRect(left, top + face, left + wide, top + tall, r);
    text(c, t, Json.str(p.get("n")), left + wide / 2, top + face + strip * .68f, (each == 1 ? 31 : 26) * u, Color.WHITE, Paint.Align.CENTER, wide - 20 * u);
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

  /** The green mark where a ball landed: bright in the middle, soft at the edge. */
  static Bitmap dot() {
    Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    for (int i = 0; i < 6; i++) { p.setColor(0x2239FF14); c.drawCircle(64, 64, 62 - i * 4, p); }
    p.setColor(0xFF39FF14);
    c.drawCircle(64, 64, 38, p);
    return b;
  }

  /** serve is a speed in km/h for the top right corner, or 0. */
  static Bitmap draw(Map<String, Object> v, int w, int h, boolean stats, int serve, Map<String, Bitmap> photos) {
    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bmp);
    float u = h / 720f;
    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), r = new Paint(Paint.ANTI_ALIAS_FLAG);
    t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    if (!Boolean.TRUE.equals(v.get("go"))) return bmp;
    if (stats) stats(c, v, w, u, t, r, photos);
    if (serve > 0 && !(stats && !Json.list(Json.map(v.get("brk")).get("pics")).isEmpty())) {
      float right = w - 32 * u, top = 30 * u, wide = 212 * u, tall = 92 * u;
      r.setColor(0xF20B2F3A);
      c.drawRoundRect(right - wide, top, right, top + tall, 10 * u, 10 * u, r);
      text(c, t, "Serve", right - wide + 18 * u, top + 30 * u, 22 * u, Color.WHITE, Paint.Align.LEFT, wide);
      text(c, t, String.valueOf(serve), right - wide + 18 * u, top + 78 * u, 50 * u, BALL, Paint.Align.LEFT, wide / 2);
      text(c, t, "km/h", right - 18 * u, top + 78 * u, 26 * u, Color.WHITE, Paint.Align.RIGHT, wide / 2);
    }
    boolean over = v.get("win") != null;
    {
      List<Object> names = Json.list(v.get("n")), g = Json.list(v.get("g")), p = Json.list(v.get("p"));
      if (names.size() == 2) {
        t.setTextSize(33 * u);
        float nameWidth = Math.max(t.measureText(Json.str(names.get(0))), t.measureText(Json.str(names.get(1)))) + 58 * u;
        List<Column> cols = new ArrayList<>();
        for (Object o : Json.list(v.get("sets"))) {
          Map<String, Object> s = Json.map(o);
          List<Object> games = Json.list(s.get("g"));
          int won = Json.num(s.get("w"), 0);
          if (games.size() == 2) cols.add(new Column(48 * u, Json.str(games.get(0)), Json.str(games.get(1)), DARK, won == 0 ? Color.WHITE : DIM, won == 1 ? Color.WHITE : DIM));
        }
        if (!over && g.size() == 2 && p.size() == 2) {
          cols.add(new Column(50 * u, Json.str(g.get(0)), Json.str(g.get(1)), MID, Color.WHITE, Color.WHITE));
          cols.add(new Column(68 * u, Json.str(p.get(0)), Json.str(p.get(1)), Color.WHITE, DARK, DARK));
        }
        String event = Json.str(v.get("ev"));
        float row = 52 * u, top = h - (event.isEmpty() ? 32 : 50) * u - 2 * row, drop = -(t.ascent() + t.descent()) / 2;
        if (!event.isEmpty()) {
          t.setTextSize(16 * u);
          float room = 760 * u, wide = Math.min(room, t.measureText(event));
          r.setColor(0xD90B2F3A);
          c.drawRect(32 * u, top + 2 * row + 2 * u, 32 * u + wide + 28 * u, top + 2 * row + 26 * u, r);
          text(c, t, event, 46 * u, top + 2 * row + 19.5f * u, 16 * u, Color.WHITE, Paint.Align.LEFT, room);
          t.setTextSize(33 * u);
        }
        for (int i = 0; i < 2; i++) {
          float x = 32 * u, y = top + i * row, mid = y + row / 2;
          r.setColor(DARK);
          c.drawRect(x, y, x + nameWidth, y + row, r);
          t.setColor(Color.WHITE);
          t.setTextAlign(Paint.Align.LEFT);
          c.drawText(Json.str(names.get(i)), x + 14 * u, mid + drop, t);
          if (!over && Json.num(v.get("srv"), 0) == i) { r.setColor(BALL); c.drawCircle(x + nameWidth - 20 * u, mid, 7 * u, r); }
          x += nameWidth;
          t.setTextAlign(Paint.Align.CENTER);
          for (Column k : cols) {
            r.setColor(k.back);
            c.drawRect(x, y, x + k.width, y + row, r);
            t.setColor(k.ink[i]);
            c.drawText(k.text[i], x + k.width / 2, mid + drop, t);
            x += k.width;
          }
        }
        r.setColor(0x3DFFFFFF);
        c.drawRect(32 * u, top + row - u, 32 * u + nameWidth, top + row, r);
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
