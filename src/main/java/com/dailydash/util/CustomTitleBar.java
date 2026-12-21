/**
 * @file CustomTitleBar.java
 *
 * @version 1.0.0
 * @author BleckWolf25
 * @license MIT
 *
 * @summary Custom window title bar with minimize, maximize and close controls.
 *
 * @description
 * Replaces the native window decoration on the main stage with a theme-aware title bar.
 * Supports dragging the window, double-click maximize and edge/corner resizing.
 *
 * @since 21/12/2026
 * @updated 21/12/2026
 */
// ---------- PACKAGE
package com.dailydash.util;

// ---------- IMPORTS
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

// ---------- CLASS: CustomTitleBar
// this-escape: the constructor configures JavaFX nodes and handlers on itself, which is
// required for a custom control; the bar is inert until it is attached to a stage
@SuppressWarnings("this-escape")
public class CustomTitleBar extends HBox {

    /** Width in pixels of the invisible resize border around an undecorated stage. */
    private static final double RESIZE_BORDER = 6;

    private final Stage stage;
    private final Button maximizeButton;
    private double dragOffsetX;
    private double dragOffsetY;
    private double normalX;
    private double normalY;
    private double normalWidth;
    private double normalHeight;

    public CustomTitleBar(Stage stage, String title) {
        this.stage = stage;

        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8);
        setPadding(new Insets(0, 0, 0, 12));
        setPrefHeight(36);
        setMinHeight(36);
        getStyleClass().add("custom-titlebar");

        ImageView icon = new ImageView();
        try {
            icon.setImage(new Image(CustomTitleBar.class.getResourceAsStream("/images/logo.png")));
        } catch (Exception ignored) {
            // Icon is decorative; the title text still identifies the window.
        }
        icon.setFitWidth(16);
        icon.setFitHeight(16);
        icon.setPreserveRatio(true);

        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("custom-titlebar-title");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button minimizeButton = new Button("—");
        minimizeButton.getStyleClass().add("titlebar-button");
        minimizeButton.setFocusTraversable(false);
        minimizeButton.setOnAction(e -> stage.setIconified(true));

        maximizeButton = new Button("□");
        maximizeButton.getStyleClass().add("titlebar-button");
        maximizeButton.setFocusTraversable(false);
        maximizeButton.setOnAction(e -> toggleMaximize());

        Button closeButton = new Button("✕");
        closeButton.getStyleClass().addAll("titlebar-button", "titlebar-close");
        closeButton.setFocusTraversable(false);
        closeButton.setOnAction(e -> stage.close());

        stage.maximizedProperty()
                .addListener(
                        (obs, wasMaximized, isMaximized) -> {
                            maximizeButton.setText(isMaximized ? "❐" : "□");
                            if (!isMaximized) {
                                applyNormalBoundsIfValid();
                            }
                        });

        getChildren().addAll(icon, titleLabel, spacer, minimizeButton, maximizeButton, closeButton);

        setOnMousePressed(
                e -> {
                    if (e.getButton() != MouseButton.PRIMARY || isButtonTarget(e.getTarget())) {
                        return;
                    }
                    if (e.getClickCount() == 2) {
                        toggleMaximize();
                        return;
                    }
                    dragOffsetX = e.getScreenX() - stage.getX();
                    dragOffsetY = e.getScreenY() - stage.getY();
                });

