package casflix.server;

import casflix.catalog.FileMovieCatalog;
import casflix.catalog.MovieCatalog;
import casflix.domain.Movie;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local HTTP server for the Casflix catalog and video files. */
public final class CasflixServer implements AutoCloseable {
    private static final Pattern STREAM_PATH = Pattern.compile("^/api/movies/([0-9a-f]{64})/stream$");
    private static final String INDEX_PAGE = """
            <!doctype html>
            <html lang="it">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <title>Casflix</title>
              <style>
                body{font:16px system-ui,sans-serif;max-width:900px;margin:2rem auto;padding:0 1rem;background:#f8f8fc;color:#1c1d2b}
                h1{margin-bottom:.25rem}p{color:#686b7c}.movie{display:flex;justify-content:space-between;align-items:center;gap:1rem;background:white;border:1px solid #e5e5ed;border-radius:10px;padding:1rem;margin:.75rem 0}
                button{background:#684bde;color:white;border:0;border-radius:6px;padding:.65rem 1rem;cursor:pointer}video{width:100%;margin-top:1rem;background:#111;border-radius:8px}
                @media(max-width:560px){.movie{align-items:flex-start;flex-direction:column}}
              </style>
            </head>
            <body>
              <h1>Casflix</h1>
              <p>Archivio video sulla rete di casa</p>
              <div id="status">Caricamento catalogo…</div>
              <section id="movies"></section>
              <video id="player" controls hidden></video>
              <script>
                const statusBox=document.querySelector('#status');
                const list=document.querySelector('#movies');
                const player=document.querySelector('#player');
                fetch('/api/movies').then(r=>{if(!r.ok)throw new Error('HTTP '+r.status);return r.json()})
                  .then(movies=>{
                    statusBox.textContent=movies.length ? movies.length+' film nel catalogo' : 'Catalogo vuoto: importa un film nella cartella Casflix.';
                    for(const movie of movies){
                      const row=document.createElement('article');row.className='movie';
                      const name=document.createElement('strong');name.textContent=movie.title+(movie.year?' ('+movie.year+')':'');
                      const play=document.createElement('button');play.textContent='Riproduci';
                      play.addEventListener('click',()=>{player.hidden=false;player.src=movie.streamUrl;player.load();player.play().catch(()=>{statusBox.textContent='Il browser potrebbe non supportare il formato MKV. L’API è disponibile per un client Casflix o un lettore compatibile.';});});
                      row.append(name,play);list.append(row);
                    }
                  }).catch(()=>{statusBox.textContent='Non riesco a caricare il catalogo Casflix.';});
              </script>
            </body>
            </html>
            """;

    private final HttpServer httpServer;
    private final ExecutorService executor;
    private final MovieCatalog catalog;
    private final Path libraryRoot;

    private CasflixServer(Path libraryRoot, int port) throws IOException {
        this.libraryRoot = libraryRoot.toAbsolutePath().normalize();
        this.catalog = new FileMovieCatalog(this.libraryRoot);
        this.executor = Executors.newFixedThreadPool(8);
        this.httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        this.httpServer.setExecutor(executor);
        this.httpServer.createContext("/", this::handleRequest);
    }

