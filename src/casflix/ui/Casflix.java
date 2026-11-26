package casflix.ui;

import casflix.catalog.MovieCatalog;
import casflix.domain.Movie;
import casflix.transcoding.VideoTranscoder;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Casflix desktop interface for importing DVDs into the local Casflix library.
 */
public final class Casflix {
    private static final Color INK = new Color(28, 29, 43);
    private static final Color MUTED = new Color(104, 107, 124);
    private static final Color ACCENT = new Color(104, 75, 222);
    private static final Pattern PERCENT = Pattern.compile("(\\d{1,3}(?:\\.\\d+)?)\\s*%");

    private final JFrame frame = new JFrame("Casflix · Libreria video");
    private final JComboBox<File> drivePicker = new JComboBox<>();
    private final JTextField titleField = new JTextField();
    private final JTextField yearField = new JTextField();
    private final JTextField libraryField = new JTextField();
    private final JTextField transcoderPathField = new JTextField();
    private final JLabel statusLabel = new JLabel("Pronto · seleziona un DVD e la cartella archivio Casflix");
    private final JLabel outputLabel = new JLabel(" ");
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JTextArea logArea = new JTextArea();
    private final JButton scanButton = new JButton("Controlla DVD");
    private final JButton convertButton = new JButton("Digitalizza film");
    private final JButton cancelButton = new JButton("Annulla");

    private volatile Process activeProcess;
    private SwingWorker<ProcessResult, String> activeWorker;
    private boolean refreshingDrives;
    private final Function<Path, MovieCatalog> catalogFactory;
    private final Function<Path, VideoTranscoder> transcoderFactory;
    private final Supplier<Optional<Path>> transcoderDiscovery;

    public Casflix(Function<Path, MovieCatalog> catalogFactory,
                   Function<Path, VideoTranscoder> transcoderFactory,
                   Supplier<Optional<Path>> transcoderDiscovery) {
        this.catalogFactory = catalogFactory;
        this.transcoderFactory = transcoderFactory;
        this.transcoderDiscovery = transcoderDiscovery;
        buildWindow();
        refreshDrives();
        transcoderPathField.setText(transcoderDiscovery.get().map(Path::toString).orElse(""));
    }

    public void start() {
        frame.setVisible(true);
    }

