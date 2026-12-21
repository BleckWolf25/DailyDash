/**
 * @file UpdateService.java
 *
 * @version 1.2.0
 * @author BleckWolf25
 * @license MIT
 *
 * @summary Checks for and installs application updates from GitHub Releases.
 *
 * @description
 * This service checks GitHub for the latest release of DailyDash, compares it with the current version,
 * and if a newer version is available, it downloads the release asset and launches the installer.
 *
 * @since 09/07/2026
 * @updated 21/12/2026
 */
// ---------- PACKAGE
package com.dailydash.service;

// ---------- IMPORTS
import java.awt.Desktop;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Scanner;
import java.util.function.Consumer;
import javafx.application.Platform;

// ---------- CLASS: UpdateService
public class UpdateService {

    public static final String CURRENT_VERSION = loadCurrentVersion();
    public static final String GITHUB_REPO = "BleckWolf25/DailyDash";
    private static final String LATEST_RELEASE_URL =
            "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";

    /** Maximum number of HTTP redirects followed while downloading a release asset. */
    private static final int MAX_REDIRECTS = 5;

    private static String loadCurrentVersion() {
        // version.properties is filtered from pom.xml at build time, so the app version
        // can never drift from the packaged installer version again.
        try (InputStream in = UpdateService.class.getResourceAsStream("/version.properties")) {
            if (in == null) {
                return "0.0.0";
            }
            Properties props = new Properties();
            props.load(in);
            String version = props.getProperty("app.version", "").trim();
            return version.isEmpty() ? "0.0.0" : version;
        } catch (IOException e) {
            return "0.0.0";
        }
    }

    public static class ReleaseInfo {
        public final String version;
        public final String tagName;
        public final String releaseNotes;
        public final String downloadUrl;
        public final String assetName;

        /** True when a platform installer asset was found; false when downloadUrl is only the releases web page. */
        public final boolean directDownload;

        public ReleaseInfo(
                String version,
                String tagName,
                String releaseNotes,
                String downloadUrl,
                String assetName,
                boolean directDownload) {
            this.version = version;
            this.tagName = tagName;
            this.releaseNotes = releaseNotes;
            this.downloadUrl = downloadUrl;
            this.assetName = assetName;
            this.directDownload = directDownload;
        }
    }

    /**
     * Checks GitHub for the latest release asynchronously.
     */
    public static void checkForUpdatesAsync(
            Consumer<ReleaseInfo> onUpdateAvailable, Consumer<String> onNoUpdateOrError) {
        Thread thread =
                new Thread(
                        () -> {
                            try {
                                ReleaseInfo info = fetchLatestRelease();
                                if (info != null && isNewerVersion(info.version, CURRENT_VERSION)) {
                                    Platform.runLater(() -> onUpdateAvailable.accept(info));
                                } else {
                                    Platform.runLater(
                                            () ->
                                                    onNoUpdateOrError.accept(
                                                            "DailyDash is up to date (v"
                                                                    + CURRENT_VERSION
                                                                    + ")."));
                                }
                            } catch (Exception e) {
                                Platform.runLater(
                                        () ->
                                                onNoUpdateOrError.accept(
                                                        "Could not check for updates: "
                                                                + e.getMessage()));
                            }
                        });
        thread.setDaemon(true);
        thread.start();
    }

    public static ReleaseInfo fetchLatestRelease() throws Exception {
        URL url = URI.create(LATEST_RELEASE_URL).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestProperty("User-Agent", "DailyDash-App");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);

        if (conn.getResponseCode() != 200) {
            return null;
        }

        String json;
        try (InputStream in = conn.getInputStream();
                Scanner scanner = new Scanner(in, StandardCharsets.UTF_8.name())) {
            json = scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
        }

        String tagName = extractJsonField(json, "tag_name");
        if (tagName == null) {
            return null;
        }

