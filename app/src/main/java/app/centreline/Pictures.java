package app.centreline;

import android.annotation.TargetApi;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Hands the match picture to the app it is shared with, and to nobody else. */
public class Pictures extends ContentProvider {
  private static File folder(Context c) { return new File(c.getCacheDir(), "share"); }

  private static final String SHOT = "player photo.jpg";

  private static Uri uri(String name) { return new Uri.Builder().scheme("content").authority("app.centreline.pictures").appendPath(name).build(); }

  /** An empty file for the camera app to write a player's photo into. */
  static Uri shot(Context c) throws IOException {
    File d = folder(c);
    if (!d.isDirectory() && !d.mkdirs()) throw new IOException("No folder");
    try (FileOutputStream out = new FileOutputStream(new File(d, SHOT))) { out.flush(); }
    return uri(SHOT);
  }

  static Uri[] taken(Context c) { return new File(folder(c), SHOT).length() > 0 ? new Uri[]{uri(SHOT)} : null; }

  static Uri keep(Context c, String name, byte[] jpeg) throws IOException {
    File d = folder(c);
    if (!d.isDirectory() && !d.mkdirs()) throw new IOException("No folder");
    File[] old = d.listFiles();
    if (old != null) for (File f : old) if (!f.delete()) f.deleteOnExit();
    try (FileOutputStream out = new FileOutputStream(new File(d, name))) { out.write(jpeg); }
    return uri(name);
  }

  @TargetApi(29)
  static void toGallery(Context c, String name, byte[] jpeg) throws IOException {
    ContentValues v = new ContentValues();
    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
    v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
    v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Centreline");
    Uri u = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
    if (u == null) throw new IOException("No gallery");
    try (OutputStream out = c.getContentResolver().openOutputStream(u)) {
      if (out == null) throw new IOException("No gallery");
      out.write(jpeg);
    }
  }

  private File file(Uri u) throws FileNotFoundException {
    Context c = getContext();
    String name = u.getLastPathSegment();
    if (c == null || name == null || name.contains("/") || name.startsWith("..")) throw new FileNotFoundException();
    File f = new File(folder(c), name);
    if (!f.isFile()) throw new FileNotFoundException();
    return f;
  }

  @Override public boolean onCreate() { return true; }

  @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    File f = file(u);
    return ParcelFileDescriptor.open(f, f.getName().equals(SHOT) ? ParcelFileDescriptor.parseMode(mode) : ParcelFileDescriptor.MODE_READ_ONLY);
  }

  @Override public Cursor query(Uri u, String[] cols, String where, String[] args, String order) {
    MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
    try { File f = file(u); c.addRow(new Object[]{f.getName(), f.length()}); } catch (FileNotFoundException e) { /* already replaced */ }
    return c;
  }

  @Override public String getType(Uri u) { return "image/jpeg"; }

  @Override public Uri insert(Uri u, ContentValues v) { return null; }

  @Override public int delete(Uri u, String where, String[] args) { return 0; }

  @Override public int update(Uri u, ContentValues v, String where, String[] args) { return 0; }
}
