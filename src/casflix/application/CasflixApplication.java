package casflix.application;

import casflix.catalog.FileMovieCatalog;
import casflix.transcoding.HandBrakeCliTranscoder;
import casflix.ui.Casflix;

import javax.swing.SwingUtilities;

/** Composition root: selects the initial storage and transcoder adapters. */
public final class CasflixApplication {
    private CasflixApplication() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Casflix(
                FileMovieCatalog::new,
                HandBrakeCliTranscoder::new,
                HandBrakeCliTranscoder::discoverExecutable
        ).start());
    }
}
