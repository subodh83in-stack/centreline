package app.centreline;

import com.pedro.encoder.input.audio.CustomAudioEffect;

/** Mixes the stats music into the stream's sound and turns the court down under it. The phone itself stays silent. */
final class Jingle extends CustomAudioEffect {
  private static final float MUSIC = 0.75f, COURT = 0.3f, STEP = 1f / 44100;
  private final byte[] music;
  private int at;
  private boolean on;
  private float level;

  /** music is 16-bit stereo at 44100 Hz, the same as the stream. */
  Jingle(byte[] music) { this.music = music; }

  synchronized void play() { at = 0; level = 0; on = true; }

  /** Fades out over a second, together with the stats. */
  synchronized void stop() { on = false; }

  @Override public synchronized byte[] process(byte[] pcm) {
    if (!on && level <= 0) return pcm;
    for (int i = 0; i + 3 < pcm.length; i += 4) {
      if (at + 3 >= music.length) at = 0; // it was made to go round without a gap
      if (music.length < 4) on = false;
      level = on ? Math.min(1, level + STEP * 20) : Math.max(0, level - STEP);
      float loud = level * (float) Math.sqrt(level);
      for (int c = 0; c < 4; c += 2) {
        float m = at + 3 < music.length ? sample(music, at + c) * MUSIC * loud : 0;
        int v = Math.round(sample(pcm, i + c) * (1 - (1 - COURT) * level) + m);
        v = Math.max(-32768, Math.min(32767, v));
        pcm[i + c] = (byte) v;
        pcm[i + c + 1] = (byte) (v >> 8);
      }
      at = Math.min(at + 4, music.length);
    }
    return pcm;
  }

  private static int sample(byte[] b, int i) { return (b[i] & 0xFF) | (b[i + 1] << 8); }
}
