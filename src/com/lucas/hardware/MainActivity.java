package com.lucas.hardware;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hardware do meu PC — casca Android mínima.
 *
 * A interface vive em assets/index.html e funciona offline. Esta Activity:
 *   1. mostra o WebView;
 *   2. abre links externos no navegador do aparelho;
 *   3. expõe uma ponte mínima para verificar/baixar atualizações do
 *      repositório público no GitHub e abrir o instalador do Android;
 *   4. compartilha a ficha do PC (texto fixo, definido aqui) pela folha
 *      de compartilhamento do Android.
 *
 * A ponte não recebe URL de API do JavaScript: o endpoint é fixo aqui.
 * Para download, só aceita asset .apk das releases deste repositório e,
 * nos redirecionamentos, apenas hosts oficiais de download do GitHub.
 */
public class MainActivity extends Activity {
    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/lucasluankm/hardware-do-meu-pc/releases/latest";
    private static final String RELEASE_DOWNLOAD_PREFIX =
            "/lucasluankm/hardware-do-meu-pc/releases/download/";

    /**
     * Texto compartilhado pelo botão "Compartilhar a ficha do PC".
     * Fixo no código nativo: o JavaScript não envia texto nenhum, só
     * pede para compartilhar — então só esta ficha pode sair do app.
     * Sem nenhuma informação pessoal de compra.
     */
    private static final String SPEC_TEXT =
            "Meu PC — ficha de hardware\n"
            + "\n"
            + "• Processador: Intel Core i5-12400F (6 núcleos/12 threads, turbo 4,4 GHz)\n"
            + "• Placa-mãe: ASUS Prime H610M-A D4 (H610, DDR4, PCIe 4.0 x16)\n"
            + "• Memória: 16 GB DDR4-2666 CL19 (2×8 GB, dual channel)\n"
            + "• Placa de vídeo: EVGA GTX 1060 3GB SC Gaming ACX 2.0\n"
            + "• Armazenamento: NVMe SK hynix 256 GB (C:) + SSD SATA Kingston A400 960 GB (D:)\n"
            + "• Fonte: Husky Gaming Snow 650W 80 Plus White (HGMV004)\n"
            + "• Gabinete: Ninja Leaf RGB mid-tower (mesh, 3 fans frontais)\n"
            + "• Monitor: AOC G2 Hero 24\" 1920×1080 IPS 144 Hz FreeSync\n"
            + "\n"
            + "Gerado pelo app Hardware do meu PC.";

