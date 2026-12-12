package com.craftlauncher.overlay;

import com.craftlauncher.download.VerifyReport;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Ui;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/// Modal dialog that reports the outcome of an integrity check and offers a repair.
public final class VerifyDialog {
    private final VerifyReport report;
    private final Runnable close;
    private final Runnable onRepair;

    /// Builds the dialog.
    ///
    /// @param report verification result
    /// @param close closes the hosting modal
    /// @param onRepair starts the repair flow, ignored when the installation is healthy
    public VerifyDialog(VerifyReport report, Runnable close, Runnable onRepair) {
        this.report = report;
        this.close = close;
        this.onRepair = onRepair;
    }

    /// Returns the modal card node.
    public Node node() {
        StackPane iconTile = new StackPane(Ui.icon(report.healthy() ? "verified" : "warning", 26));
        iconTile.getStyleClass().add("launch-icon");
        iconTile.setMinSize(52, 52);
        iconTile.setPrefSize(52, 52);
        iconTile.setMaxSize(52, 52);

        Label title = new Label("完整性校验");
        title.getStyleClass().add("modal-title");
        Label subtitle = new Label(report.versionId() + (report.healthy() ? " · 文件完整" : " · 发现缺失文件"));
        subtitle.getStyleClass().add("caption");
        HBox header = new HBox(14, iconTile, new VBox(3, title, subtitle));
        header.setAlignment(Pos.CENTER_LEFT);

        Label summary = new Label(report.healthy()
                ? "共检查 " + report.total() + " 个文件，全部通过校验。"
                : "共检查 " + report.total() + " 个文件，有 " + report.missing()
                + " 个缺失或损坏（约 " + TaskDialog.formatBytes(report.missingBytes()) + "）。");
        summary.getStyleClass().add("body-text");
        summary.setWrapText(true);

        VBox problems = new VBox(4);
        for (String problem : report.problems()) {
            Label line = new Label("· " + problem);
            line.getStyleClass().add("path-text");
            problems.getChildren().add(line);
        }
        ScrollPane scroll = new ScrollPane(problems);
        scroll.getStyleClass().add("page-scroll");
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(problems.getChildren().isEmpty() ? 0 : 96);
        scroll.setVisible(!problems.getChildren().isEmpty());
        scroll.setManaged(!problems.getChildren().isEmpty());

        HBox footer = new HBox(8);
        if (!report.healthy()) {
            footer.getChildren().add(MButton.filled("补全文件", "file_download").onAction(onRepair));
        }
        footer.getChildren().add(MButton.text("关闭", null).onAction(close));
        footer.setAlignment(Pos.CENTER_RIGHT);

        VBox card = new VBox(16, header, summary, scroll, footer);
        card.getStyleClass().addAll("modal-card", "verify-card");
        card.setPadding(new Insets(26));
        card.setMinWidth(440);
        card.setMaxWidth(440);
        return card;
    }
}
