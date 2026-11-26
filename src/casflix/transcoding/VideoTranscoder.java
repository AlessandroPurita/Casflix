package casflix.transcoding;

import java.nio.file.Path;
import java.util.List;

/** Boundary for video tools that can inspect discs and create library files. */
public interface VideoTranscoder {
    List<String> scanCommand(Path source);

    List<String> encodeCommand(Path source, Path destination);
}