    private WebView webView;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#f3e8cf"));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true); // checklist em localStorage
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setSupportZoom(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openExternalIfNeeded(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openExternalIfNeeded(Uri.parse(url));
            }
        });
        webView.addJavascriptInterface(new NativeBridge(), "HardwareNative");
        webView.loadUrl("file:///android_asset/index.html");
        setContentView(webView);
    }

    /** Versão real instalada, lida do Android — sem constante dessincronizada. */
    private String currentVersion() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (v != null && !v.isEmpty()) return v;
        } catch (Exception ignored) {
        }
        return "0";
    }

    private boolean openExternalIfNeeded(Uri uri) {
        String scheme = uri.getScheme();
        if ("file".equals(scheme) || "data".equals(scheme) || "about".equals(scheme)) {
            return false;
        }
        if ("http".equals(scheme) || "https".equals(scheme)) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Exception ignored) {
                // Sem navegador disponível: mantém o usuário no app.
            }
            return true;
        }
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        if (webView != null) webView.destroy();
        super.onDestroy();
    }

    /** Ponte mínima chamada pelo JavaScript (atualizações e compartilhar). */
    public class NativeBridge {
        @JavascriptInterface
        public void checkUpdates() {
            executor.execute(new Runnable() {
                @Override public void run() { doCheckUpdates(); }
            });
        }

        @JavascriptInterface
        public void downloadUpdate(final String url) {
            executor.execute(new Runnable() {
                @Override public void run() { doDownloadUpdate(url); }
            });
        }

        @JavascriptInterface
        public void shareSpec() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_SUBJECT, "Meu PC — ficha de hardware");
                    send.putExtra(Intent.EXTRA_TEXT, SPEC_TEXT);
                    try {
                        startActivity(Intent.createChooser(send, "Compartilhar a ficha do PC"));
                    } catch (Exception ignored) {
                        // Sem aplicativo para receber o texto; nada a fazer aqui.
                    }
                }
            });
        }

        @JavascriptInterface
        public void openInstallSettings() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent intent = new Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        try {
                            startActivity(intent);
                        } catch (Exception ignored) {
                            // Alguns aparelhos não expõem essa tela; nada a fazer aqui.
                        }
                    }
                }
            });
        }
    }

    private void doCheckUpdates() {
        HttpURLConnection conn = null;
        try {
            conn = openConnection(new URL(LATEST_RELEASE_API));
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                deliver(statusJson("none"));
                return;
            }
            if (code < 200 || code >= 300) {
                deliver(statusJson("error"));
                return;
            }

            JSONObject release = new JSONObject(readAll(conn.getInputStream()));
            String tag = release.optString("tag_name", "");
            if (tag.isEmpty() || VersionCompare.compare(tag, currentVersion()) <= 0) {
                deliver(statusJson("latest"));
                return;
            }

            String apkUrl = findApkAsset(release.optJSONArray("assets"));
            if (apkUrl == null) {
                deliver(statusJson("no_apk"));
                return;
            }

            JSONObject result = new JSONObject();
            result.put("status", "available");
            result.put("tag", tag);
            result.put("url", apkUrl);
            deliver(result.toString());
        } catch (Exception e) {
            deliver(statusJson("error"));
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String findApkAsset(JSONArray assets) {
        if (assets == null) return null;
        String fallback = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            String url = asset.optString("browser_download_url", "");
            if (!name.toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
            if (!isValidReleaseDownloadUrl(url)) continue;
            if (name.toLowerCase(Locale.ROOT).startsWith("hardwaredomeupc")) return url;
            if (fallback == null) fallback = url;
        }
        return fallback;
    }

    private boolean isValidReleaseDownloadUrl(String value) {
        try {
            URL url = new URL(value);
            String path = url.getPath();
            return "https".equals(url.getProtocol())
                    && "github.com".equals(url.getHost())
                    && path.startsWith(RELEASE_DOWNLOAD_PREFIX)
                    && path.toLowerCase(Locale.ROOT).endsWith(".apk");
        } catch (Exception e) {
            return false;
        }
    }

    private void doDownloadUpdate(String value) {
        if (!isValidReleaseDownloadUrl(value)) {
            deliver(statusJson("error"));
            return;
        }
        try {
            File dir = new File(getCacheDir(), "updates");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("cache");
            File temp = new File(dir, "HardwareDoMeuPC-update.apk.part");
            File apk = new File(dir, "HardwareDoMeuPC-update.apk");

            downloadFollowingRedirects(new URL(value), temp);
            if (apk.exists() && !apk.delete()) throw new IllegalStateException("cache");
            if (!temp.renameTo(apk)) throw new IllegalStateException("cache");

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && !getPackageManager().canRequestPackageInstalls()) {
                deliver(statusJson("permission"));
                return;
            }
            deliver(statusJson("installing"));
            openInstaller(apk);
        } catch (Exception e) {
            deliver(statusJson("error"));
        }
    }

    private void downloadFollowingRedirects(URL start, File destination) throws Exception {
        URL current = start;
        for (int redirects = 0; redirects <= 5; redirects++) {
            if (!isAllowedDownloadHost(current)) throw new SecurityException("host");
            HttpURLConnection conn = openConnection(current);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null) throw new IllegalStateException("redirect");
                current = new URL(current, location);
                continue;
            }
            if (code < 200 || code >= 300) {
                conn.disconnect();
                throw new IllegalStateException("http");
            }
            long total = conn.getContentLengthLong();
            long downloaded = 0;
            int lastPercent = -1;
            try (InputStream in = conn.getInputStream();
                 OutputStream out = new FileOutputStream(destination)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    downloaded += read;
                    if (total > 0) {
                        int percent = (int) Math.min(100, downloaded * 100 / total);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            JSONObject progress = new JSONObject();
                            progress.put("status", "progress");
                            progress.put("percent", percent);
                            deliver(progress.toString());
                        }
                    }
                }
            } finally {
                conn.disconnect();
            }
            return;
        }
        throw new IllegalStateException("redirects");
    }

    private boolean isAllowedDownloadHost(URL url) {
        if (!"https".equals(url.getProtocol())) return false;
        String host = url.getHost();
        return "github.com".equals(host)
                || "objects.githubusercontent.com".equals(host)
                || "release-assets.githubusercontent.com".equals(host);
    }

    private HttpURLConnection openConnection(URL url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "HardwareDoMeuPC/" + currentVersion() + " Android");
        return conn;
    }

    private void openInstaller(final File apk) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                Uri uri = new Uri.Builder()
                        .scheme("content")
                        .authority(ApkProvider.AUTHORITY)
                        .appendPath("updates")
                        .appendPath(apk.getName())
                        .build();
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, ApkProvider.APK_MIME);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(intent);
                } catch (Exception e) {
                    deliver(statusJson("error"));
                }
            }
        });
    }

    private String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) != -1) sb.append(buffer, 0, read);
        }
        return sb.toString();
    }

    private String statusJson(String status) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("status", status);
            return obj.toString();
        } catch (Exception e) {
            return "{\"status\":\"error\"}";
        }
    }

    private void deliver(final String payload) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (webView == null) return;
                String js = "window.__updateResult(" + JSONObject.quote(payload) + ")";
                webView.evaluateJavascript(js, null);
            }
        });
    }
}
