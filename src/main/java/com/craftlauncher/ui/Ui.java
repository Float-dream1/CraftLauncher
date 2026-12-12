package com.craftlauncher.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Affine;

/// Small factory helpers that keep the screen code readable.
public final class Ui {
    /// Size of the Material Symbols canvas the icon paths were designed for.
    private static final double ICON_VIEWBOX = 960;

    private Ui() {
    }

    /// Creates a Material Symbols icon.
    ///
    /// The SVG geometry uses a `960 × 960` view box with the origin shifted to
    /// `y = -960`; a scale plus translate maps it onto a `size × size` box. The
    /// icon lives inside an unmanaged-size [Pane] so layout code is not confused
    /// by the untransformed geometry bounds.
    ///
    /// @param name the Material Symbols name, e.g. `home`
    /// @param size the edge length of the icon box in pixels
    /// @return a mouse-transparent icon node with the `icon` style class
    public static Pane icon(String name, double size) {
        String path = Icons.ALL.get(name);
        if (path == null) {
            throw new IllegalArgumentException("Unknown icon: " + name);
        }
        SVGPath svg = new SVGPath();
        svg.setContent(path);
        svg.getStyleClass().add("icon");
        double scale = size / ICON_VIEWBOX;
        // Map the -960..0 glyph range onto 0..size, i.e. p' = scale * p + (0, size).
        svg.getTransforms().add(new Affine(scale, 0, 0, 0, scale, size));

        Pane box = new Pane(svg);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        box.setPickOnBounds(false);
        return box;
    }

    /// Creates a label with a custom style class.
    public static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    /// Creates a label with several style classes.
    public static Label label(String text, String... styleClasses) {
        Label label = new Label(text);
        label.getStyleClass().addAll(styleClasses);
        return label;
    }

    /// An `HBox` with a fixed spacing.
    public static HBox hbox(double spacing, Node... children) {
        HBox box = new HBox(spacing, children);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /// A `VBox` with a fixed spacing.
    public static VBox vbox(double spacing, Node... children) {
        VBox box = new VBox(spacing, children);
        box.setAlignment(Pos.TOP_LEFT);
        return box;
    }

    /// A flexible spacer for `HBox` layouts.
    public static Region hSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /// A flexible spacer for `VBox` layouts.
    public static Region vSpacer() {
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /// A generated circular avatar with the first letter of a name.
    ///
    /// @param initial the letter to draw
    /// @param accent one of `a`–`e`, selecting the palette defined in CSS
    /// @param size edge length of the circle
    public static StackPane avatar(String initial, String accent, double size) {
        StackPane avatar = new StackPane();
        avatar.getStyleClass().addAll("avatar", "accent-" + accent);
        avatar.setMinSize(size, size);
        avatar.setPrefSize(size, size);
        avatar.setMaxSize(size, size);
        Label letter = new Label(initial);
        letter.getStyleClass().add("avatar-label");
        letter.setStyle("-fx-font-size: " + Math.round(size * 0.44) + "px;");
        avatar.getChildren().add(letter);
        return avatar;
    }

    /// A rounded pill label, typically used for metadata.
    public static Label chip(String text) {
        Label chip = new Label(text);
        chip.getStyleClass().add("chip");
        return chip;
    }

    /// A rounded pill label with extra style classes.
    public static Label chip(String text, String... extraClasses) {
        Label chip = new Label(text);
        chip.getStyleClass().add("chip");
        chip.getStyleClass().addAll(extraClasses);
        return chip;
    }

    /// A one pixel horizontal divider.
    public static Region divider() {
        Region divider = new Region();
        divider.getStyleClass().add("divider");
        divider.setMinHeight(1);
        divider.setPrefHeight(1);
        divider.setMaxWidth(Double.MAX_VALUE);
        return divider;
    }

    /// Wraps page content in a transparent, horizontally fitted scroll pane.
    public static ScrollPane page(Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPannable(true);
        scroll.getStyleClass().add("page-scroll");
        scroll.setFocusTraversable(false);
        return scroll;
    }

    /// Applies padding to a region and returns it.
    public static <T extends Region> T padded(T region, double top, double right, double bottom, double left) {
        region.setPadding(new Insets(top, right, bottom, left));
        return region;
    }
}
