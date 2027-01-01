package sh.aki.luckyarcade.paper;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * The resource pack: models and pictures from plugins/LuckyArcade/pack/, plus an item definition for each model, so
 * an item whose item_model is luckyarcade:&lt;name&gt; shows it. No vanilla item is changed (before 1.21.4 one is, see
 * {@link Pictures}).
 */
final class Pack implements Listener {
    static final UUID ID = UUID.nameUUIDFromBytes("luckyarcade:pack".getBytes(StandardCharsets.UTF_8));
    static final String PATH = "/luckyarcade.zip";

    private final LuckyArcadePlugin plugin;
    private final File jar;
    private volatile Archive archive;
    private HttpServer server;
    private java.util.concurrent.ExecutorService workers;
    /** Downloads going on from each address: a few at once each, so one slow client can't hold up everyone. */
    private final java.util.concurrent.ConcurrentHashMap<java.net.InetAddress, java.util.concurrent.atomic.AtomicInteger> busy =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final int WORKERS = 8, PER_ADDRESS = 2;

    Pack(LuckyArcadePlugin plugin, File jar) {
        this.plugin = plugin;
        this.jar = jar;
    }

    Path folder() {
        return plugin.getDataFolder().toPath().resolve("pack");
    }

    /**
     * Copies the bundled pictures and models out, so server owners can change them. A file already there is
     * replaced by a newer bundled one only if it is still the one we put there: files the owner changed stay.
     */
    void unpackDefaults() throws IOException {
        Path record = plugin.getDataFolder().toPath().resolve("pack-defaults.properties");
        java.util.Properties shipped = new java.util.Properties();
        if (Files.exists(record)) {
            try (InputStream in = Files.newInputStream(record)) {
                shipped.load(in);
            }
        }
        boolean changed = false;
        try (JarFile j = new JarFile(jar)) {
            Enumeration<JarEntry> entries = j.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                if (e.isDirectory() || !e.getName().startsWith("pack/")) continue;
                Path out = plugin.getDataFolder().toPath().resolve(e.getName()).normalize();
                if (!out.startsWith(folder())) continue;
                byte[] bundled;
                try (InputStream in = j.getInputStream(e)) {
                    bundled = in.readAllBytes();
                }
                String now = hash(bundled);
                if (Files.exists(out)) {
                    String was = shipped.getProperty(e.getName());
                    String there = hash(Files.readAllBytes(out));
                    if (there.equals(now)) {
                        if (!now.equals(was)) {
                            shipped.setProperty(e.getName(), now);
                            changed = true;
                        }
                        continue;
                    }
                    // Changed by the owner (or from before this was recorded): leave it.
                    if (was == null || !was.equals(there)) continue;
                }
                Files.createDirectories(out.getParent());
                Files.write(out, bundled);
                shipped.setProperty(e.getName(), now);
                changed = true;
            }
        }
        if (changed) {
            try (var w = Files.newBufferedWriter(record)) {
                shipped.store(w, "What Lucky Arcade last put in pack/: files still matching are updated with the plugin");
            }
        }
    }

    private static String hash(byte[] data) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Builds the zip. Returns true when it changed. */
    boolean build() throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        Path root = folder();
        if (Files.isDirectory(root)) {
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                    String name = root.relativize(p).toString().replace(File.separatorChar, '/');
                    if (name.startsWith(".") || name.contains("/.")) continue;
                    files.put(name, Files.readAllBytes(p));
                }
            }
        }
        files.putAll(itemDefinitions(files));

        Archive previous = archive;
        Archive next = prepare(files, previous);
        Path output = plugin.getDataFolder().toPath().resolve("luckyarcade.zip");
        // Restore the zip if an administrator deleted or replaced it between reloads.
        if (next != previous || !Files.isRegularFile(output) || Files.size(output) != next.zip.length
                || !java.util.Arrays.equals(Files.readAllBytes(output), next.zip)) {
            Files.write(output, next.zip);
        }
        archive = next;
        return previous == null || !previous.sha1.equals(next.sha1);
    }

    record Archive(Map<String, String> sources, byte[] zip, String sha1) {}

    static Archive prepare(Map<String, byte[]> files, Archive previous) throws IOException {
        // Include the generated item definitions. A settings change can alter them without touching pack/.
        Map<String, String> sources = new TreeMap<>();
        files.forEach((name, data) -> sources.put(name, hash(data)));
        if (previous != null && previous.sources.equals(sources)) return previous;

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                ZipEntry e = new ZipEntry(f.getKey());
                e.setTime(0); // same input, same zip, same hash: players keep their cached copy
                out.putNextEntry(e);
                out.write(f.getValue());
                out.closeEntry();
            }
        }
        byte[] next = bytes.toByteArray();
        String hash;
        try {
            hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(next));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        return new Archive(Map.copyOf(sources), next, hash);
    }

    /** assets/luckyarcade/items/&lt;name&gt;.json for each model in assets/luckyarcade/models/item/ (before 1.21.4: one file for all, see {@link Pictures}). */
    private static Map<String, byte[]> itemDefinitions(Map<String, byte[]> files) {
        Map<String, byte[]> out = new TreeMap<>();
        String models = "assets/luckyarcade/models/item/";
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String f : files.keySet()) {
            if (!f.startsWith(models) || !f.endsWith(".json")) continue;
            String name = f.substring(models.length(), f.length() - 5);
            names.add(name);
            if (!Pictures.BY_NAME) continue;
            String json = "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"luckyarcade:item/" + name + "\"}}";
            out.put("assets/luckyarcade/items/" + name + ".json", json.getBytes(StandardCharsets.UTF_8));
        }
        if (!Pictures.BY_NAME) out.put(Pictures.NUMBERED_FILE, Pictures.numberedModel(names).getBytes(StandardCharsets.UTF_8));
        return out;
    }

    void startServer(Settings.PackSettings s) throws IOException {
        stopServer();
        if (!s.enabled() || !s.url().isEmpty()) return;
        server = HttpServer.create(new InetSocketAddress(s.bind(), s.port()), 16);
        // Several downloads at once (the default is one at a time, so a slow one stopped the rest).
        workers = java.util.concurrent.Executors.newFixedThreadPool(WORKERS, r -> {
            Thread t = new Thread(r, "LuckyArcade pack");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(workers);
        server.createContext("/", ex -> {
            java.net.InetAddress from = ex.getRemoteAddress().getAddress();
            java.util.concurrent.atomic.AtomicInteger mine = busy.computeIfAbsent(from, a -> new java.util.concurrent.atomic.AtomicInteger());
            try (ex) {
                if (mine.incrementAndGet() > PER_ADDRESS) {
                    ex.sendResponseHeaders(429, -1);
                    return;
                }
                Archive current = archive;
                byte[] body = current == null ? null : current.zip;
                if (!ex.getRequestURI().getPath().equals(PATH) || body == null) {
                    ex.sendResponseHeaders(404, -1);
                    return;
                }
                ex.getResponseHeaders().set("Content-Type", "application/zip");
                boolean head = ex.getRequestMethod().equalsIgnoreCase("HEAD");
                ex.sendResponseHeaders(200, head ? -1 : body.length);
                if (!head) {
                    try (OutputStream out = ex.getResponseBody()) {
                        out.write(body);
                    }
                }
            } finally {
                if (mine.decrementAndGet() <= 0) busy.remove(from, mine);
            }
        });
        server.start();
        plugin.getLogger().info("Handing out the resource pack on port " + s.port());
    }

    void stopServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (workers != null) {
            workers.shutdownNow();
            workers = null;
        }
    }

    private String url(Player p, Settings.PackSettings s) {
        if (!s.url().isEmpty()) return s.url();
        String host = null;
        InetSocketAddress virtual = p.getVirtualHost();
        if (virtual != null) host = virtual.getHostString();
        if (host == null || host.isBlank()) host = Bukkit.getIp();
        if (host == null || host.isBlank()) host = "localhost";
        // Forge-style markers after a NUL, and the trailing dot of a fully qualified name.
        int nul = host.indexOf('\0');
        if (nul >= 0) host = host.substring(0, nul);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]";
        return "http://" + host + ":" + s.port() + PATH;
    }

    void send(Player p) {
        Settings.PackSettings s = plugin.settings().pack();
        Archive current = archive;
        if (!s.enabled() || current == null) return;
        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(ID, URI.create(url(p, s)), current.sha1);
            p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .replace(false)
                    .required(s.required())
                    .prompt(plugin.lang().get(p, "pack.prompt")));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "Bad resource pack address for " + p.getName(), e);
        }
    }

    void sendAll() {
        for (Player p : Bukkit.getOnlinePlayers()) send(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        send(e.getPlayer());
    }
}
