package com.craftlauncher.screen;

import com.craftlauncher.App;
import com.craftlauncher.core.ScreenId;
import com.craftlauncher.ui.Ui;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/// Base class for the five destinations.
///
/// Screens are rebuilt on every navigation so they always render the current
/// application state; the helpers below keep the markup consistent.
public abstract class Screen {
    /// The application shell.
    protected final App app;

    /// Creates a screen bound to the application.
    protected Screen(App app) {
        this.app = app;
    }

    /// The destination this screen belongs to.
    public abstract ScreenId id();

    /// Builds the screen content from the current state.
    public abstract Node build();

    /// Creates the scrollable page container.
    protected VBox page() {
        VBox content = new VBox(22);
        content.getStyleClass().add("page");
        content.setPadding(new Insets(20, 32, 32, 32));
        content.setMaxWidth(Double.MAX_VALUE);
        return content;
    }

    /// A section header with an optional trailing action.
    protected HBox section(String title, Node... trailing) {
        Label label = new Label(title);
        label.getStyleClass().add("section-title");
        HBox header = new HBox(8, label, Ui.hSpacer());
        header.getChildren().addAll(trailing);
        header.setAlignment(Pos.CENTER_LEFT);
        return header;
    }

    /// A plain Material surface card.
    protected VBox card(double spacing, Node... children) {
        VBox card = new VBox(spacing, children);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(20, 22, 20, 22));
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    /// A row inside a settings card: title and subtitle on the left, control right.
    protected HBox settingRow(String title, String subtitle, Node control) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("row-title");
        Label subtitleLabel = new Label(subtitle);
        subtitleLabel.getStyleClass().add("caption");
        VBox text = new VBox(3, titleLabel, subtitleLabel);

        HBox row = new HBox(16, text, Ui.hSpacer());
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(10, 0, 10, 0));
        if (control != null) {
            row.getChildren().add(control);
        }
        return row;
    }

    /// A rounded colored square showing the first letter of a version or account.
    protected StackPane accentTile(String initial, String accent, double size, String styleClass) {
        StackPane tile = new StackPane();
        tile.getStyleClass().addAll(styleClass, "accent-" + accent);
        tile.setMinSize(size, size);
        tile.setPrefSize(size, size);
        tile.setMaxSize(size, size);
        Label letter = new Label(initial);
        letter.getStyleClass().add("tile-label");
        letter.setStyle("-fx-font-size: " + Math.round(size * 0.4) + "px;");
        tile.getChildren().add(letter);
        return tile;
    }

    /// A wrapping row of cards.
    protected FlowPane cardRow() {
        FlowPane pane = new FlowPane(14, 14);
        pane.setPrefWrapLength(920);
        return pane;
    }
}