        String cleanVersion =
                tagName.startsWith("v") || tagName.startsWith("V") ? tagName.substring(1) : tagName;
        String body = extractJsonField(json, "body");
        if (body == null) {
            body = "New version available on GitHub.";
        }

        // Match OS asset extension
        String os = System.getProperty("os.name", "").toLowerCase();
        String ext1 = ".exe";
        String ext2 = ".msi";
        if (os.contains("mac")) {
            ext1 = ".dmg";
            ext2 = ".pkg";
        } else if (os.contains("nix") || os.contains("nux")) {
            ext1 = ".deb";
            ext2 = ".rpm";
        }

        String downloadUrl = null;
        String assetName = null;

        // Simple parse for browser_download_url and name inside assets
        String[] parts = json.split("\"browser_download_url\"\\s*:\\s*\"");
        for (int i = 1; i < parts.length; i++) {
            int end = parts[i].indexOf("\"");
            if (end > 0) {
                String candidateUrl = parts[i].substring(0, end);
                String lower = candidateUrl.toLowerCase();
                if (lower.endsWith(ext1) || lower.endsWith(ext2)) {
                    downloadUrl = candidateUrl;
                    int slash = candidateUrl.lastIndexOf('/');
                    assetName =
                            slash >= 0
                                    ? candidateUrl.substring(slash + 1)
                                    : "DailyDash-Update" + ext1;
                    break;
                }
            }
        }

        // If no OS specific asset found, fallback to GitHub releases page URL.
        // directDownload stays false so the UI offers "Open Releases Page" in the
        // browser instead of trying to download and launch an HTML page.
        if (downloadUrl == null) {
            downloadUrl = "https://github.com/" + GITHUB_REPO + "/releases/latest";
            assetName = "GitHub-Release";
            return new ReleaseInfo(cleanVersion, tagName, body, downloadUrl, assetName, false);
        }

