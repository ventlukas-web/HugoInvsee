package net.hugoinvsee;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;

/**
 * Prüft beim Start die neueste GitHub-Release von ventlukas-web/hugoinvsee.
 * Ist sie neuer, wird die Jar in den mods-Ordner geladen und die alte Jar
 * beim Beenden des Spiels gelöscht. Ab dem nächsten Start läuft die neue Version.
 */
public final class AutoUpdater {

    private static final String API_URL = "https://api.github.com/repos/ventlukas-web/hugoinvsee/releases/latest";
    private static final String MOD_ID = "hugoinvsee";

    /** Neue Version, die geladen wurde (null = kein Update). */
    public static volatile String downloadedVersion = null;

    private AutoUpdater() {}

    public static void checkAsync() {
        Thread t = new Thread(AutoUpdater::check, "HugoInvSee-Updater");
        t.setDaemon(true);
        t.start();
    }

    private static void check() {
        try {
            ModContainer mod = FabricLoader.getInstance().getModContainer(MOD_ID).orElse(null);
            if (mod == null) return;

            Path currentJar = findOwnJar(mod);
            if (currentJar == null) return; // Entwicklungsumgebung -> kein Update

            String currentVersion = mod.getMetadata().getVersion().getFriendlyString();

            HttpClient http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(API_URL))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "HugoInvSee-Updater")
                    .timeout(Duration.ofSeconds(15))
                    .GET().build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return;

            JsonObject release = JsonParser.parseString(res.body()).getAsJsonObject();
            String latest = release.get("tag_name").getAsString();
            if (latest.startsWith("v")) latest = latest.substring(1);

            if (compareVersions(latest, currentVersion) <= 0) return;

            String downloadUrl = null;
            String assetName = null;
            JsonArray assets = release.getAsJsonArray("assets");
            for (JsonElement e : assets) {
                JsonObject a = e.getAsJsonObject();
                String name = a.get("name").getAsString();
                if (name.endsWith(".jar") && !name.contains("sources")) {
                    downloadUrl = a.get("browser_download_url").getAsString();
                    assetName = name;
                    break;
                }
            }
            if (downloadUrl == null) return;

            Path modsDir = currentJar.getParent();
            Path target = modsDir.resolve(assetName);
            if (target.equals(currentJar)) return;

            if (!Files.exists(target)) {
                Path tmp = modsDir.resolve(assetName + ".download");
                HttpResponse<Path> dl = http.send(HttpRequest.newBuilder(URI.create(downloadUrl))
                        .header("User-Agent", "HugoInvSee-Updater")
                        .timeout(Duration.ofMinutes(2))
                        .GET().build(), HttpResponse.BodyHandlers.ofFile(tmp));
                if (dl.statusCode() != 200 || Files.size(tmp) < 1000) {
                    Files.deleteIfExists(tmp);
                    return;
                }
                // .download-Endung, damit Fabric die halbe Datei nie lädt
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }

            scheduleDelete(currentJar);
            downloadedVersion = latest;
            HugoInvSeeClient.LOGGER.info("[HugoInvSee] Update {} geladen, aktiv nach Neustart.", latest);
        } catch (Exception e) {
            HugoInvSeeClient.LOGGER.warn("[HugoInvSee] Update-Check fehlgeschlagen: {}", e.toString());
        }
    }

    private static Path findOwnJar(ModContainer mod) {
        ModOrigin origin = mod.getOrigin();
        if (origin.getKind() != ModOrigin.Kind.PATH) return null;
        for (Path p : origin.getPaths()) {
            if (p.toString().toLowerCase(Locale.ROOT).endsWith(".jar") && Files.isRegularFile(p)) {
                return p.toAbsolutePath();
            }
        }
        return null;
    }

    /** Alte Jar beim Beenden löschen (Windows sperrt sie, daher über einen eigenen Prozess). */
    private static void scheduleDelete(Path oldJar) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                Files.deleteIfExists(oldJar);
            } catch (IOException locked) {
                if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                    try {
                        new ProcessBuilder("cmd", "/c",
                                "ping -n 4 127.0.0.1 >nul & del /f /q \"" + oldJar + "\"")
                                .start();
                    } catch (IOException ignored) {}
                } else {
                    oldJar.toFile().deleteOnExit();
                }
            }
        }, "HugoInvSee-Cleanup"));
    }

    /** Vergleicht z. B. "1.0.12" mit "1.0.9". */
    static int compareVersions(String a, String b) {
        String[] pa = a.split("[.+-]");
        String[] pb = b.split("[.+-]");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? parse(pa[i]) : 0;
            int y = i < pb.length ? parse(pb[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }
}
