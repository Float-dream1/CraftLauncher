package com.craftlauncher.ui;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/// A Material 3 button.
///
/// Rather than stretching [javafx.scene.control.Button] through CSS, the button
/// is a [StackPane] that owns its content, so ripple clipping, icon fills and
/// press animation stay under our control.
public final class MButton extends StackPane {

    /// Visual weight of the button.
    public enum Variant {
        /// Primary call to action: filled with the primary color.
        FILLED,
        /// Secondary call to action: filled with the primary container color.
        TONAL,
        /// Low emphasis, transparent until hovered.
        TEXT,
        /// Medium emphasis with an outline.
        OUTLINED
    }

    private Runnable action;

    private MButton(String text, String iconName, Variant variant, boolean iconOnly) {
        getStyleClass().addAll("md-button", variant.name().toLowerCase());
        if (iconOnly) {
            getStyleClass().add("icon-only");
        }
        setAlignment(Pos.CENTER);
        setCursor(Cursor.HAND);
        setPickOnBounds(true);
        setMinHeight(iconOnly ? 40 : 42);

        Ripple.install(this, 22);

        HBox content = new HBox(8);
        content.setAlignment(Pos.CENTER);
        content.setMouseTransparent(true);
        if (iconName != null) {
            content.getChildren().add(Ui.icon(iconName, iconOnly ? 20 : 19));
        }
        if (text != null) {
            Label label = new Label(text);
            label.getStyleClass().add("button-label");
            content.getChildren().add(label);
        }
        getChildren().add(content);

        addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                event.consume();
                animateScale(0.96);
            }
        });
        addEventHandler(MouseEvent.MOUSE_RELEASED, event -> animateScale(1.0));
        addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && action != null && !isDisabled()) {
                action.run();
            }
        });
    }

    /// Creates a filled button (primary action).
    public static MButton filled(String text, String iconName) {
        return new MButton(text, iconName, Variant.FILLED, false);
    }

    /// Creates a tonal button (secondary action).
    public static MButton tonal(String text, String iconName) {
        return new MButton(text, iconName, Variant.TONAL, false);
    }

    /// Creates a text button (low emphasis).
    public static MButton text(String text, String iconName) {
        return new MButton(text, iconName, Variant.TEXT, false);
    }

    /// Creates an outlined button.
    public static MButton outlined(String text, String iconName) {
        return new MButton(text, iconName, Variant.OUTLINED, false);
    }

    /// Creates a square, icon-only button.
    public static MButton icon(String iconName, Variant variant) {
        return new MButton(null, iconName, variant, true);
    }

    /// Assigns the click action and returns the button for chaining.
    public MButton onAction(Runnable runnable) {
        this.action = runnable;
        return this;
    }

    /// Makes the button visually larger, used for hero call-to-actions.
    public MButton big() {
        getStyleClass().add("big");
        setMinHeight(52);
        return this;
    }

    /// Enables or disables interaction while keeping the layout stable.
    public void setEnabled(boolean enabled) {
        setDisable(!enabled);
        setMouseTransparent(!enabled);
        setOpacity(enabled ? 1.0 : 0.4);
    }

    /// Adds style classes for variants not covered by the standard set.
    public MButton styleClass(String... styleClasses) {
        getStyleClass().addAll(styleClasses);
        return this;
    }

    /// Small press feedback.
    private void animateScale(double target) {
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(90),
                new KeyValue(scaleXProperty(), target, Interpolator.EASE_OUT),
                new KeyValue(scaleYProperty(), target, Interpolator.EASE_OUT)));
        timeline.play();
    }

    /// Wraps an arbitrary node into a clickable, ripple-enabled surface.
    public static StackPane surface(Node content, Runnable action, double radius) {
        StackPane surface = new StackPane(content);
        surface.setCursor(Cursor.HAND);
        Ripple.install(surface, radius);
        surface.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && action != null) {
                action.run();
            }
        });
        return surface;
    }
}
