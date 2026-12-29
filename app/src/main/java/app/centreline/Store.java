package app.centreline;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** Players, matches and the match being scored, one small file each. A file is replaced whole or not at all, so a dead battery can't spoil it. */
final class Store {
  private static final String END = ".json";
  private final File folder;

  Store(File folder) { this.folder = folder; }

  synchronized Map<String, Object> load() {
    Map<String, Object> all = new LinkedHashMap<>();
    File[] files = folder.listFiles();
    if (files != null) for (File f : files) {
      String n = f.getName();
      if (!n.endsWith(END)) continue;
      try { all.put(n.substring(0, n.length() - END.length()).replace('_', ':'), new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); }
      catch (IOException e) { /* one unreadable file must not hide the others */ }
    }
    return all;
  }

  /** A null value deletes. Returns false when it couldn't be stored, for example because the phone is full. */
  synchronized boolean keep(String key, String value) {
    if (key == null || !key.matches("[a-z]+(:[a-z0-9]+)?")) return false;
    File f = new File(folder, key.replace(':', '_') + END), fresh = new File(folder, key.replace(':', '_') + ".new");
    try {
      Files.createDirectories(folder.toPath());
      if (value == null) { Files.deleteIfExists(f.toPath()); return true; }
      try (FileOutputStream out = new FileOutputStream(fresh)) {
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.getFD().sync();
      }
      Files.move(fresh.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      return true;
    } catch (IOException e) { return false; }
  }
}
