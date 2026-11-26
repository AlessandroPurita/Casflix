package casflix.catalog;

import casflix.domain.Movie;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/** Filesystem-backed catalog, independent of any media server. */
public final class FileMovieCatalog implements MovieCatalog {
    private static final String METADATA_SUFFIX = ".casflix.properties";
    private final Path root;

    public FileMovieCatalog(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public Path allocateVideoPath(String title, String year) throws IOException {
        if (title == null || title.isBlank()) throw new IOException("Il titolo del film è obbligatorio.");
        String normalizedTitle = title.trim();
        String normalizedYear = year == null ? "" : year.trim();
        if (!normalizedYear.isEmpty() && !normalizedYear.matches("\\d{4}")) {
            throw new IOException("L'anno deve contenere quattro cifre oppure essere vuoto.");
        }

        String folderName = safeName(normalizedTitle + (normalizedYear.isEmpty() ? "" : " (" + normalizedYear + ")"));
        String fileName = safeName(normalizedTitle) + ".mkv";
        Path movieFolder = root.resolve(folderName).normalize();
        if (!movieFolder.startsWith(root)) throw new IOException("Percorso del film non valido.");
        Files.createDirectories(movieFolder);

        Path requested = movieFolder.resolve(fileName);
        if (isAvailable(requested)) return requested;
        String stem = fileName.substring(0, fileName.length() - ".mkv".length());
        for (int suffix = 2; ; suffix++) {
            Path candidate = movieFolder.resolve(stem + " (" + suffix + ").mkv");
            if (isAvailable(candidate)) return candidate;
        }
    }

    @Override
    public void register(Movie movie) throws IOException {
        Path video = movie.videoFile().toAbsolutePath().normalize();
        if (!video.startsWith(root)) throw new IOException("Il video deve trovarsi nell'archivio Casflix.");
        if (!Files.isRegularFile(video)) throw new IOException("Il file video non esiste: " + video);

        Properties metadata = new Properties();
        metadata.setProperty("formatVersion", "1");
        metadata.setProperty("title", movie.title());
        metadata.setProperty("year", movie.year());
        metadata.setProperty("videoFile", root.relativize(video).toString());

        Path metadataPath = metadataPath(video);
        Path temporary = Files.createTempFile(video.getParent(), ".casflix-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                metadata.store(output, "Casflix movie metadata");
            }
            try {
                Files.move(temporary, metadataPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, metadataPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @Override
    public List<Movie> list() throws IOException {
        if (!Files.isDirectory(root)) return List.of();

        List<Movie> movies = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path metadataPath : files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".mkv" + METADATA_SUFFIX))
                    .toList()) {
                movies.add(readMovie(metadataPath));
            }
        }
        movies.sort(Comparator.comparing(Movie::title, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Movie::year));
        return List.copyOf(movies);
    }

    private Movie readMovie(Path metadataPath) throws IOException {
        Properties metadata = new Properties();
        try (InputStream input = Files.newInputStream(metadataPath)) {
            metadata.load(input);
        }

        String title = metadata.getProperty("title");
        String year = metadata.getProperty("year", "");
        String videoFile = metadata.getProperty("videoFile");
        if (title == null || videoFile == null) {
            throw new IOException("Metadati Casflix incompleti: " + metadataPath);
        }

        Path video = root.resolve(videoFile).normalize();
        if (!video.startsWith(root) || !Files.isRegularFile(video)) {
            throw new IOException("File video indicato dai metadati non valido: " + metadataPath);
        }
        try {
            return new Movie(title, year, video);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Metadati Casflix non validi: " + metadataPath, ex);
        }
    }

    private static boolean isAvailable(Path path) {
        return !Files.exists(path) && !Files.exists(metadataPath(path));
    }

    private static Path metadataPath(Path video) {
        return video.resolveSibling(video.getFileName() + METADATA_SUFFIX);
    }

    private static String safeName(String value) {
        StringBuilder cleaned = new StringBuilder();
        for (char ch : value.trim().toCharArray()) {
            if (ch < 32 || "<>:\"/\\|?*".indexOf(ch) >= 0) cleaned.append('_');
            else cleaned.append(ch);
        }
        String result = cleaned.toString().strip();
        while (result.endsWith(".")) result = result.substring(0, result.length() - 1).stripTrailing();
        return result.isEmpty() ? "Film" : result;
    }
}