    public static void main(String[] args) throws Exception {
        String libraryArgument = option(args, "--library");
        if (libraryArgument == null || libraryArgument.isBlank()) {
            libraryArgument = System.getenv("CASFLIX_LIBRARY");
        }
        if (libraryArgument == null || libraryArgument.isBlank()) {
            System.err.println("Uso: java --add-modules jdk.httpserver -cp out casflix.server.CasflixServer --library \"D:\\Casflix\\Film\" [--port 8080]");
            System.err.println("In alternativa imposta la variabile CASFLIX_LIBRARY.");
            System.exit(2);
            return;
        }

        int port = 8080;
        String portArgument = option(args, "--port");
        if (portArgument != null) port = Integer.parseInt(portArgument);
        if (port < 1 || port > 65535) throw new IllegalArgumentException("La porta deve essere tra 1 e 65535.");

        Path libraryRoot = Path.of(libraryArgument).toAbsolutePath().normalize();
        Files.createDirectories(libraryRoot);
        CasflixServer app = new CasflixServer(libraryRoot, port);
        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            app.close();
            stopped.countDown();
        }, "casflix-shutdown"));

        app.start();
        System.out.println("Server Casflix attivo sulla porta " + port + ".");
        System.out.println("Archivio: " + libraryRoot);
        System.out.println("Sul portatile: http://localhost:" + port);
        System.out.println("Dagli altri dispositivi: usa l'indirizzo IP locale del portatile.");
        System.out.println("Premi Ctrl+C per fermare il server.");
        stopped.await();
    }

    private static String option(String[] args, String name) {
        for (int i = 0; i < args.length; i++) {
            if (name.equals(args[i])) {
                if (i + 1 >= args.length) throw new IllegalArgumentException("Manca il valore per " + name);
                return args[i + 1];
            }
        }
        return null;
    }

    private void start() {
        httpServer.start();
    }

    private void handleRequest(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if ("/".equals(path)) {
                if (!"GET".equals(method)) {
                    sendMethodNotAllowed(exchange, "GET");
                    return;
                }
                sendText(exchange, 200, "text/html; charset=utf-8", INDEX_PAGE);
                return;
            }
            if ("/api/health".equals(path)) {
                if (!"GET".equals(method)) {
                    sendMethodNotAllowed(exchange, "GET");
                    return;
                }
                sendJson(exchange, 200, "{\"status\":\"ok\"}");
                return;
            }
            if ("/api/movies".equals(path)) {
                if (!"GET".equals(method)) {
                    sendMethodNotAllowed(exchange, "GET");
                    return;
                }
                sendMovieList(exchange);
                return;
            }

            Matcher streamMatcher = STREAM_PATH.matcher(path);
            if (streamMatcher.matches()) {
                if (!"GET".equals(method) && !"HEAD".equals(method)) {
                    sendMethodNotAllowed(exchange, "GET, HEAD");
                    return;
                }
                sendMovie(exchange, streamMatcher.group(1), "HEAD".equals(method));
                return;
            }

            sendJson(exchange, 404, "{\"error\":\"not_found\"}");
        } catch (IOException ex) {
            System.err.println("Connessione Casflix interrotta: " + ex.getMessage());
            if (exchange.getResponseCode() == -1) {
                sendJson(exchange, 500, "{\"error\":\"server_error\"}");
            }
        } catch (Exception ex) {
            System.err.println("Errore richiesta Casflix: " + ex.getMessage());
            if (exchange.getResponseCode() == -1) {
                sendJson(exchange, 500, "{\"error\":\"server_error\"}");
            }
        } finally {
            exchange.close();
        }
    }

    private void sendMovieList(HttpExchange exchange) throws IOException {
        List<Movie> movies = catalog.list();
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < movies.size(); i++) {
            Movie movie = movies.get(i);
            if (i > 0) json.append(',');
            String id = idFor(movie);
            json.append("{\"id\":\"").append(id)
                    .append("\",\"title\":\"").append(jsonEscape(movie.title()))
                    .append("\",\"year\":\"").append(jsonEscape(movie.year()))
                    .append("\",\"fileName\":\"").append(jsonEscape(movie.videoFile().getFileName().toString()))
                    .append("\",\"streamUrl\":\"/api/movies/").append(id).append("/stream\"}");
        }
        json.append(']');
        sendJson(exchange, 200, json.toString());
    }

    private void sendMovie(HttpExchange exchange, String id, boolean headOnly) throws IOException {
        Movie movie = catalog.list().stream().filter(item -> idFor(item).equals(id)).findFirst().orElse(null);
        if (movie == null || !movie.videoFile().startsWith(libraryRoot)) {
            sendJson(exchange, 404, "{\"error\":\"movie_not_found\"}");
            return;
        }

        Path video = movie.videoFile();
        long fileSize = Files.size(video);
        ByteRange range;
        try {
            range = parseRange(exchange.getRequestHeaders().getFirst("Range"), fileSize);
        } catch (IllegalArgumentException ex) {
            exchange.getResponseHeaders().set("Content-Range", "bytes */" + fileSize);
            sendJson(exchange, 416, "{\"error\":\"invalid_range\"}");
            return;
        }

        long start = range == null ? 0 : range.start();
        long length = range == null ? fileSize : range.length();
        int status = range == null ? 200 : 206;
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "video/x-matroska");
        headers.set("Accept-Ranges", "bytes");
        headers.set("Cache-Control", "no-store");
        headers.set("Content-Length", Long.toString(length));
        if (range != null) headers.set("Content-Range", "bytes " + range.start() + "-" + range.end() + "/" + fileSize);

        if (headOnly || length == 0) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }

        try (InputStream input = Files.newInputStream(video)) {
            skipFully(input, start);
            exchange.sendResponseHeaders(status, length);
            try (OutputStream output = exchange.getResponseBody()) {
                byte[] buffer = new byte[64 * 1024];
                long remaining = length;
                while (remaining > 0) {
                    int count = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (count < 0) break;
                    output.write(buffer, 0, count);
                    remaining -= count;
                }
            }
        }
    }

    private static ByteRange parseRange(String header, long fileSize) {
        if (header == null || header.isBlank()) return null;
        if (fileSize <= 0 || !header.startsWith("bytes=") || header.indexOf(',') >= 0) {
            throw new IllegalArgumentException("Range non supportato.");
        }

        String value = header.substring("bytes=".length()).trim();
        int separator = value.indexOf('-');
        if (separator < 0 || separator != value.lastIndexOf('-')) throw new IllegalArgumentException("Range non valido.");
        String first = value.substring(0, separator).trim();
        String last = value.substring(separator + 1).trim();
        try {
            long start;
            long end;
            if (first.isEmpty()) {
                long suffixLength = Long.parseLong(last);
                if (suffixLength <= 0) throw new IllegalArgumentException("Range vuoto.");
                start = Math.max(0, fileSize - suffixLength);
                end = fileSize - 1;
            } else {
                start = Long.parseLong(first);
                end = last.isEmpty() ? fileSize - 1 : Long.parseLong(last);
                if (start < 0 || start >= fileSize || end < start) throw new IllegalArgumentException("Range fuori dal file.");
                end = Math.min(end, fileSize - 1);
            }
            return new ByteRange(start, end);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Range non valido.", ex);
        }
    }

    private static void skipFully(InputStream input, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0) {
            long skipped = input.skip(remaining);
            if (skipped > 0) {
                remaining -= skipped;
            } else if (input.read() < 0) {
                throw new IOException("Il file è terminato prima dell'intervallo richiesto.");
            } else {
                remaining--;
            }
        }
    }

    private static String idFor(Movie movie) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(movie.videoFile().toAbsolutePath().normalize().toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 non disponibile.", ex);
        }
    }

    private static String jsonEscape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (char ch : value.toCharArray()) {
            switch (ch) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) escaped.append(String.format("\\u%04x", (int) ch));
                    else escaped.append(ch);
                }
            }
        }
        return escaped.toString();
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        sendText(exchange, status, "application/json; charset=utf-8", json);
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static void sendMethodNotAllowed(HttpExchange exchange, String allowed) throws IOException {
        exchange.getResponseHeaders().set("Allow", allowed);
        sendJson(exchange, 405, "{\"error\":\"method_not_allowed\"}");
    }

    @Override
    public void close() {
        httpServer.stop(1);
        executor.shutdown();
    }

    private record ByteRange(long start, long end) {
        long length() {
            return end - start + 1;
        }
    }
}
