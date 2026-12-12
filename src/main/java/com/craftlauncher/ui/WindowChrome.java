package com.craftlauncher.ui;

import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Screen;
import javafx.stage.Stage;

/// Handles the custom window frame: minimize, maximize, close, drag and resize.
///
/// The stage is undecorated, so all window interactions that a native title bar
/// would provide are implemented here. Resizing is driven by scene-level mouse
/// filters near the window edges instead of native hit testing.
public final class WindowChrome {
    private static final double EDGE = 6;

    private final Stage stage;
    private final HBox controls;
    private final MButton maximizeButton;

    private boolean maximized;
    private double restoreX;
    private double restoreY;
    private double restoreWidth;
    private double restoreHeight;

    private int resizeEdges;
    private boolean resizing;
    private double startX;
    private double startY;
    private double startWidth;
    private double startHeight;
    private double pressScreenX;
    private double pressScreenY;

    private double dragOffsetX;
    private double dragOffsetY;
    private boolean dragging;

    /// Creates chrome for an undecorated stage and builds the window buttons.
    public WindowChrome(Stage stage) {
        this.stage = stage;

        MButton minimize = MButton.icon("remove", MButton.Variant.TEXT).styleClass("window-btn");
        minimize.setMinSize(44, 36);
        minimize.setPrefSize(44, 36);
        minimize.onAction(() -> stage.setIconified(true));

        maximizeButton = MButton.icon("crop_square", MButton.Variant.TEXT).styleClass("window-btn");
        maximizeButton.setMinSize(44, 36);
        maximizeButton.setPrefSize(44, 36);
        maximizeButton.onAction(this::toggleMaximize);

        MButton close = MButton.icon("close", MButton.Variant.TEXT).styleClass("window-btn", "close");
        close.setMinSize(44, 36);
        close.setPrefSize(44, 36);
        close.onAction(() -> stage.close());

        controls = new HBox(2, minimize, maximizeButton, close);
        controls.getStyleClass().add("window-controls");
        controls.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        HBox.setMargin(controls, new Insets(0, 0, 0, 8));
    }

    /// Returns the top-right window button group.
    public HBox controls() {
        return controls;
    }

