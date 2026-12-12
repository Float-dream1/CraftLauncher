package com.craftlauncher.ui;

import com.craftlauncher.App;
import com.craftlauncher.core.AppState;
import com.craftlauncher.core.ScreenId;
import com.craftlauncher.core.Theme;
import com.craftlauncher.model.Account;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

/// The custom top app bar: screen title, quick actions, avatar and window controls.
public final class TopBar {
    private final App app;
    private final AppState state;
    private final WindowChrome chrome;

    private final HBox root = new HBox(10);
    private final HBox actions = new HBox(4);
    private final Label title = new Label();
    private final StackPane avatarSlot = new StackPane();
    private final StackPane themeSlot = new StackPane();

    /// Builds the top bar for the given application shell.
    public TopBar(App app, WindowChrome chrome) {
        this.app = app;
        this.state = app.state();
        this.chrome = chrome;

        root.getStyleClass().add("top-bar");
        root.setMinHeight(64);
        root.setPrefHeight(64);
        root.setPadding(new Insets(10, 12, 10, 32));
        root.setAlignment(Pos.CENTER_LEFT);

        title.getStyleClass().add("screen-title");

        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setSpacing(4);

        avatarSlot.setAlignment(Pos.CENTER);
        avatarSlot.getStyleClass().add("avatar-button");

        actions.getChildren().addAll(themeSlot, avatarSlot);
        HBox.setMargin(avatarSlot, new Insets(0, 4, 0, 2));

        root.getChildren().addAll(title, Ui.hSpacer(), actions, chrome.controls());

        refreshThemeButton();
        refreshAvatar();
    }

    /// Returns the root node; also used as the window drag handle.
    public Node node() {
        return root;
    }

    /// Updates the screen title.
    public void setTitle(String value) {
        title.setText(value);
    }

    /// Rebuilds the avatar after the account list changes.
    public void refreshAvatar() {
        Account account = state.activeAccount.get();
        String initial = account == null ? "?" : account.initial();
        String accent = account == null ? "a" : account.accent();
        StackPane avatar = Ui.avatar(initial, accent, 34);
        StackPane surface = MButton.surface(avatar, () -> app.navigate(ScreenId.ACCOUNTS), 20);
        surface.getStyleClass().add("avatar-button");
        avatarSlot.getChildren().setAll(surface);
    }

    /// Rebuilds the theme toggle to reflect the current theme.
    public void refreshThemeButton() {
        Theme theme = state.theme.get();
        MButton button = MButton.icon(theme.icon(), MButton.Variant.TEXT);
        button.setMinSize(38, 38);
        button.setPrefSize(38, 38);
        button.styleClass("round-icon");
        button.onAction(() -> app.setTheme(theme.toggled()));
        themeSlot.getChildren().setAll(button);
    }
}
