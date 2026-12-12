package com.craftlauncher.ui;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/// Material-style touch ripple that spreads from the pointer.
///
/// A mouse-transparent layer is inserted below the host's children and clipped
/// to a rounded rectangle so the highlight never bleeds outside a pill/card.
public final class Ripple {
    private Ripple() {
    }

    /// Installs the ripple effect on a host.
    ///
    /// @param host the surface that receives the ripple
    /// @param radius corner radius of the host, used for the clip
    public static void install(StackPane host, double radius) {
        Pane layer = new Pane();
        layer.setMouseTransparent(true);
        layer.setPickOnBounds(false);
        layer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        Rectangle clip = new Rectangle();
        clip.setArcWidth(radius * 2);
        clip.setArcHeight(radius * 2);
        clip.widthProperty().bind(layer.widthProperty());
        clip.heightProperty().bind(layer.heightProperty());
        layer.setClip(clip);

        host.getChildren().add(0, layer);
        host.addEventHandler(MouseEvent.MOUSE_PRESSED, (EventHandler<MouseEvent>) event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            Point2D point = host.sceneToLocal(event.getSceneX(), event.getSceneY());
            spread(layer, point.getX(), point.getY());
        });
    }

    /// Spawns one expanding circle at a local coordinate.
    private static void spread(Pane layer, double x, double y) {
        double width = layer.getWidth();
        double height = layer.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        double farthestX = Math.max(x, width - x);
        double farthestY = Math.max(y, height - y);
        double maxRadius = Math.hypot(farthestX, farthestY);

        Circle circle = new Circle(x, y, 0);
        circle.getStyleClass().add("ripple");
        layer.getChildren().add(circle);

        Timeline timeline = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(circle.radiusProperty(), 0)),
                new KeyFrame(Duration.millis(440),
                        new KeyValue(circle.radiusProperty(), maxRadius, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(580),
                        new KeyValue(circle.opacityProperty(), 0, Interpolator.EASE_IN)));
        timeline.setOnFinished(event -> layer.getChildren().remove(circle));
        timeline.play();
    }
}
