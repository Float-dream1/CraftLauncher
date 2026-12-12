package com.craftlauncher.ui;

import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/// Full-window modal layer with a dimmed scrim and a scale-in card.
public final class ModalHost extends StackPane {
    private final Region scrim = new Region();
    private final StackPane cardHost = new StackPane();
    private boolean open;
    private boolean dismissible;
    private long generation;
    private EventHandler<KeyEvent> escapeHandler;

    /// Builds the modal layer; it is hidden until [#show] is called.
    public ModalHost() {
        getStyleClass().add("modal-host");
        setPickOnBounds(false);
        setVisible(false);
        setAlignment(Pos.CENTER);

        scrim.getStyleClass().add("scrim");
        scrim.setPickOnBounds(true);
        scrim.setOpacity(0);
        scrim.setOnMouseClicked(event -> {
            if (dismissible) {
                close();
            }
        });

        getChildren().addAll(scrim, cardHost);
        cardHost.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        cardHost.setPickOnBounds(false);
    }

    /// Shows a modal card.
    ///
    /// @param card the card content
    /// @param dismissible whether clicking the scrim or pressing Escape closes it
    public void show(Node card, boolean dismissible) {
        generation++;
        this.dismissible = dismissible;
        cardHost.getChildren().setAll(card);
        setVisible(true);
        open = true;

        scrim.setOpacity(0);
        card.setOpacity(0);
        card.setScaleX(0.94);
        card.setScaleY(0.94);

        FadeTransition scrimIn = new FadeTransition(Duration.millis(180), scrim);
        scrimIn.setToValue(1);
        FadeTransition cardIn = new FadeTransition(Duration.millis(200), card);
        cardIn.setToValue(1);
        ScaleTransition scaleIn = new ScaleTransition(Duration.millis(200), card);
        scaleIn.setToX(1);
        scaleIn.setToY(1);
        new ParallelTransition(scrimIn, cardIn, scaleIn).play();

        if (getScene() != null && escapeHandler == null) {
            escapeHandler = event -> {
                if (event.getCode() == KeyCode.ESCAPE && dismissible) {
                    close();
                }
            };
            getScene().addEventFilter(KeyEvent.KEY_PRESSED, escapeHandler);
        }
    }

    /// Plays the exit animation and hides the layer.
    public void close() {
        if (!open) {
            return;
        }
        open = false;
        long token = generation;
        Node card = cardHost.getChildren().isEmpty() ? null : cardHost.getChildren().get(0);

        FadeTransition scrimOut = new FadeTransition(Duration.millis(160), scrim);
        scrimOut.setToValue(0);
        ParallelTransition exit = new ParallelTransition(scrimOut);
        if (card != null) {
            FadeTransition cardOut = new FadeTransition(Duration.millis(150), card);
            cardOut.setToValue(0);
            ScaleTransition scaleOut = new ScaleTransition(Duration.millis(150), card);
            scaleOut.setToX(0.96);
            scaleOut.setToY(0.96);
            exit.getChildren().addAll(cardOut, scaleOut);
        }
        exit.setOnFinished(event -> {
            if (token != generation) {
                // A newer modal replaced this one while the exit animation was playing.
                return;
            }
            setVisible(false);
            cardHost.getChildren().clear();
        });
        exit.play();

        removeEscapeHandler();
    }

    /// Returns whether a modal is currently displayed.
    public boolean isOpen() {
        return open;
    }

    /// Removes the escape filter from the scene.
    private void removeEscapeHandler() {
        if (escapeHandler != null && getScene() != null) {
            getScene().removeEventFilter(KeyEvent.KEY_PRESSED, escapeHandler);
            escapeHandler = null;
        }
    }
}