        setOnMouseDragged(
                e -> {
                    if (e.getButton() != MouseButton.PRIMARY || isButtonTarget(e.getTarget())) {
                        return;
                    }
                    if (stage.isMaximized()) {
                        // Drag out of maximized: restore the saved size under the cursor.
                        double cursorX = e.getScreenX();
                        double cursorY = e.getScreenY();
                        stage.setMaximized(false);
                        double width = normalWidth > 0 ? normalWidth : stage.getWidth();
                        double height = normalHeight > 0 ? normalHeight : stage.getHeight();
                        stage.setWidth(width);
                        stage.setHeight(height);
                        double ratio = (cursorX - stage.getX()) / Math.max(1, stage.getWidth());
                        ratio = Math.min(1, Math.max(0, ratio));
                        stage.setX(cursorX - width * ratio);
                        stage.setY(cursorY - RESIZE_BORDER - 14);
                        dragOffsetX = width * ratio;
                        dragOffsetY = RESIZE_BORDER + 14;
                    }
                    stage.setX(e.getScreenX() - dragOffsetX);
                    stage.setY(e.getScreenY() - dragOffsetY);
                });
    }

    private boolean isButtonTarget(Object target) {
        Node node = target instanceof Node n ? n : null;
        while (node != null && node != this) {
            if (node instanceof Button) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private void toggleMaximize() {
        if (stage.isMaximized()) {
            stage.setMaximized(false);
        } else {
            normalX = stage.getX();
            normalY = stage.getY();
            normalWidth = stage.getWidth();
            normalHeight = stage.getHeight();
            stage.setMaximized(true);
        }
    }

    private void applyNormalBoundsIfValid() {
        if (normalWidth <= 0 || normalHeight <= 0) {
            return;
        }
        stage.setX(normalX);
        stage.setY(normalY);
        stage.setWidth(normalWidth);
        stage.setHeight(normalHeight);
    }

    /**
     * Adds invisible resize handles around the edges and corners of an undecorated stage.
     *
     * <p>JavaFX undecorated windows lose the native resize frame, so this restores edge
     * dragging with the configured minimum window size as a floor.
     */
    public static void enableEdgeResize(
            Stage stage, Scene scene, double minWidth, double minHeight) {
        boolean[] active = {false};
        boolean[] edges = new boolean[4]; // left, right, top, bottom
        double[] start = new double[6]; // mouseX, mouseY, x, y, width, height

        scene.addEventFilter(
                MouseEvent.MOUSE_MOVED,
                e -> {
                    if (active[0] || stage.isMaximized()) {
                        return;
                    }
                    scene.setCursor(
                            cursorFor(
                                    e.getSceneX(),
                                    e.getSceneY(),
                                    scene.getWidth(),
                                    scene.getHeight()));
                });

        scene.addEventFilter(
                MouseEvent.MOUSE_PRESSED,
                e -> {
                    if (e.getButton() != MouseButton.PRIMARY || stage.isMaximized()) {
                        return;
                    }
                    boolean left = e.getSceneX() <= RESIZE_BORDER;
                    boolean right = e.getSceneX() >= scene.getWidth() - RESIZE_BORDER;
                    boolean top = e.getSceneY() <= RESIZE_BORDER;
                    boolean bottom = e.getSceneY() >= scene.getHeight() - RESIZE_BORDER;
                    if (!left && !right && !top && !bottom) {
                        return;
                    }
                    active[0] = true;
                    edges[0] = left;
                    edges[1] = right;
                    edges[2] = top;
                    edges[3] = bottom;
                    start[0] = e.getScreenX();
                    start[1] = e.getScreenY();
                    start[2] = stage.getX();
                    start[3] = stage.getY();
                    start[4] = stage.getWidth();
                    start[5] = stage.getHeight();
                    e.consume();
                });

        scene.addEventFilter(
                MouseEvent.MOUSE_DRAGGED,
                e -> {
                    if (!active[0]) {
                        return;
                    }
                    double dx = e.getScreenX() - start[0];
                    double dy = e.getScreenY() - start[1];

                    if (edges[0]) { // left edge
                        double newWidth = Math.max(minWidth, start[4] - dx);
                        stage.setX(start[2] + (start[4] - newWidth));
                        stage.setWidth(newWidth);
                    } else if (edges[1]) { // right edge
                        stage.setWidth(Math.max(minWidth, start[4] + dx));
                    }

                    if (edges[2]) { // top edge
                        double newHeight = Math.max(minHeight, start[5] - dy);
                        stage.setY(start[3] + (start[5] - newHeight));
                        stage.setHeight(newHeight);
                    } else if (edges[3]) { // bottom edge
                        stage.setHeight(Math.max(minHeight, start[5] + dy));
                    }
                    e.consume();
                });

        scene.addEventFilter(
                MouseEvent.MOUSE_RELEASED,
                e -> {
                    if (active[0]) {
                        active[0] = false;
                        e.consume();
                    }
                });
    }

    private static Cursor cursorFor(double x, double y, double width, double height) {
        boolean left = x <= RESIZE_BORDER;
        boolean right = x >= width - RESIZE_BORDER;
        boolean top = y <= RESIZE_BORDER;
        boolean bottom = y >= height - RESIZE_BORDER;

        if ((left && top) || (right && bottom)) {
            return Cursor.NW_RESIZE;
        }
        if ((right && top) || (left && bottom)) {
            return Cursor.NE_RESIZE;
        }
        if (left || right) {
            return Cursor.H_RESIZE;
        }
        if (top || bottom) {
            return Cursor.V_RESIZE;
        }
        return Cursor.DEFAULT;
    }
}
