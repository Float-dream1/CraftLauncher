package com.craftlauncher.ui;

import java.util.function.Consumer;
import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/// A Material 3 switch with a sliding thumb.
///
/// The switch's background acts as the track, so the thumb travels inside the
/// padded area: `52 - 2 * 4 - 24 = 20` pixels.
public final class MSwitch extends StackPane {
    private static final double THUMB = 24;
    private static final double TRAVEL = 20;

    private boolean selected;
    private Consumer<Boolean> onChange;
    private final TranslateTransition slide;
    private final Region thumb = new Region();

    /// Creates a switch in the given initial state.
    public MSwitch(boolean initial) {
        getStyleClass().add("m-switch");
        setMinSize(52, 32);
        setPrefSize(52, 32);
        setMaxSize(52, 32);
        setCursor(Cursor.HAND);
        setPadding(new Insets(4));
        setAlignment(Pos.CENTER_LEFT);

        thumb.getStyleClass().add("m-switch-thumb");
        thumb.setMinSize(THUMB, THUMB);
        thumb.setPrefSize(THUMB, THUMB);
        thumb.setMaxSize(THUMB, THUMB);
        thumb.setMouseTransparent(true);
        getChildren().add(thumb);

        slide = new TranslateTransition(Duration.millis(180), thumb);
        slide.setInterpolator(Interpolator.EASE_BOTH);

        Ripple.install(this, 16);
        addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                toggle();
            }
        });

        setSelected(initial, false);
    }

    /// Registers the change listener.
    public MSwitch onChange(Consumer<Boolean> consumer) {
        this.onChange = consumer;
        return this;
    }

    /// Returns the current state.
    public boolean selected() {
        return selected;
    }

    /// Sets the state programmatically.
    public void setSelected(boolean value) {
        setSelected(value, false);
    }

    /// Flips the state.
    public void toggle() {
        setSelected(!selected, true);
    }

    /// Applies the state, animating the thumb when requested.
    private void setSelected(boolean value, boolean animate) {
        selected = value;
        getStyleClass().remove("on");
        if (value) {
            getStyleClass().add("on");
        }
        double target = value ? TRAVEL : 0;
        if (animate) {
            slide.stop();
            slide.setToX(target);
            slide.play();
        } else {
            slide.stop();
            thumb.setTranslateX(target);
        }
        if (animate && onChange != null) {
            onChange.accept(value);
        }
    }
}
