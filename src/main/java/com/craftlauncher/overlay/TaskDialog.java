package com.craftlauncher.overlay;

import com.craftlauncher.download.DownloadProgress;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Ui;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.Locale;

/// Modal dialog showing a running install, repair or verification task.
public final class TaskDialog {
    private final ProgressBar bar = new ProgressBar(0);
    private final Label stage = new Label("准备中…");
    private final Label current = new Label(" ");
    private final Label speed = new Label(" ");
    private final Label percent = new Label("0%");
    private final MButton cancel;
    private final VBox card;
    private Runnable onCancel = () -> { };

    /// Builds the dialog.
    ///
    /// @param title dialog title, e.g. `正在安装`
    /// @param subtitle instance description
    /// @param close closes the hosting modal
    public TaskDialog(String title, String subtitle, Runnable close) {
        StackPane iconTile = new StackPane(Ui.icon("cloud_download", 26));
        iconTile.getStyleClass().add("launch-icon");
        iconTile.setMinSize(52, 52);
        iconTile.setPrefSize(52, 52);
        iconTile.setMaxSize(52, 52);

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("modal-title");
        Label subtitleLabel = new Label(subtitle);
        subtitleLabel.getStyleClass().add("caption");
        HBox header = new HBox(14, iconTile, new VBox(3, titleLabel, subtitleLabel));
        header.setAlignment(Pos.CENTER_LEFT);

        bar.getStyleClass().add("progress-bar");
        bar.setPrefWidth(300);
        bar.setMaxWidth(Double.MAX_VALUE);
        percent.getStyleClass().add("caption");
        percent.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);

        HBox barRow = new HBox(12, bar, percent);
        barRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(bar, javafx.scene.layout.Priority.ALWAYS);

        stage.getStyleClass().add("caption");
        current.getStyleClass().add("path-text");
        current.setMaxWidth(400);
        speed.getStyleClass().add("caption");
        HBox metaRow = new HBox(10, stage, Ui.hSpacer(), speed);
        metaRow.setAlignment(Pos.CENTER_LEFT);

        cancel = MButton.text("取消", "close").onAction(() -> onCancel.run());
        HBox footer = new HBox(cancel);
        footer.setAlignment(Pos.CENTER_RIGHT);

        card = new VBox(14, header, barRow, metaRow, current, footer);
        card.getStyleClass().addAll("modal-card", "task-card");
        card.setPadding(new Insets(26));
        card.setMinWidth(440);
        card.setMaxWidth(440);
    }

    /// Returns the modal card node.
    public Node node() {
        return card;
    }

    /// Registers the cancel action.
    ///
    /// @param action runs when the user presses 取消
    public void onCancel(Runnable action) {
        this.onCancel = action;
    }

    /// Applies a progress snapshot; must be called on the JavaFX thread.
    ///
    /// @param progress latest snapshot
    public void update(DownloadProgress progress) {
        double fraction = progress.fraction();
        bar.setProgress(fraction);
        percent.setText(fraction > 0 && fraction < 0.1
                ? String.format(Locale.ROOT, "%.1f%%", fraction * 100)
                : Math.round(fraction * 100) + "%");
        if (progress.stage() != null && !progress.stage().isBlank()) {
            stage.setText(progress.stage() + (progress.total() > 0
                    ? "  " + progress.done() + "/" + progress.total()
                    : ""));
        }
        current.setText(progress.current() == null ? " " : progress.current());
        if (progress.bytesPerSecond() > 0) {
            speed.setText(formatBytes(progress.bytesPerSecond()) + "/s");
        } else if (progress.bytesTotal() > 0) {
            speed.setText(formatBytes(progress.bytesDone()) + " / " + formatBytes(progress.bytesTotal()));
        } else {
            speed.setText(" ");
        }
    }

    /// Formats a byte count with binary units.
    ///
    /// @param bytes byte count
    /// @return human readable size
    public static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes;
        String[] units = {"KB", "MB", "GB"};
        int unit = -1;
        do {
            value /= 1024;
            unit++;
        } while (value >= 1024 && unit < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }
}
