package app.centreline;

import android.content.Context;
import android.media.AudioAttributes;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Speaks the score with the phone's own speech app. It works without internet: only voices stored on the phone are offered. */
final class Umpire {
  private static final List<String> ORDER = Arrays.asList("GB", "IN", "AU", "US");
  private static final Map<String, String> ACCENT = new HashMap<>();
  static { ACCENT.put("GB", "British"); ACCENT.put("IN", "Indian"); ACCENT.put("AU", "Australian"); ACCENT.put("US", "American"); }

  private final Map<String, Voice> voices = new HashMap<>();
  private final Consumer<List<Object>> found;
  private final TextToSpeech speech;
  private final Consumer<String> done;
  private boolean ready;

  /** found gets the voices to choose from, British first. An empty list means this phone can't speak English. done gets the id of a call that has ended, on any thread. */
  Umpire(Context c, Consumer<List<Object>> found, Consumer<String> done) {
    this.done = done;
    this.found = found;
    speech = new TextToSpeech(c.getApplicationContext(), status -> { ready = status == TextToSpeech.SUCCESS; list(); });
  }

  /** Runs on the main thread, after the constructor. */
  private void list() {
    List<Object> all = new ArrayList<>();
    if (ready) {
      speech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
        @Override public void onStart(String id) { }
        @Override public void onDone(String id) { done.accept(id); }
        @Override @SuppressWarnings("deprecation") public void onError(String id) { done.accept(id); }
        @Override public void onStop(String id, boolean cut) { done.accept(id); }
      });
      speech.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
      speech.setSpeechRate(0.92f); // slow and low, like a chair umpire
      speech.setPitch(0.88f);
      Set<Voice> have = null;
      try { have = speech.getVoices(); } catch (RuntimeException e) { /* some speech apps fail here, the default voice still works */ }
      List<Voice> english = new ArrayList<>();
      if (have != null) for (Voice v : have) {
        if (v == null || !v.getLocale().getLanguage().equals("en") || v.isNetworkConnectionRequired()) continue;
        if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
        english.add(v);
      }
      Collections.sort(english, (a, b) -> rank(a) != rank(b) ? rank(a) - rank(b) : a.getName().compareTo(b.getName()));
      Map<String, Integer> count = new HashMap<>();
      for (Voice v : english) {
        String land = v.getLocale().getCountry(), name = ACCENT.containsKey(land) ? ACCENT.get(land) : v.getLocale().getDisplayCountry(Locale.ENGLISH);
        if (name == null || name.isEmpty()) name = "English";
        int n = count.merge(name, 1, Integer::sum);
        voices.put(v.getName(), v);
        all.add(Json.of("id", v.getName(), "name", name + " " + n));
      }
      if (all.isEmpty() && speech.setLanguage(Locale.UK) >= TextToSpeech.LANG_AVAILABLE) all.add(Json.of("id", "", "name", "Phone’s own voice"));
    }
    found.accept(all);
  }

  private static int rank(Voice v) { int i = ORDER.indexOf(v.getLocale().getCountry()); return i < 0 ? ORDER.size() : i; }

  /** A new call cuts off the one before, so the voice never falls behind the match. With after, it waits its turn. */
  void say(String text, String voice, boolean after, String id) {
    if (!ready) { done.accept(id); return; }
    Voice v = voices.get(voice);
    if (v != null) speech.setVoice(v);
    speech.speak(text, after ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH, null, id.isEmpty() ? "score" : id);
  }

  void hush() { if (ready) speech.stop(); }

  void close() { ready = false; speech.shutdown(); }
}
