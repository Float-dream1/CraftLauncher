package com.craftlauncher.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/// Bottom-center transient message, equivalent to Android's Snackbar.
public final class Snackbar {
    private final StackPane host = new StackPane();
    private SequentialTransition running;

    /// Creates the snackbar layer; it is mouse-transparent and bottom aligned.
    public Snackbar() {
        host.getStyleClass().add("snackbar-host");
        host.setMouseTransparent(true);
        host.setPickOnBounds(false);
        host.setAlignment(Pos.BOTTOM_CENTER);
        host.setPadding(new javafx.geometry.Insets(0, 0, 30, 0));
    }

    /// Returns the overlay node.
    public Node node() {
        return host;
    }

    /// Shows a message and replaces any message that is still visible.
    public void show(String message) {
        if (running != null) {
            running.stop();
        }
        Label label = new Label(message);
        label.getStyleClass().add("snackbar-text");
        HBox pill = new HBox(10, Ui.icon("check_circle", 18), label);
        pill.getStyleClass().add("snackbar");
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        host.getChildren().setAll(pill);

        pill.setOpacity(0);
        pill.setTranslateY(16);

        FadeTransition fadeIn = new FadeTransition(Duration.millis(160), pill);
        fadeIn.setToValue(1);
        TranslateTransition rise = new TranslateTransition(Duration.millis(200), pill);
        rise.setToY(0);
        rise.setInterpolator(javafx.animation.Interpolator.EASE_OUT);

        PauseTransition hold = new PauseTransition(Duration.millis(2200));

        FadeTransition fadeOut = new FadeTransition(Duration.millis(180), pill);
        fadeOut.setToValue(0);

        running = new SequentialTransition(new javafx.animation.ParallelTransition(fadeIn, rise), hold, fadeOut);
        running.setOnFinished(event -> {
            if (host.getChildren().contains(pill)) {
                host.getChildren().remove(pill);
            }
        });
        running.play();
    }
}
