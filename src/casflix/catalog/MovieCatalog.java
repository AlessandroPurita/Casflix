package casflix.catalog;

import casflix.domain.Movie;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Storage boundary used by Casflix features that manage the movie collection. */
public interface MovieCatalog {
    Path allocateVideoPath(String title, String year) throws IOException;

    void register(Movie movie) throws IOException;

    List<Movie> list() throws IOException;
}