    /// Makes a node draggable to move the window.
    ///
    /// Buttons inside the handle consume their own press events, so they keep
    /// working while the surrounding empty area drags the window.
    public void attachDrag(Node handle) {
        handle.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (maximized) {
                restoreForDrag(event.getScreenX(), event.getScreenY());
            }
            dragging = true;
            dragOffsetX = event.getScreenX() - stage.getX();
            dragOffsetY = event.getScreenY() - stage.getY();
        });
        handle.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (!dragging) {
                return;
            }
            stage.setX(event.getScreenX() - dragOffsetX);
            stage.setY(event.getScreenY() - dragOffsetY);
        });
        handle.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> dragging = false);
        handle.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                toggleMaximize();
            }
        });
    }

    /// Installs the scene-level resize filters.
    public void installResize(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, event -> {
            if (resizing || maximized) {
                return;
            }
            updateResizeCursor(scene, edgeAt(scene, event.getSceneX(), event.getSceneY()));
        });
        scene.addEventFilter(MouseEvent.MOUSE_EXITED, event -> {
            if (!resizing) {
                scene.setCursor(Cursor.DEFAULT);
            }
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() != MouseButton.PRIMARY || maximized) {
                return;
            }
            int edges = edgeAt(scene, event.getSceneX(), event.getSceneY());
            if (edges == 0) {
                return;
            }
            resizing = true;
            resizeEdges = edges;
            startX = stage.getX();
            startY = stage.getY();
            startWidth = stage.getWidth();
            startHeight = stage.getHeight();
            pressScreenX = event.getScreenX();
            pressScreenY = event.getScreenY();
            event.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (!resizing) {
                return;
            }
            double dx = event.getScreenX() - pressScreenX;
            double dy = event.getScreenY() - pressScreenY;
            double newX = startX;
            double newY = startY;
            double newWidth = startWidth;
            double newHeight = startHeight;

            if ((resizeEdges & 8) != 0) {
                newX = startX + dx;
                newWidth = startWidth - dx;
            } else if ((resizeEdges & 2) != 0) {
                newWidth = startWidth + dx;
            }
            if ((resizeEdges & 1) != 0) {
                newY = startY + dy;
                newHeight = startHeight - dy;
            } else if ((resizeEdges & 4) != 0) {
                newHeight = startHeight + dy;
            }

            double minWidth = Math.max(stage.getMinWidth(), 720);
            double minHeight = Math.max(stage.getMinHeight(), 480);
            if (newWidth < minWidth) {
                if ((resizeEdges & 8) != 0) {
                    newX = startX + startWidth - minWidth;
                }
                newWidth = minWidth;
            }
            if (newHeight < minHeight) {
                if ((resizeEdges & 1) != 0) {
                    newY = startY + startHeight - minHeight;
                }
                newHeight = minHeight;
            }

            stage.setX(newX);
            stage.setY(newY);
            stage.setWidth(newWidth);
            stage.setHeight(newHeight);
            event.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (resizing) {
                resizing = false;
                resizeEdges = 0;
                event.consume();
            }
        });
    }

    /// Toggles between the maximized bounds and the previous floating bounds.
    public void toggleMaximize() {
        if (!maximized) {
            restoreX = stage.getX();
            restoreY = stage.getY();
            restoreWidth = stage.getWidth();
            restoreHeight = stage.getHeight();

            Rectangle2D visual = visualBounds();
            stage.setX(visual.getMinX());
            stage.setY(visual.getMinY());
            stage.setWidth(visual.getWidth());
            stage.setHeight(visual.getHeight());
            maximized = true;
        } else {
            stage.setX(restoreX);
            stage.setY(restoreY);
            stage.setWidth(restoreWidth);
            stage.setHeight(restoreHeight);
            maximized = false;
        }
    }

    /// Returns whether the window is currently maximized.
    public boolean isMaximized() {
        return maximized;
    }

    /// Computes the visual bounds of the screen containing the stage.
    private Rectangle2D visualBounds() {
        for (Screen screen : Screen.getScreensForRectangle(stage.getX(), stage.getY(), 1, 1)) {
            return screen.getVisualBounds();
        }
        return Screen.getPrimary().getVisualBounds();
    }

    /// When dragging a maximized window, restore its size under the pointer.
    private void restoreForDrag(double screenX, double screenY) {
        double width = restoreWidth > 0 ? restoreWidth : 1180;
        double height = restoreHeight > 0 ? restoreHeight : 760;
        stage.setWidth(width);
        stage.setHeight(height);
        stage.setX(screenX - width / 2);
        stage.setY(screenY - 24);
        maximized = false;
    }

    /// Returns a bit mask of the window edges under a scene coordinate.
    private int edgeAt(Scene scene, double x, double y) {
        int edges = 0;
        if (x <= EDGE) {
            edges |= 8;
        } else if (x >= scene.getWidth() - EDGE) {
            edges |= 2;
        }
        if (y <= EDGE) {
            edges |= 1;
        } else if (y >= scene.getHeight() - EDGE) {
            edges |= 4;
        }
        return edges;
    }

    /// Applies the correct resize cursor for an edge mask.
    private void updateResizeCursor(Scene scene, int edges) {
        Cursor cursor = switch (edges) {
            case 1 -> Cursor.N_RESIZE;
            case 2 -> Cursor.E_RESIZE;
            case 4 -> Cursor.S_RESIZE;
            case 8 -> Cursor.W_RESIZE;
            case 9 -> Cursor.NW_RESIZE;
            case 5 -> Cursor.NE_RESIZE;
            case 10 -> Cursor.SW_RESIZE;
            case 6 -> Cursor.SE_RESIZE;
            default -> Cursor.DEFAULT;
        };
        scene.setCursor(cursor);
    }
}
