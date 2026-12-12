package com.craftlauncher.overlay;

import com.craftlauncher.App;
import com.craftlauncher.model.Account;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Ui;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/// The "add account" dialog: offline name plus a simulated Microsoft login.
public final class AccountDialog {
    private static final List<String> ACCENTS = List.of("a", "b", "c", "d", "e");

    private AccountDialog() {
    }

    /// Builds the dialog card.
    ///
    /// @param app the application, used for state changes and toasts
    /// @param close closes the hosting modal
    /// @return the card node
    public static Node create(App app, Runnable close) {
        Label title = new Label("添加账户");
        title.getStyleClass().add("modal-title");
        Label subtitle = new Label("模板演示账户，不会联网验证");
        subtitle.getStyleClass().add("caption");

        TextField name = new TextField();
        name.setPromptText("输入玩家名称");
        name.getStyleClass().add("text-field");
        name.setMaxWidth(Double.MAX_VALUE);

        Label offlineTitle = new Label("离线账户");
        offlineTitle.getStyleClass().add("section-title");
        Label offlineHint = new Label("仅在本机使用，适合演示与单机游戏");
        offlineHint.getStyleClass().add("caption");

        StackPane offlineCard = new StackPane(new VBox(3, offlineTitle, offlineHint));
        offlineCard.getStyleClass().addAll("select-card", "selected");
        offlineCard.setAlignment(Pos.CENTER_LEFT);
        offlineCard.setPadding(new Insets(14, 16, 14, 16));

        Label msTitle = new Label("Microsoft 账户");
        msTitle.getStyleClass().add("section-title");
        Label msHint = new Label("模拟登录流程，正式版接入 OAuth");
        msHint.getStyleClass().add("caption");
        StackPane msCard = new StackPane(new VBox(3, msTitle, msHint));
        msCard.getStyleClass().add("select-card");
        msCard.setAlignment(Pos.CENTER_LEFT);
        msCard.setPadding(new Insets(14, 16, 14, 16));

        final String[] selectedType = {"offline"};
        Runnable refreshSelection = () -> {
            offlineCard.getStyleClass().remove("selected");
            msCard.getStyleClass().remove("selected");
            if ("offline".equals(selectedType[0])) {
                offlineCard.getStyleClass().add("selected");
            } else {
                msCard.getStyleClass().add("selected");
            }
        };
        offlineCard.setCursor(Cursor.HAND);
        msCard.setCursor(Cursor.HAND);
        offlineCard.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, event -> {
            selectedType[0] = "offline";
            refreshSelection.run();
        });
        msCard.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, event -> {
            selectedType[0] = "microsoft";
            refreshSelection.run();
            name.setPromptText("Microsoft 账户名称");
        });

        Label error = new Label("");
        error.getStyleClass().add("error-text");

        MButton cancel = MButton.text("取消", null).onAction(close);
        MButton add = MButton.filled("添加", "check").onAction(() -> {
            String playerName = name.getText() == null ? "" : name.getText().trim();
            if (playerName.isEmpty()) {
                error.setText("请输入玩家名称");
                return;
            }
            Account.AccountType type = "microsoft".equals(selectedType[0])
                    ? Account.AccountType.MICROSOFT
                    : Account.AccountType.OFFLINE;
            Account account = new Account(playerName, type, "刚刚",
                    ACCENTS.get(app.state().accounts.size() % ACCENTS.size()));
            app.state().accounts.add(account);
            app.state().activeAccount.set(account);
            close.run();
            app.refreshAll();
            app.toast("已添加账户 " + playerName);
        });

        HBox footer = new HBox(10, Ui.hSpacer(), cancel, add);
        footer.setAlignment(Pos.CENTER_RIGHT);

        VBox card = new VBox(14,
                new VBox(4, title, subtitle),
                offlineCard,
                msCard,
                name,
                error,
                footer);
        card.getStyleClass().addAll("modal-card", "account-card");
        card.setPadding(new Insets(26));
        card.setMinWidth(420);
        card.setMaxWidth(440);

        return card;
    }
}
