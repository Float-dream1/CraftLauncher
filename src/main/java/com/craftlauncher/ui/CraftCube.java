package com.craftlauncher.ui;

import javafx.scene.Group;
import javafx.scene.shape.Polygon;

/// A hand-built isometric grass block used as launcher decoration.
///
/// The block is drawn from four polygons — top, two side faces and two grass
/// strips — so it scales crisply without image assets and follows the theme
/// through CSS look-ups.
public final class CraftCube {
    private CraftCube() {
    }

    /// Creates the decoration.
    ///
    /// @param width total width of the block in pixels
    /// @return a group whose layout bounds fit the block
    public static Group create(double width) {
        double w = width / 2;
        double h = w * 0.52;
        double depth = w * 0.82;
        double strip = depth * 0.3;

        Polygon top = polygon("cube-top",
                0, -h,
                w, 0,
                0, h,
                -w, 0);

        Polygon topHighlight = polygon("cube-top-highlight",
                0, -h * 0.55,
                w * 0.42, -h * 0.14,
                0, h * 0.2,
                -w * 0.42, -h * 0.14);

        Polygon leftDirt = polygon("cube-left-dirt",
                -w, 0,
                0, h,
                0, h + depth,
                -w, depth);

        Polygon leftGrass = polygon("cube-left-grass",
                -w, 0,
                0, h,
                0, h + strip,
                -w, strip);

        Polygon rightDirt = polygon("cube-right-dirt",
                0, h,
                w, 0,
                w, depth,
                0, h + depth);

        Polygon rightGrass = polygon("cube-right-grass",
                0, h,
                w, 0,
                w, strip,
                0, h + strip);

        return new Group(leftDirt, leftGrass, rightDirt, rightGrass, top, topHighlight);
    }

    /// Builds one styled polygon.
    private static Polygon polygon(String styleClass, double... points) {
        Polygon polygon = new Polygon(points);
        polygon.getStyleClass().add(styleClass);
        return polygon;
    }
}