        return new ReleaseInfo(cleanVersion, tagName, body, downloadUrl, assetName, true);
    }

    private static String extractJsonField(String json, String field) {
        String key = "\"" + field + "\"\\s*:\\s*\"";
        String[] split = json.split(key);
        if (split.length < 2) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        String reminder = split[1];
        boolean escape = false;
        for (int i = 0; i < reminder.length(); i++) {
            char c = reminder.charAt(i);
            if (escape) {
                if (c == 'n') {
                    sb.append('\n');
                } else if (c == 'r') {
                    sb.append('\r');
                } else {
                    sb.append(c);
                }
                escape = false;
            } else if (c == '\\') {
                escape = true;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static boolean isNewerVersion(String latestVersion, String currentVersion) {
        try {
            String[] v1 = latestVersion.split("\\.");
            String[] v2 = currentVersion.split("\\.");
            int length = Math.max(v1.length, v2.length);
            for (int i = 0; i < length; i++) {
                int n1 = i < v1.length ? Integer.parseInt(v1[i].replaceAll("\\D", "")) : 0;
                int n2 = i < v2.length ? Integer.parseInt(v2[i].replaceAll("\\D", "")) : 0;
                if (n1 > n2) {
                    return true;
                }
                if (n1 < n2) {
                    return false;
                }
            }
        } catch (Exception ignored) {
            return !latestVersion.equalsIgnoreCase(currentVersion);
        }
        return false;
    }

    /**
     * Opens a connection to the given URL and follows redirects (GitHub release assets
     * redirect to a separate download host). Returns a connection with an HTTP 200 response.
     */
    private static HttpURLConnection openFollowingRedirects(String urlString) throws IOException {
        URL url = URI.create(urlString).toURL();
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestProperty("User-Agent", "DailyDash-App");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            int status = conn.getResponseCode();
            if (status == HttpURLConnection.HTTP_MOVED_TEMP
                    || status == HttpURLConnection.HTTP_MOVED_PERM
                    || status == HttpURLConnection.HTTP_SEE_OTHER
                    || status == 307
                    || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isBlank()) {
                    throw new IOException("Redirect without Location header (" + status + ")");
                }
                url = URI.create(url.toString()).resolve(location).toURL();
                continue;
            }
            if (status != HttpURLConnection.HTTP_OK) {
                conn.disconnect();
                throw new IOException("Server returned HTTP " + status + " for " + url);
            }
            return conn;
        }
        throw new IOException("Too many redirects while downloading the update");
    }

    /**
     * Downloads the release asset and launches the installer.
     */
    public static void downloadAndInstallAsync(
            ReleaseInfo release,
            Consumer<Double> progressCallback,
            Runnable onSuccess,
            Consumer<Exception> onError) {
        Thread thread =
                new Thread(
                        () -> {
                            File targetFile = null;
                            try {
                                HttpURLConnection conn =
                                        openFollowingRedirects(release.downloadUrl);
                                int contentLength =
                                        conn.getContentLengthLong() > Integer.MAX_VALUE
                                                ? -1
                                                : conn.getContentLength();

                                File tempDir = new File(System.getProperty("java.io.tmpdir"));
                                targetFile = new File(tempDir, release.assetName);

                                long totalRead = 0;
                                try (InputStream in =
                                                new BufferedInputStream(conn.getInputStream());
                                        FileOutputStream out = new FileOutputStream(targetFile)) {

                                    byte[] buffer = new byte[8192];
                                    int read;
                                    while ((read = in.read(buffer)) != -1) {
                                        out.write(buffer, 0, read);
                                        totalRead += read;
                                        if (contentLength > 0) {
                                            double progress = (double) totalRead / contentLength;
                                            Platform.runLater(
                                                    () -> progressCallback.accept(progress));
                                        }
                                    }
                                    out.flush();
                                }

                                if (totalRead <= 0) {
                                    throw new IOException("Downloaded installer is empty");
                                }
                                if (contentLength > 0 && totalRead != contentLength) {
                                    throw new IOException(
                                            "Download incomplete ("
                                                    + totalRead
                                                    + " of "
                                                    + contentLength
                                                    + " bytes). The installer was not started.");
                                }

                                Platform.runLater(() -> progressCallback.accept(1.0));

                                // Report the hand-off before the app closes itself.
                                Platform.runLater(onSuccess);

                                // Launch installer
                                launchInstaller(targetFile);
                            } catch (Exception e) {
                                if (targetFile != null && targetFile.exists()) {
                                    // Never leave a partial installer behind for the next attempt.
                                    //noinspection ResultOfMethodCallIgnored
                                    targetFile.delete();
                                }
                                Platform.runLater(() -> onError.accept(e));
                            }
                        });
        thread.setDaemon(true);
        thread.start();
    }

    private static void launchInstaller(File installerFile) throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            new ProcessBuilder("cmd", "/c", "start", "", installerFile.getAbsolutePath()).start();
        } else if (os.contains("mac")) {
            new ProcessBuilder("open", installerFile.getAbsolutePath()).start();
        } else {
            new ProcessBuilder("xdg-open", installerFile.getAbsolutePath()).start();
        }
        // Exit current app cleanly so installer can update files
        Platform.runLater(
                () -> {
                    Platform.exit();
                    System.exit(0);
                });
    }

    /**
     * Opens a URL in the system default browser. Used when no platform installer
     * asset exists for the current OS and the user must download manually.
     *
     * <p>Uses {@link Desktop#browse} instead of launching a shell command so no
     * remote-controlled string ever reaches a command line. Only http(s) URLs
     * are accepted; anything else is ignored.
     */
    public static void openInBrowser(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            // Only ever open the known releases host: prevents a tampered release
            // payload from pointing the user at a phishing site (CWE-601).
            if (!"https".equalsIgnoreCase(scheme) || !"github.com".equalsIgnoreCase(host)) {
                return;
            }
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
            }
        } catch (Exception ignored) {
            // Browser launch is best-effort; the URL is also in the release dialog.
        }
    }
}