    private void buildWindow() {
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(820, 650));
        frame.setSize(980, 760);
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 18));
        root.setBackground(new Color(248, 248, 252));
        root.setBorder(new EmptyBorder(24, 28, 22, 28));
        frame.setContentPane(root);

        JPanel header = new JPanel(new BorderLayout(0, 7));
        header.setOpaque(false);
        JLabel title = new JLabel("Casflix");
        title.setFont(new Font("Segoe UI", Font.BOLD, 29));
        title.setForeground(INK);
        JLabel subtitle = new JLabel("Prepara la tua raccolta DVD per la TV di casa");
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        subtitle.setForeground(MUTED);
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.CENTER);
        root.add(header, BorderLayout.NORTH);

        JPanel main = new JPanel(new BorderLayout(0, 14));
        main.setOpaque(false);
        root.add(main, BorderLayout.CENTER);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Color.WHITE);
        form.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(229, 229, 237)),
                new EmptyBorder(18, 18, 18, 18)));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(7, 6, 7, 6);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;

        int row = 0;
        addLabel(form, c, row, "Lettore DVD");
        c.gridx = 1;
        c.gridy = row++;
        c.gridwidth = 1;
        form.add(drivePicker, c);
        JButton refreshButton = new JButton("Aggiorna unità");
        refreshButton.addActionListener(e -> refreshDrives());
        c.gridx = 2;
        c.weightx = 0;
        form.add(refreshButton, c);
        drivePicker.addActionListener(e -> {
            if (!refreshingDrives) autoReadDiscLabel();
        });
        c.weightx = 1;

        addLabel(form, c, row, "Titolo del film");
        c.gridx = 1;
        c.gridy = row;
        form.add(titleField, c);
        JLabel yearLabel = new JLabel("Anno");
        yearLabel.setForeground(MUTED);
        c.gridx = 2;
        c.weightx = 0;
        form.add(yearLabel, c);
        yearField.setColumns(6);
        c.gridx = 3;
        form.add(yearField, c);
        c.weightx = 1;
        row++;

        addLabel(form, c, row, "Archivio Casflix");
        c.gridx = 1;
        c.gridy = row;
        c.gridwidth = 2;
        form.add(libraryField, c);
        JButton chooseLibrary = new JButton("Sfoglia…");
        chooseLibrary.addActionListener(e -> chooseDirectory(libraryField, "Scegli la cartella dell'archivio Casflix"));
        c.gridx = 3;
        c.gridwidth = 1;
        c.weightx = 0;
        form.add(chooseLibrary, c);
        c.weightx = 1;
        row++;

        addLabel(form, c, row, "Motore di conversione");
        c.gridx = 1;
        c.gridy = row;
        c.gridwidth = 2;
        form.add(transcoderPathField, c);
        JButton chooseTranscoderButton = new JButton("Seleziona…");
        chooseTranscoderButton.addActionListener(e -> chooseTranscoder());
        c.gridx = 3;
        c.gridwidth = 1;
        c.weightx = 0;
        form.add(chooseTranscoderButton, c);

        c.gridx = 1;
        c.gridy = row + 1;
        c.gridwidth = 3;
        c.weightx = 1;
        JLabel note = new JLabel("Il titolo viene proposto dall'etichetta del DVD, se presente; può essere generica. HandBrake non aggira protezioni.");
        note.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        note.setForeground(MUTED);
        form.add(note, c);

        JPanel actionRow = new JPanel(new BorderLayout(12, 0));
        actionRow.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        styleButton(scanButton, false);
        styleButton(convertButton, true);
        styleButton(cancelButton, false);
        cancelButton.setEnabled(false);
        scanButton.addActionListener(e -> scanDisc());
        convertButton.addActionListener(e -> convertDisc());
        cancelButton.addActionListener(e -> cancelCurrentTask());
        buttons.add(scanButton);
        buttons.add(convertButton);
        buttons.add(cancelButton);
        actionRow.add(buttons, BorderLayout.WEST);

        JPanel progressPanel = new JPanel(new BorderLayout(0, 6));
        progressPanel.setOpaque(false);
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        statusLabel.setForeground(INK);
        progressBar.setStringPainted(true);
        progressBar.setString("In attesa");
        progressBar.setBorderPainted(false);
        progressPanel.add(statusLabel, BorderLayout.NORTH);
        progressPanel.add(progressBar, BorderLayout.CENTER);
        outputLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        outputLabel.setForeground(MUTED);
        progressPanel.add(outputLabel, BorderLayout.SOUTH);
        actionRow.add(progressPanel, BorderLayout.CENTER);

        JPanel top = new JPanel(new BorderLayout(0, 14));
        top.setOpaque(false);
        top.add(form, BorderLayout.NORTH);
        top.add(actionRow, BorderLayout.CENTER);
        main.add(top, BorderLayout.NORTH);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Attività"));
        main.add(logScroll, BorderLayout.CENTER);

        JLabel footer = new JLabel("Casflix legge e archivia i film; il server li rende disponibili sulla rete di casa.");
        footer.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        footer.setForeground(MUTED);
        root.add(footer, BorderLayout.SOUTH);
    }

    private void addLabel(JPanel panel, GridBagConstraints c, int row, String text) {
        JLabel label = new JLabel(text);
        label.setForeground(INK);
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.weightx = 0;
        panel.add(label, c);
        c.weightx = 1;
    }

    private void styleButton(JButton button, boolean primary) {
        button.setFocusPainted(false);
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        if (primary) {
            button.setBackground(ACCENT);
            button.setForeground(Color.WHITE);
            button.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
            button.setOpaque(true);
        }
    }

    private void refreshDrives() {
        File selected = (File) drivePicker.getSelectedItem();
        refreshingDrives = true;
        try {
            drivePicker.removeAllItems();
            File[] roots = File.listRoots();
            if (roots != null) {
                for (File root : roots) {
                    drivePicker.addItem(root);
                }
            }
            drivePicker.setRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                              boolean isSelected, boolean cellHasFocus) {
                    super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                    if (value instanceof File root) {
                        String displayName = javax.swing.filechooser.FileSystemView.getFileSystemView()
                                .getSystemDisplayName(root);
                        setText(root.getAbsolutePath() + (displayName.isBlank() ? "" : " · " + displayName));
                    }
                    return this;
                }
            });
            if (selected != null) {
                drivePicker.setSelectedItem(selected);
            }
        } finally {
            refreshingDrives = false;
        }
        appendLog("Unità aggiornate. Inserisci il DVD nel lettore e seleziona la relativa unità.");
        if (selected != null) autoReadDiscLabel();
    }

    private void autoReadDiscLabel() {
        File source = selectedDrive();
        if (source == null || driveLetter(source).isEmpty()) return;

        new SwingWorker<DiscInfo, Void>() {
            @Override
            protected DiscInfo doInBackground() throws Exception {
                String letter = driveLetter(source);
                String script = "[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new(); "
                        + "$v = Get-CimInstance -ClassName Win32_LogicalDisk -Filter \"DeviceID='"
                        + letter + ":'\" -ErrorAction SilentlyContinue; "
                        + "if ($null -ne $v) { Write-Output ($v.DriveType.ToString() + '|' + $v.VolumeName) }";
                Process process = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                        "-Command", script).redirectErrorStream(true).start();
                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!output.isEmpty()) output.append('\n');
                        output.append(line);
                    }
                }
                if (process.waitFor() != 0) return new DiscInfo(false, "");
                String[] parts = output.toString().trim().split("\\|", 2);
                if (parts.length < 2) return new DiscInfo(false, "");
                return new DiscInfo("5".equals(parts[0].trim()), parts[1].trim());
            }

            @Override
            protected void done() {
                if (!source.equals(drivePicker.getSelectedItem())) return;
                try {
                    DiscInfo info = get();
                    if (!info.opticalDrive) return;
                    if (!info.volumeLabel.isBlank()) {
                        if (titleField.getText().isBlank()) {
                            titleField.setText(info.volumeLabel);
                            statusLabel.setText("Titolo suggerito dall'etichetta del DVD · controllalo prima di convertire");
                            appendLog("Etichetta DVD letta: " + info.volumeLabel);
                        }
                    } else {
                        statusLabel.setText("Il lettore è selezionato, ma il disco non espone un'etichetta");
                        appendLog("Nessuna etichetta leggibile sul DVD. Il titolo va inserito manualmente.");
                    }
                } catch (Exception ex) {
                    appendLog("Non riesco a leggere l'etichetta del disco: " + ex.getMessage());
                }
            }
        }.execute();
    }

    private static String driveLetter(File drive) {
        String root = drive.getAbsolutePath();
        if (root.length() >= 2 && root.charAt(1) == ':') {
            char letter = Character.toUpperCase(root.charAt(0));
            if (letter >= 'A' && letter <= 'Z') return String.valueOf(letter);
        }
        return "";
    }

    private void chooseDirectory(JTextField field, String title) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        String current = field.getText().trim();
        if (!current.isEmpty()) {
            chooser.setCurrentDirectory(new File(current));
        }
        if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
            field.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void chooseTranscoder() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Seleziona il programma di conversione");
        chooser.setFileFilter(new FileNameExtensionFilter("Programmi Windows (*.exe)", "exe"));
        String current = transcoderPathField.getText().trim();
        if (!current.isEmpty()) {
            chooser.setSelectedFile(new File(current));
        }
        if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
            transcoderPathField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void scanDisc() {
        File source = selectedDrive();
        Path cli = validatedTranscoder();
        if (source == null || cli == null) return;

        VideoTranscoder transcoder = transcoderFactory.apply(cli);
        List<String> command = transcoder.scanCommand(source.toPath());
        runTask(command, "Controllo del DVD…", result -> {
            if (result.exitCode == 0) {
                statusLabel.setText("DVD leggibile · la conversione userà la traccia principale");
                appendLog("Controllo completato. Seleziona Digitalizza film per creare il file.");
            } else {
                statusLabel.setText("Lettura non riuscita · controlla disco, lettore e motore di conversione");
                appendLog("Il motore di conversione ha terminato con codice " + result.exitCode + ".");
            }
        });
    }

    private void convertDisc() {
        File source = selectedDrive();
        Path cli = validatedTranscoder();
        if (source == null || cli == null) return;

        String title = titleField.getText().trim();
        String year = yearField.getText().trim();
        String library = libraryField.getText().trim();
        if (title.isEmpty()) {
            showError("Inserisci il titolo del film.");
            titleField.requestFocusInWindow();
            return;
        }
        if (!year.isEmpty() && !year.matches("\\d{4}")) {
            showError("L'anno deve contenere quattro cifre, oppure lascia il campo vuoto.");
            yearField.requestFocusInWindow();
            return;
        }
        if (library.isEmpty()) {
            showError("Scegli la cartella in cui Casflix conserverà i film.");
            libraryField.requestFocusInWindow();
            return;
        }

        final Path output;
        final Movie movie;
        final MovieCatalog catalog;
        try {
            catalog = catalogFactory.apply(Path.of(library));
            output = catalog.allocateVideoPath(title, year);
            movie = new Movie(title, year, output);
        } catch (Exception ex) {
            showError("Non riesco a preparare la cartella di destinazione: " + ex.getMessage());
            return;
        }

        VideoTranscoder transcoder = transcoderFactory.apply(cli);
        List<String> command = transcoder.encodeCommand(source.toPath(), output);

        outputLabel.setText("Destinazione: " + output);
        runTask(command, "Digitalizzazione in corso…", result -> {
            if (result.exitCode == 0 && Files.exists(output)) {
                try {
                    catalog.register(movie);
                    statusLabel.setText("Completato · film aggiunto all'archivio Casflix");
                    appendLog("Film e metadati Casflix salvati: " + output);
                    JOptionPane.showMessageDialog(frame,
                            "Film aggiunto all'archivio Casflix:\n" + output,
                            "Digitalizzazione completata", JOptionPane.INFORMATION_MESSAGE);
                } catch (IOException ex) {
                    statusLabel.setText("File creato · registrazione nel catalogo non riuscita");
                    appendLog("Il video esiste ma Casflix non ha salvato i metadati: " + ex.getMessage());
                    showError("Il video è stato creato, ma non è stato registrato nel catalogo Casflix.\n" + ex.getMessage());
                }
            } else {
                statusLabel.setText("Conversione non completata · controlla il registro attività");
                appendLog("Il motore di conversione ha terminato con codice " + result.exitCode + ".");
            }
        });
    }

    private File selectedDrive() {
        File source = (File) drivePicker.getSelectedItem();
        if (source == null) {
            showError("Non trovo unità disponibili. Inserisci il DVD e aggiorna l'elenco.");
            return null;
        }
        return source;
    }

    private Path validatedTranscoder() {
        String configured = transcoderPathField.getText().trim();
        Path executable = configured.isEmpty() ? transcoderDiscovery.get().orElse(null) : Path.of(configured);
        if (executable == null || !Files.isRegularFile(executable)) {
            showError("Seleziona l'eseguibile del motore di conversione.");
            return null;
        }
        transcoderPathField.setText(executable.toString());
        return executable;
    }

    private void runTask(List<String> command, String activity, java.util.function.Consumer<ProcessResult> onFinish) {
        if (activeWorker != null && !activeWorker.isDone()) return;
        setBusy(true, activity);
        appendLog("Avvio: " + String.join(" ", command));
        activeWorker = new SwingWorker<>() {
            @Override
            protected ProcessResult doInBackground() throws Exception {
                ProcessBuilder builder = new ProcessBuilder(command);
                builder.redirectErrorStream(true);
                activeProcess = builder.start();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        activeProcess.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        publish(line);
                        Matcher matcher = PERCENT.matcher(line);
                        if (matcher.find()) {
                            try {
                                int percent = Math.min(100, Math.max(0, (int) Math.round(Double.parseDouble(matcher.group(1)))));
                                setProgress(percent);
                            } catch (NumberFormatException ignored) {
                                // The log remains useful even if a progress value cannot be parsed.
                            }
                        }
                    }
                }
                int exitCode = activeProcess.waitFor();
                activeProcess = null;
                return new ProcessResult(exitCode);
            }

            @Override
            protected void process(List<String> chunks) {
                for (String line : chunks) appendLog(line);
            }

            @Override
            protected void done() {
                ProcessResult result;
                try {
                    result = get();
                } catch (Exception ex) {
                    result = new ProcessResult(-1);
                    appendLog("Errore: " + ex.getMessage());
                }
                activeProcess = null;
                setBusy(false, statusLabel.getText());
                onFinish.accept(result);
            }
        };
        activeWorker.addPropertyChangeListener(event -> {
            if ("progress".equals(event.getPropertyName())) {
                int value = (Integer) event.getNewValue();
                progressBar.setIndeterminate(false);
                progressBar.setValue(value);
                progressBar.setString(value + "%");
            }
        });
        activeWorker.execute();
    }

    private void cancelCurrentTask() {
        Process process = activeProcess;
        if (process != null) process.destroy();
        if (activeWorker != null) activeWorker.cancel(true);
        activeProcess = null;
        setBusy(false, "Operazione annullata");
        appendLog("Operazione annullata.");
    }

    private void setBusy(boolean busy, String status) {
        scanButton.setEnabled(!busy);
        convertButton.setEnabled(!busy);
        cancelButton.setEnabled(busy);
        drivePicker.setEnabled(!busy);
        statusLabel.setText(status);
        if (busy) {
            progressBar.setValue(0);
            progressBar.setIndeterminate(true);
            progressBar.setString("In corso…");
        } else {
            progressBar.setIndeterminate(false);
            if (progressBar.getValue() < 100) progressBar.setString("In attesa");
        }
    }

    private void appendLog(String message) {
        logArea.append(message + System.lineSeparator());
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(frame, message, "Casflix", JOptionPane.WARNING_MESSAGE);
    }

    private record ProcessResult(int exitCode) { }
    private record DiscInfo(boolean opticalDrive, String volumeLabel) { }
}
