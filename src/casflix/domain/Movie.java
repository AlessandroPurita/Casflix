package casflix.domain;

import java.nio.file.Path;
import java.util.Objects;

/** A movie stored in the Casflix library. */
public record Movie(String title, String year, Path videoFile) {
    public Movie {
        title = Objects.requireNonNull(title, "title").trim();
        year = Objects.requireNonNullElse(year, "").trim();
        videoFile = Objects.requireNonNull(videoFile, "videoFile").toAbsolutePath().normalize();

        if (title.isEmpty()) throw new IllegalArgumentException("Il titolo del film è obbligatorio.");
        if (!year.isEmpty() && !year.matches("\\d{4}")) {
            throw new IllegalArgumentException("L'anno deve contenere quattro cifre oppure essere vuoto.");
        }
    }
}
