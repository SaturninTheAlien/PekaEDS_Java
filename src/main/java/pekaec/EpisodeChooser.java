package pekaec;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Central episode selection dialog for PekaEDS.
 *
 * The application supplies exactly two episode roots: vanilla and player.
 * Each immediate subdirectory of a root is regarded as an episode.
 * No game or episode files are modified by this class.
 *
 * Compatible with Java 8 and later.
 */
public final class EpisodeChooser extends JDialog {

    public enum Source {
        VANILLA("Vanilla episodes", false),
        PLAYER("My episodes", true);

        private final String label;
        private final boolean writable;

        Source(String label, boolean writable) {
            this.label = label;
            this.writable = writable;
        }
    }

    private static final class Root {
        final Source source;
        final Path directory;

        Root(Source source, Path directory) {
            this.source = source;
            this.directory = Objects.requireNonNull(directory, "directory")
                    .toAbsolutePath().normalize();
        }
    }

    /** The episode context to pass to the individual editor tools. */
    public static final class Episode {
        public final Path directory;
        public final Source source;

        private Episode(Path directory, Root root) {
            this.directory = directory;
            this.source = root.source;
        }

        public String getName() {
            return directory.getFileName().toString();
        }

        /**
         * Vanilla episodes are always read-only.
         * Player episodes also require filesystem write permission.
         * This is not a security boundary: editors must enforce it when saving.
         */
        public boolean isWritable() {
            return source.writable && Files.isWritable(directory);
        }
    }

    private static final class ScanResult {
        final List<Episode> episodes = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();
    }

    private Episode selected;

