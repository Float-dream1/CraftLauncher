package com.craftlauncher.screen;

import com.craftlauncher.core.ScreenId;
import com.craftlauncher.model.Account;
import com.craftlauncher.overlay.AccountDialog;
import com.craftlauncher.ui.MButton;
import com.craftlauncher.ui.Ui;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/// Account list with switching and the add-account dialog.
public final class AccountsScreen extends Screen {

    /// Creates the account screen.
    public AccountsScreen(com.craftlauncher.App app) {
        super(app);
    }

    @Override
    public ScreenId id() {
        return ScreenId.ACCOUNTS;
    }

    @Override
    public Node build() {
        VBox content = page();

        MButton add = MButton.filled("添加账户", "person_add").onAction(() ->
                app.showModal(AccountDialog.create(app, app::closeModal), true));

        HBox header = new HBox(12, Ui.hSpacer(), add);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox list = new VBox(10);
        list.getStyleClass().add("account-list");
        for (Account account : app.state().accounts) {
            list.getChildren().add(accountRow(account));
        }

        Label hint = new Label("账户仅保存在本地，本模板使用模拟数据，不会进行任何联网验证。");
        hint.getStyleClass().add("caption");

        content.getChildren().addAll(header, list, hint);
        return Ui.page(content);
    }

    /// One account card.
    private Node accountRow(Account account) {
        boolean active = account == app.state().activeAccount.get();

        var avatar = accentTile(account.initial(), account.accent(), 50, "account-avatar");
        Label name = new Label(account.name());
        name.getStyleClass().add("row-title");
        Label meta = new Label(account.type().label() + " · 上次使用 " + account.lastUsed());
        meta.getStyleClass().add("caption");
        VBox text = new VBox(3, name, meta);

        HBox row = new HBox(14, avatar, text, Ui.hSpacer());
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(14, 18, 14, 18));

        if (active) {
            row.getChildren().add(Ui.chip("当前账户", "primary-chip"));
        } else {
            row.getChildren().add(MButton.text("切换", null).onAction(() -> {
                app.state().activeAccount.set(account);
                app.refreshAll();
                app.toast("已切换到 " + account.name());
            }));
        }

        MButton more = MButton.icon("more_vert", MButton.Variant.TEXT)
                .styleClass("row-more")
                .onAction(() -> showOptions(account));
        more.setMinSize(38, 38);
        row.getChildren().add(more);

        VBox card = new VBox(row);
        card.getStyleClass().addAll("card", "account-card-row");
        if (active) {
            card.getStyleClass().add("active");
        }
        return card;
    }

    /// Shows the account action sheet.
    private void showOptions(Account account) {
        Label title = new Label(account.name());
        title.getStyleClass().add("modal-title");
        Label subtitle = new Label(account.type().label());
        subtitle.getStyleClass().add("caption");

        VBox card = new VBox(10, new VBox(4, title, subtitle));
        card.getStyleClass().addAll("modal-card", "action-sheet");
        card.setPadding(new Insets(22));
        card.setMinWidth(340);

        boolean active = account == app.state().activeAccount.get();
        if (!active) {
            MButton use = MButton.tonal("设为当前账户", "check").onAction(() -> {
                app.closeModal();
                app.state().activeAccount.set(account);
                app.refreshAll();
                app.toast("已切换到 " + account.name());
            });
            use.setMaxWidth(Double.MAX_VALUE);
            use.setAlignment(Pos.CENTER_LEFT);
            card.getChildren().add(use);
        }

        MButton remove = MButton.text("删除账户", "delete")
                .styleClass("danger-text")
                .onAction(() -> {
                    app.closeModal();
                    if (app.state().accounts.size() <= 1) {
                        app.toast("至少保留一个账户");
                        return;
                    }
                    app.state().accounts.remove(account);
                    if (app.state().activeAccount.get() == account) {
                        app.state().activeAccount.set(app.state().accounts.get(0));
                    }
                    app.refreshAll();
                    app.toast("已删除账户 " + account.name());
                });
        remove.setMaxWidth(Double.MAX_VALUE);
        remove.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(remove);

        app.showModal(card, true);
    }
}
