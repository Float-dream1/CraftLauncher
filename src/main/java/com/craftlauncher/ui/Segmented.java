package com.craftlauncher.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

/// A Material 3 segmented button group used as an inline filter.
public final class Segmented extends HBox {
    private final List<StackPane> segments = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private Consumer<String> onChange;
    private int selectedIndex;

    /// Creates a segmented group from the given option labels.
    public Segmented(String... options) {
        getStyleClass().add("segmented");
        setSpacing(4);
        setAlignment(Pos.CENTER_LEFT);

        for (String option : options) {
            labels.add(option);
            Label label = new Label(option);
            label.getStyleClass().add("segment-label");
            StackPane segment = new StackPane(label);
            segment.getStyleClass().add("segment");
            segment.setCursor(Cursor.HAND);

            int index = segments.size();
            segment.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
                if (event.getButton() == MouseButton.PRIMARY) {
                    select(index, true);
                }
            });
            Ripple.install(segment, 18);
            segments.add(segment);
            getChildren().add(segment);
        }

        if (!segments.isEmpty()) {
            select(0, false);
        }
    }

    /// Registers the selection listener.
    public Segmented onChange(Consumer<String> consumer) {
        this.onChange = consumer;
        return this;
    }

    /// Returns the selected option label.
    public String selected() {
        return labels.get(selectedIndex);
    }

    /// Selects an option programmatically.
    public void select(String option) {
        int index = labels.indexOf(option);
        if (index >= 0) {
            select(index, false);
        }
    }

    /// Returns the style class of the container, used for compact variants.
    public Segmented compact() {
        getStyleClass().add("compact");
        return this;
    }

    /// Updates the selected index and fires the listener when requested.
    private void select(int index, boolean notify) {
        if (index < 0 || index >= segments.size()) {
            return;
        }
        selectedIndex = index;
        for (int i = 0; i < segments.size(); i++) {
            StackPane segment = segments.get(i);
            if (i == index) {
                if (!segment.getStyleClass().contains("selected")) {
                    segment.getStyleClass().add("selected");
                }
            } else {
                segment.getStyleClass().remove("selected");
            }
        }
        if (notify && onChange != null) {
            onChange.accept(labels.get(index));
        }
    }
}
