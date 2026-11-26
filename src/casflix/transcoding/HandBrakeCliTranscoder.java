package casflix.transcoding;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** HandBrakeCLI adapter; command-line details stay outside the UI and catalog. */
public final class HandBrakeCliTranscoder implements VideoTranscoder {
    private final Path executable;

    public HandBrakeCliTranscoder(Path executable) {
        this.executable = Objects.requireNonNull(executable, "executable").toAbsolutePath().normalize();
    }

    public static Optional<Path> discoverExecutable() {
        List<Path> candidates = new ArrayList<>();
        candidates.add(Path.of("C:\\Program Files\\HandBrake\\HandBrakeCLI.exe"));
        candidates.add(Path.of("C:\\Program Files (x86)\\HandBrake\\HandBrakeCLI.exe"));
        String path = System.getenv("PATH");
        if (path != null) {
            for (String directory : path.split(Pattern.quote(File.pathSeparator))) {
                if (!directory.isBlank()) candidates.add(Path.of(directory, "HandBrakeCLI.exe"));
            }
        }
        return candidates.stream().filter(Files::isRegularFile).findFirst();
    }

    @Override
    public List<String> scanCommand(Path source) {
        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.add("--json");
        command.add("-i");
        command.add(source.toAbsolutePath().normalize().toString());
        command.add("-t");
        command.add("0");
        return List.copyOf(command);
    }

    @Override
    public List<String> encodeCommand(Path source, Path destination) {
        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.add("-i");
        command.add(source.toAbsolutePath().normalize().toString());
        command.add("--main-feature");
        command.add("-o");
        command.add(destination.toAbsolutePath().normalize().toString());
        command.add("-f");
        command.add("av_mkv");
        command.add("-e");
        command.add("x264");
        command.add("-q");
        command.add("20");
        command.add("-E");
        command.add("av_aac");
        command.add("-B");
        command.add("160");
        command.add("--audio-lang-list");
        command.add("ita,eng");
        command.add("--all-audio");
        command.add("--subtitle-lang-list");
        command.add("ita,eng");
        command.add("--all-subtitles");
        return List.copyOf(command);
    }
}
