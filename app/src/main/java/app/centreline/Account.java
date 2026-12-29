package app.centreline;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import java.util.concurrent.Executor;

/** Who is using this phone, from their Google account. Google handles the password. Only the name and email are kept, on this phone. */
final class Account {
  interface Done { void done(String problem); }

  private final SharedPreferences prefs;
  private final String client;
  private final Executor main = new Handler(Looper.getMainLooper())::post;

  Account(Context c) {
    prefs = c.getSharedPreferences("account", Context.MODE_PRIVATE);
    client = c.getString(R.string.google_client_id).trim();
  }

  /** Whether Google sign-in has been set up for this app. */
  boolean google() { return !client.isEmpty(); }

  /** The front page shows until someone has signed in, or tapped Start while there is no sign-in. After that the app opens without internet. */
  boolean needed() { return google() ? name().isEmpty() : !prefs.getBoolean("started", false); }

  void started() { prefs.edit().putBoolean("started", true).apply(); }

  String name() { return prefs.getString("name", ""); }

  /** A new user and a returning one go the same way: Google shows the accounts on the phone. problem is null when it worked. */
  void signIn(Activity a, Done to) {
    GetCredentialRequest ask = new GetCredentialRequest.Builder().addCredentialOption(new GetSignInWithGoogleOption.Builder(client).build()).build();
    CredentialManager.create(a).getCredentialAsync(a, ask, null, main, new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
      @Override public void onResult(GetCredentialResponse r) { to.done(keep(r.getCredential())); }

      @Override public void onError(GetCredentialException e) {
        if (e instanceof GetCredentialCancellationException) to.done("You need to sign in to use Centreline.");
        else if (e instanceof NoCredentialException) to.done("No Google account was found. Add one in this phone’s settings, then try again.");
        else to.done("Google sign-in didn’t work. Check the internet connection, then try again.");
      }
    });
  }

  private String keep(Credential c) {
    if (c instanceof CustomCredential && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) try {
      GoogleIdTokenCredential g = GoogleIdTokenCredential.createFrom(c.getData());
      String name = g.getDisplayName();
      prefs.edit().putString("name", name == null || name.trim().isEmpty() ? g.getId() : name.trim()).putString("email", g.getId()).apply();
      return null;
    } catch (Exception e) { /* an answer this version can't read */ }
    return "Google’s answer couldn’t be read. Update Google Play services, then try again.";
  }

  /** Players, matches and the YouTube key stay on the phone. */
  void signOut(Context c, Runnable then) {
    prefs.edit().clear().apply();
    CredentialManager.create(c).clearCredentialStateAsync(new ClearCredentialStateRequest(), null, main, new CredentialManagerCallback<Void, ClearCredentialException>() {
      @Override public void onResult(Void v) { }
      @Override public void onError(ClearCredentialException e) { }
    });
    then.run();
  }
}
