import com.google.gson.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.*;

/** Single writer. Each newline commits one complete input or one analyzer batch. */
final class RunJournal implements AutoCloseable {
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    private final Path dir;
    private final FileChannel lock, log;
    private final BufferedReader prior;
    final JsonObject original;
    private boolean appending;

    static String hash(Path file) throws IOException {
        MessageDigest md = digest();
        try (InputStream stream = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = stream.read(buffer)) != -1) md.update(buffer, 0, n);
        }
        return hex(md.digest());
    }

    static String hash(String text) {
        return hex(digest().digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return out.toString();
    }

    static void writeOnce(Path target, String text) throws IOException {
        byte[] content = text.getBytes(StandardCharsets.UTF_8);
        if (Files.exists(target)) {
            if (!Arrays.equals(Files.readAllBytes(target), content)) throw new IOException("Output differs: " + target);
            return;
        }
        Path tmp = Files.createTempFile(target.getParent(), ".writing-", ".part");
        try (FileChannel file = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
            write(file, content);
        }
        Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void write(FileChannel channel, byte[] bytes) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        while (buf.hasRemaining()) channel.write(buf);
        channel.force(true);
    }

    RunJournal(Path dir, JsonObject manifest) throws IOException {
        this.dir = dir;
        Files.createDirectories(dir);
        Path meta = dir.resolve("manifest.json");
        Path records = dir.resolve("predictions.jsonl");
        lock = FileChannel.open(dir.resolve(".run.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            if (lock.tryLock() == null) throw new IOException("Already running: " + dir);
            if (Files.exists(meta)) {
                JsonObject old;
                try (Reader in = Files.newBufferedReader(meta)) {
                    old = JsonParser.parseReader(in).getAsJsonObject();
                }
                if (!settings(old).equals(settings(manifest))) {
                    throw new IOException("Changed input, system, code or settings. Use a different run directory.");
                }
                original = old;
                if (!Files.exists(records) && (Files.exists(dir.resolve("metrics.tsv"))
                        || Files.exists(dir.resolve("coverage.tsv")))) {
                    throw new IOException("Missing prediction log in completed run");
                }
            } else {
                try (java.util.stream.Stream<Path> files = Files.list(dir)) {
                    if (files.anyMatch(p -> !p.getFileName().toString().equals(".run.lock")
                            && !p.getFileName().toString().matches("\\.writing-\\d+\\.part"))) {
                        throw new IOException("Unrecognized run directory: " + dir);
                    }
                }
                writeOnce(meta, JSON.toJson(manifest) + "\n");
                original = manifest;
            }
            log = FileChannel.open(records, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
            try {
                recoverTail();
                log.position(log.size());
                prior = Files.newBufferedReader(records);
            } catch (Throwable ex) { log.close(); throw ex; }
        } catch (Throwable ex) { lock.close(); throw ex; }
    }

    private static JsonObject settings(JsonObject value) {
        JsonObject settings = value.deepCopy();
        settings.remove("started");
        settings.remove("commit"); // Code and pom hashes are checked even after a documentation-only commit.
        settings.remove("dirty");
        return settings;
    }

    private void recoverTail() throws IOException {
        long end = log.size(), start = end;
        ByteBuffer buf = ByteBuffer.allocate(8192);
        scan: while (start > 0) {
            int n = (int) Math.min(start, buf.capacity());
            start -= n;
            buf.clear();
            buf.limit(n);
            log.position(start);
            while (buf.hasRemaining()) if (log.read(buf) < 0) throw new EOFException();
            for (int i = n - 1; i >= 0; i--) {
                if (buf.get(i) == '\n') { start += i + 1; break scan; }
            }
        }
        if (start == end) return;
        Path fragment = dir.resolve("interrupted-" + UUID.randomUUID() + ".part");
        try (FileChannel out = FileChannel.open(fragment, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            long pos = start;
            while (pos < end) {
                long copied = log.transferTo(pos, end - pos, out);
                if (copied <= 0) throw new IOException("Could not preserve interrupted row");
                pos += copied;
            }
            out.force(true);
        }
        log.truncate(start);
        log.force(true);
    }

    static JsonObject checked(String line) throws IOException {
        JsonObject record = JsonParser.parseString(line).getAsJsonObject();
        JsonElement checksum = record.remove("checksum");
        if (checksum == null || !hash(JSON.toJson(record)).equals(checksum.getAsString())) {
            throw new IOException("Corrupt committed row. Original log retained.");
        }
        return record;
    }

    JsonObject next() throws IOException {
        if (appending) return null;
        String line = prior.readLine();
        if (line != null) return checked(line);
        appending = true;
        return null;
    }

    void append(JsonObject row) throws IOException {
        if (!appending) throw new IOException("Unverified existing rows");
        JsonObject saved = row.deepCopy();
        saved.addProperty("checksum", hash(JSON.toJson(row)));
        write(log, (JSON.toJson(saved) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    void failure(JsonObject row) throws IOException {
        row.addProperty("time", Instant.now().toString());
        writeOnce(dir.resolve("failed-" + UUID.randomUUID() + ".json"), JSON.toJson(row) + "\n");
    }

    @Override public void close() throws IOException {
        try { prior.close(); }
        finally { try { log.close(); } finally { lock.close(); } }
    }
}