    /**
     * Opens a modal chooser. Empty means Cancel or closing the window.
     * Player episodes are displayed first, with episodes sorted by name within each source.
     * May be called on or off the Swing event dispatch thread.
     */
    public static Optional<Episode> choose(Window owner,
                                           Path vanillaEpisodes,
                                           Path playerEpisodes) {
        ScanResult result = scan(Arrays.asList(
                new Root(Source.PLAYER, playerEpisodes),
                new Root(Source.VANILLA, vanillaEpisodes)));

        if (SwingUtilities.isEventDispatchThread()) {
            return showDialog(owner, result);
        }

        AtomicReference<Optional<Episode>> selection = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() ->
                    selection.set(showDialog(owner, result)));
            return selection.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Episode selection interrupted", ex);
        } catch (InvocationTargetException ex) {
            throw new IllegalStateException("Cannot open episode chooser", ex.getCause());
        }
    }

    private static Optional<Episode> showDialog(Window owner, ScanResult result) {
        EpisodeChooser dialog = new EpisodeChooser(owner, result);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.selected);
    }

    private static ScanResult scan(List<Root> roots) {
        ScanResult result = new ScanResult();
        Map<Path, Episode> uniqueEpisodes = new LinkedHashMap<>();

        for (Root root : roots) {
            Objects.requireNonNull(root, "root");

            try {
                if (root.source == Source.PLAYER && Files.notExists(root.directory)) {
                    continue;
                }
                Path realRoot = root.directory.toRealPath();

                try (Stream<Path> entries = Files.list(realRoot)) {
                    List<Path> directories = entries
                            .filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                            .sorted(Comparator.comparing(
                                    path -> path.getFileName().toString(),
                                    String.CASE_INSENSITIVE_ORDER))
                            .collect(Collectors.toList());

                    for (Path directory : directories) {
                        Path realDirectory = directory.toRealPath();
                        Episode existing = uniqueEpisodes.get(realDirectory);

                        // If the same episode was supplied from multiple roots,
                        // a read-only source always takes precedence.
                        if (existing == null
                                || (existing.source.writable && !root.source.writable)) {
                            uniqueEpisodes.put(realDirectory,
                                    new Episode(realDirectory, root));
                        }
                    }
                }
            } catch (IOException | java.io.UncheckedIOException | SecurityException ex) {
                result.warnings.add(root.source.label + ": " + root.directory
                        + " (" + (ex.getMessage() == null
                        ? "Unavailable" : ex.getMessage()) + ")");
            }
        }

        result.episodes.addAll(uniqueEpisodes.values());
        return result;
    }

    private EpisodeChooser(Window owner, ScanResult result) {
        super(owner, "PekaEDS - Select episode", Dialog.ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        setContentPane(content);

        JLabel prompt = new JLabel("Select an episode to open:");
        content.add(prompt, BorderLayout.NORTH);

        final EpisodeTableModel model = new EpisodeTableModel(result.episodes);
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.setRowHeight(Math.max(table.getRowHeight(), 24));
        table.getColumnModel().getColumn(0).setPreferredWidth(240);
        table.getColumnModel().getColumn(1).setPreferredWidth(170);
        table.getColumnModel().getColumn(2).setPreferredWidth(100);
        table.setAutoCreateRowSorter(true);
        TableRowSorter<?> sorter = (TableRowSorter<?>) table.getRowSorter();
        sorter.setSortsOnUpdates(true);
        prompt.setLabelFor(table);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(560, 280));
        content.add(scroll, BorderLayout.CENTER);

        JTextField path = new JTextField();
        path.setEditable(false);
        path.setFocusable(true);
        JLabel pathLabel = new JLabel("Folder:");
        pathLabel.setLabelFor(path);

        JLabel status = new JLabel(" ");
        JButton open = new JButton("Open");
        JButton cancel = new JButton("Cancel");

        Runnable updateSelection = () -> {
            int row = table.getSelectedRow();
            Episode episode = row < 0 ? null
                    : model.getEpisode(table.convertRowIndexToModel(row));

            open.setEnabled(episode != null);
            path.setText(episode == null ? "" : episode.directory.toString());
            path.setCaretPosition(0);

            if (episode == null) {
                status.setText(result.episodes.isEmpty()
                        ? "No episodes found." : "Select an episode.");
            } else {
                status.setText(episode.isWritable()
                        ? "Editable episode."
                        : "Read-only episode. Changes cannot be saved here.");
            }
        };

        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                updateSelection.run();
            }
        });

        Runnable openSelected = () -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                selected = model.getEpisode(table.convertRowIndexToModel(row));
                dispose();
            }
        };

        open.addActionListener(event -> openSelected.run());
        cancel.addActionListener(event -> dispose());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)
                        && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0) {
                    openSelected.run();
                }
            }
        });

        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openEpisode");
        table.getActionMap().put("openEpisode", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                openSelected.run();
            }
        });

        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel");
        getRootPane().getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dispose();
            }
        });
        getRootPane().setDefaultButton(open);

        JPanel pathPanel = new JPanel(new BorderLayout(8, 0));
        pathPanel.add(pathLabel, BorderLayout.WEST);
        pathPanel.add(path, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        if (!result.warnings.isEmpty()) {
            JButton details = new JButton("Folder warnings (" + result.warnings.size() + ")");
            details.addActionListener(event -> {
                JTextArea message = new JTextArea(String.join("\n", result.warnings), 7, 48);
                message.setEditable(false);
                message.setLineWrap(true);
                message.setWrapStyleWord(true);
                JOptionPane.showMessageDialog(this, new JScrollPane(message),
                        "Some episode folders could not be read",
                        JOptionPane.WARNING_MESSAGE);
            });
            buttons.add(details);
        }
        buttons.add(cancel);
        buttons.add(open);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.add(pathPanel, BorderLayout.NORTH);
        bottom.add(status, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.SOUTH);
        content.add(bottom, BorderLayout.SOUTH);

        if (!result.episodes.isEmpty()) {
            table.setRowSelectionInterval(0, 0);
        }
        updateSelection.run();

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    private static final class EpisodeTableModel extends AbstractTableModel {
        private final List<Episode> episodes;
        private final String[] columns = {"Episode", "Source", "Access"};

        EpisodeTableModel(List<Episode> episodes) {
            this.episodes = episodes;
        }

        Episode getEpisode(int row) {
            return episodes.get(row);
        }

        @Override
        public int getRowCount() {
            return episodes.size();
        }

        @Override
        public int getColumnCount() {
            return columns.length;
        }

        @Override
        public String getColumnName(int column) {
            return columns[column];
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return String.class;
        }

        @Override
        public Object getValueAt(int row, int column) {
            Episode episode = getEpisode(row);
            switch (column) {
                case 0: return episode.getName();
                case 1: return episode.source.label;
                case 2: return episode.isWritable() ? "Editable" : "Read-only";
                default: throw new IndexOutOfBoundsException("Column " + column);
            }
        }
    }
}
