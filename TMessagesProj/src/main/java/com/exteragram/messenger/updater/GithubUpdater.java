/*

 MLgramm: update check against GitHub releases.

 MLgramm is based on exteraGram (https://github.com/exteraSquad/exteraGram).
 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.updater;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.exteragram.messenger.utils.network.ExteraHttpClient;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import okhttp3.Request;
import okhttp3.Response;

/**
 * Checks the latest GitHub release of MLgramm and offers to download its APK.
 * The release tag has to be a plain dotted version, e.g. "v13.2.3" or "13.2.3",
 * and has to be higher than the installed versionName.
 */
public class GithubUpdater {

    /** When true, LaunchActivity uses GitHub releases instead of the exteraGram update channel. */
    public static final boolean ENABLED = true;

    private static final String API_URL = "https://api.github.com/repos/Lolik612/MLgramm/releases/latest";
    private static final String PREFS = "mlgramm_update";
    private static final String KEY_PROMPTED = "prompted_version";
    private static final int MAX_CHANGELOG = 1500;

    private static class Release {
        String version;
        String changelog;
        String pageUrl;
        String apkUrl;
    }

    public static void check(LaunchActivity activity, boolean force, Browser.Progress progress) {
        if (progress != null) {
            progress.init();
        }
        Utilities.globalQueue.postRunnable(() -> {
            Release release = null;
            boolean failed = false;
            try {
                Request request = new Request.Builder()
                        .url(API_URL)
                        .header("Accept", "application/vnd.github+json")
                        .build();
                try (Response response = ExteraHttpClient.INSTANCE.getClient().newCall(request).execute()) {
                    if (response.isSuccessful() && response.body() != null) {
                        release = parse(response.body().string());
                    } else {
                        failed = true;
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
                failed = true;
            }
            final Release result = release;
            final boolean error = failed || release == null;
            AndroidUtilities.runOnUIThread(() -> onResult(activity, force, progress, result, error));
        });
    }

    private static Release parse(String json) throws Exception {
        JSONObject obj = new JSONObject(json);
        String tag = obj.optString("tag_name", "").trim();
        if (tag.startsWith("v") || tag.startsWith("V")) {
            tag = tag.substring(1);
        }
        if (tag.isEmpty()) {
            return null;
        }
        Release release = new Release();
        release.version = tag;
        release.changelog = obj.optString("body", "").trim();
        release.pageUrl = obj.optString("html_url", "https://github.com/Lolik612/MLgramm/releases");

        JSONArray assets = obj.optJSONArray("assets");
        if (assets != null) {
            boolean preferArm64 = Build.SUPPORTED_ABIS.length > 0 && Build.SUPPORTED_ABIS[0].startsWith("arm64");
            String first = null;
            String preferred = null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                String name = asset.optString("name", "").toLowerCase();
                if (!name.endsWith(".apk")) {
                    continue;
                }
                String url = asset.optString("browser_download_url", null);
                if (url == null || url.isEmpty()) {
                    continue;
                }
                if (first == null) {
                    first = url;
                }
                if (preferred == null && preferArm64 && name.contains("arm64")) {
                    preferred = url;
                }
            }
            release.apkUrl = preferred != null ? preferred : first;
        }
        return release;
    }

    private static void onResult(LaunchActivity activity, boolean force, Browser.Progress progress, Release release, boolean error) {
        if (progress != null) {
            progress.end();
        }
        BaseFragment fragment = LaunchActivity.getLastFragment();

        if (error) {
            if (force && fragment != null) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(R.string.UpdateCheckFailed)).show();
            }
            return;
        }

        boolean newer = !SharedConfig.versionBiggerOrEqual(BuildVars.BUILD_VERSION_STRING, release.version);
        if (!newer) {
            if (force && fragment != null) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.chats_infotip, LocaleController.getString(R.string.YourVersionIsLatest)).show();
            }
            return;
        }

        SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!force && release.version.equals(prefs.getString(KEY_PROMPTED, null))) {
            return;
        }
        prefs.edit().putString(KEY_PROMPTED, release.version).apply();

        StringBuilder message = new StringBuilder();
        message.append(LocaleController.formatString(R.string.UpdateAvailableVersion, release.version));
        if (!release.changelog.isEmpty()) {
            String log = release.changelog.length() > MAX_CHANGELOG ? release.changelog.substring(0, MAX_CHANGELOG) + "…" : release.changelog;
            message.append("\n\n").append(log);
        }

        final String url = release.apkUrl != null ? release.apkUrl : release.pageUrl;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(LocaleController.getString(R.string.UpdateAvailableTitle));
        builder.setMessage(message.toString());
        builder.setPositiveButton(LocaleController.getString(R.string.UpdateDownload), (dialog, which) -> Browser.openUrl(activity, url));
        builder.setNegativeButton(LocaleController.getString(R.string.UpdateLater), null);
        builder.show();
    }
}
