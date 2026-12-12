package com.craftlauncher.ui;

import java.util.function.DoubleConsumer;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/// Minimal Material style slider used by settings, replacing the skinned JavaFX slider so the
/// control matches the launcher's look and can be laid out predictably.
///
/// The slider renders a rounded track, a filled active segment and a round thumb. Dragging or
/// clicking on the control updates [value] and notifies the optional change listener.
public final class MSlider extends Pane {

    /// Height of the track in pixels.
    private static final double TRACK_HEIGHT = 6;

    /// Diameter of the thumb in pixels.
    private static final double THUMB_SIZE = 20;

    /// Background track of the slider.
    private final Region track = new Region();

    /// Filled part of the track.
    private final Region active = new Region();

    /// Draggable thumb.
    private final Region thumb = new Region();

    /// Minimum selectable value.
    private final double min;

    /// Maximum selectable value.
    private final double max;

    /// Optional step used to snap values.
    private final double step;

    /// Current value.
    private final DoubleProperty value = new SimpleDoubleProperty(this, "value");

    /// Callback invoked whenever the user changes the value.
    private DoubleConsumer onChange;

    /// Creates a slider between `min` and `max` starting at `value`.
    ///
    /// @param min the smallest selectable value
    /// @param max the largest selectable value
    /// @param step the value step, or 0 for continuous values
    /// @param value the initial value
    public MSlider(double min, double max, double step, double value) {
        this.min = min;
        this.max = max;
        this.step = Math.max(0, step);
        this.value.set(clamp(value));
        getStyleClass().add("m-slider");
        setPrefSize(220, 28);
        setMinHeight(28);
        setMaxHeight(28);
        setFocusTraversable(true);
        track.getStyleClass().add("m-slider-track");
        active.getStyleClass().add("m-slider-active");
        thumb.getStyleClass().add("m-slider-thumb");
        getChildren().addAll(track, active, thumb);
        this.value.addListener((observable, oldValue, newValue) -> {
            requestLayout();
        });
        setOnMousePressed(event -> {
            requestFocus();
            setFromMouse(event.getX());
            event.consume();
        });
        setOnMouseDragged(event -> {
            setFromMouse(event.getX());
            event.consume();
        });
        setOnKeyPressed(event -> {
            double delta = step > 0 ? step : (max - min) / 20;
            if (event.getCode() == KeyCode.LEFT) {
                setValueInternal(this.value.get() - delta, true);
                event.consume();
            } else if (event.getCode() == KeyCode.RIGHT) {
                setValueInternal(this.value.get() + delta, true);
                event.consume();
            }
        });
    }

    /// Creates a slider with a continuous value range.
    ///
    /// @param min the smallest selectable value
    /// @param max the largest selectable value
    /// @param value the initial value
    public MSlider(double min, double max, double value) {
        this(min, max, 0, value);
    }

    /// Returns the current value.
    public double getValue() {
        return value.get();
    }

    /// Sets the current value without notifying the change listener.
    ///
    /// @param newValue the value to select
    public void setValue(double newValue) {
        value.set(clamp(newValue));
    }

    /// Returns the value property, useful for bindings.
    public DoubleProperty valueProperty() {
        return value;
    }

    /// Registers a listener invoked when the user changes the value.
    ///
    /// @param listener the listener to notify
    public void onChange(DoubleConsumer listener) {
        this.onChange = listener;
    }

    /// Returns the preferred width of the control.
    @Override
    protected double computePrefWidth(double height) {
        return 220;
    }

    /// Returns the preferred height of the control.
    @Override
    protected double computePrefHeight(double width) {
        return THUMB_SIZE + 8;
    }

    /// Positions the track, active segment and thumb.
    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        double travel = Math.max(0, width - THUMB_SIZE);
        double fraction = (value.get() - min) / (max - min);
        double thumbX = fraction * travel;
        double trackY = (height - TRACK_HEIGHT) / 2;
        track.resizeRelocate(0, trackY, width, TRACK_HEIGHT);
        active.resizeRelocate(0, trackY, thumbX + THUMB_SIZE / 2, TRACK_HEIGHT);
        thumb.resizeRelocate(thumbX, (height - THUMB_SIZE) / 2, THUMB_SIZE, THUMB_SIZE);
    }

    /// Converts a mouse x position into a value.
    private void setFromMouse(double x) {
        double travel = Math.max(1, getWidth() - THUMB_SIZE);
        double fraction = clamp01((x - THUMB_SIZE / 2) / travel);
        setValueInternal(min + fraction * (max - min), true);
    }

    /// Clamps and snaps a value, optionally notifying listeners.
    private void setValueInternal(double newValue, boolean notify) {
        double clamped = clamp(newValue);
        if (step > 0) {
            clamped = min + Math.round((clamped - min) / step) * step;
        }
        clamped = clamp(clamped);
        if (Double.compare(value.get(), clamped) == 0) {
            return;
        }
        value.set(clamped);
        if (notify && onChange != null) {
            onChange.accept(clamped);
        }
    }

    /// Clamps a value into the slider's range.
    private double clamp(double candidate) {
        return Math.max(min, Math.min(max, candidate));
    }

    /// Clamps a fraction into the 0..1 range.
    private static double clamp01(double candidate) {
        return Math.max(0, Math.min(1, candidate));
    }
}
