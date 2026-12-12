package com.craftlauncher.ui;

import com.craftlauncher.App;
import com.craftlauncher.core.ScreenId;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/// The left Material 3 navigation rail.
///
/// Primary destinations are grouped at the top; settings is pushed to the
/// bottom with a flexible spacer so the rail mirrors Android's navigation bar
/// semantics.
public final class NavRail {
    private final VBox root = new VBox(6);
    private final java.util.Map<ScreenId, StackPane> items = new java.util.EnumMap<>(ScreenId.class);

    /// Builds the rail and wires navigation into the application.
    public NavRail(App app) {
        root.getStyleClass().add("nav-rail");
        root.setMinWidth(88);
        root.setPrefWidth(88);
        root.setMaxWidth(88);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new javafx.geometry.Insets(20, 10, 16, 10));

        StackPane logo = new StackPane();
        logo.getStyleClass().add("nav-logo");
        Label letter = new Label("C");
        letter.getStyleClass().add("nav-logo-letter");
        logo.getChildren().add(letter);
        logo.setMinSize(44, 44);
        logo.setPrefSize(44, 44);
        logo.setMaxSize(44, 44);

        Region gap = new Region();
        gap.setMinHeight(18);

        root.getChildren().addAll(logo, gap);

        for (ScreenId id : ScreenId.values()) {
            if (!id.inPrimaryNavigation()) {
                continue;
            }
            StackPane item = buildItem(id);
            items.put(id, item);
            root.getChildren().add(item);
        }

        Region spacer = new Region();
        VBox.setVgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        root.getChildren().add(spacer);

        StackPane settings = buildItem(ScreenId.SETTINGS);
        items.put(ScreenId.SETTINGS, settings);
        root.getChildren().add(settings);

        Label version = new Label("v0.8.1");
        version.getStyleClass().add("nav-version");
        root.getChildren().add(version);

        for (StackPane item : items.values()) {
            ScreenId id = (ScreenId) item.getUserData();
            item.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, event -> app.navigate(id));
        }
    }

    /// Returns the root node.
    public Node node() {
        return root;
    }

    /// Highlights the destination that is currently shown.
    public void select(ScreenId id) {
        for (java.util.Map.Entry<ScreenId, StackPane> entry : items.entrySet()) {
            StackPane item = entry.getValue();
            item.getStyleClass().remove("selected");
            if (entry.getKey() == id) {
                item.getStyleClass().add("selected");
            }
        }
    }

    /// Builds one destination: icon pill above a caption.
    private StackPane buildItem(ScreenId id) {
        StackPane pill = new StackPane(Ui.icon(id.icon(), 22));
        pill.getStyleClass().add("nav-pill");
        pill.setMinSize(58, 32);
        pill.setPrefSize(58, 32);
        pill.setMaxSize(58, 32);

        Label caption = new Label(id.title());
        caption.getStyleClass().add("nav-label");

        VBox content = new VBox(5, pill, caption);
        content.setAlignment(Pos.CENTER);

        StackPane item = new StackPane(content);
        item.getStyleClass().add("nav-item");
        item.setUserData(id);
        item.setPadding(new javafx.geometry.Insets(8, 4, 10, 4));
        item.setCursor(javafx.scene.Cursor.HAND);
        Ripple.install(item, 16);
        return item;
    }
}
