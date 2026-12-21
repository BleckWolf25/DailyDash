/**
 * @file MarkdownRenderer.java
 *
 * @version 1.1.0
 * @author BleckWolf25
 * @license MIT
 *
 * @summary Lightweight JavaFX Markdown Renderer.
 *
 * @description
 * Converts standard Markdown syntax (headers, bold, italic, code, links, bullets and
 * checklists) into beautifully styled JavaFX nodes.
 *
 * @since 08/07/2026
 * @updated 21/12/2026
 */
// ---------- PACKAGE
package com.dailydash.util;

// ---------- IMPORTS
import java.awt.Desktop;
import java.net.URI;
import javafx.geometry.Insets;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

// ---------- CLASS: MarkdownRenderer
public class MarkdownRenderer {

    public static VBox render(String markdown) {
        VBox container = new VBox(8);
        container.setPadding(new Insets(4, 0, 4, 0));

        if (markdown == null || markdown.trim().isEmpty()) {
            Label emptyLabel = new Label("No description provided.");
            emptyLabel.getStyleClass().add("md-empty-text");
            container.getChildren().add(emptyLabel);
            return container;
        }

        String[] lines = markdown.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            if (trimmed.startsWith("### ")) {
                container.getChildren().add(buildHeading(trimmed.substring(4), "md-h3"));
            } else if (trimmed.startsWith("## ")) {
                container.getChildren().add(buildHeading(trimmed.substring(3), "md-h2"));
            } else if (trimmed.startsWith("# ")) {
                container.getChildren().add(buildHeading(trimmed.substring(2), "md-h1"));
            } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                container.getChildren().add(buildBullet(trimmed.substring(2)));
            } else {
                container.getChildren().add(renderInlineMarkdown(line));
            }
        }

        return container;
    }

    private static Label buildHeading(String text, String styleClass) {
        Label heading = new Label(stripInlineMarkers(text));
        heading.getStyleClass().add(styleClass);
        heading.setWrapText(true);
        return heading;
    }

    private static HBox buildBullet(String content) {
        HBox bulletRow = new HBox(6);
        String marker = "•";
        String body = content;

        // Task list items: "- [ ] todo" and "- [x] done".
        if (content.startsWith("[ ] ")) {
            marker = "☐";
            body = content.substring(4);
        } else if (content.startsWith("[x] ") || content.startsWith("[X] ")) {
            marker = "☑";
            body = content.substring(4);
        }

        Label bullet = new Label(marker);
        bullet.getStyleClass().add("md-bullet");
        TextFlow textFlow = renderInlineMarkdown(body);
        bulletRow.getChildren().addAll(bullet, textFlow);
        return bulletRow;
    }

    /** Removes inline markers so heading labels stay readable even when authors mix syntax. */
    private static String stripInlineMarkers(String text) {
        return text.replace("**", "").replace("`", "").replaceAll("(?<!\\*)\\*(?!\\*)", "");
    }

    private static TextFlow renderInlineMarkdown(String text) {
        TextFlow flow = new TextFlow();
        int idx = 0;
        int len = text.length();

        while (idx < len) {
            char c = text.charAt(idx);

            if (c == '*' && idx + 1 < len && text.charAt(idx + 1) == '*') {
                int endIdx = text.indexOf("**", idx + 2);
                if (endIdx > idx + 2) {
                    Text t = new Text(text.substring(idx + 2, endIdx));
                    t.setFont(Font.font(t.getFont().getFamily(), FontWeight.BOLD, 13));
                    t.getStyleClass().add("md-bold");
                    flow.getChildren().add(t);
                    idx = endIdx + 2;
                    continue;
                }
            }

            if (c == '*' && idx + 1 < len) {
                int endIdx = text.indexOf('*', idx + 1);
                if (endIdx > idx + 1) {
                    Text t = new Text(text.substring(idx + 1, endIdx));
                    t.setFont(Font.font(t.getFont().getFamily(), FontPosture.ITALIC, 13));
                    t.getStyleClass().add("md-italic");
                    flow.getChildren().add(t);
                    idx = endIdx + 1;
                    continue;
                }
            }

            if (c == '`' && idx + 1 < len) {
                int endIdx = text.indexOf('`', idx + 1);
                if (endIdx > idx + 1) {
                    Label codeLabel = new Label(text.substring(idx + 1, endIdx));
                    codeLabel.getStyleClass().add("md-inline-code");
                    flow.getChildren().add(codeLabel);
                    idx = endIdx + 1;
                    continue;
                }
            }

            if (c == '[') {
                int closeBracket = text.indexOf("](", idx + 1);
                if (closeBracket > idx + 1) {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 2) {
                        String label = text.substring(idx + 1, closeBracket);
                        String url = text.substring(closeBracket + 2, closeParen);
                        flow.getChildren().add(buildLink(label, url));
                        idx = closeParen + 1;
                        continue;
                    }
                }
            }

            // Plain text up to the next inline marker. If the current character is an
            // unmatched marker, emit it as text so the loop always makes progress.
            int nextToken = len;
            for (int i = idx + 1; i < len; i++) {
                char ch = text.charAt(i);
                if (ch == '*' || ch == '`' || ch == '[') {
                    nextToken = i;
                    break;
                }
            }

            String normal = text.substring(idx, nextToken);
            Text t = new Text(normal);
            t.getStyleClass().add("md-text");
            flow.getChildren().add(t);
            idx = nextToken;
        }

        return flow;
    }

    private static Hyperlink buildLink(String label, String url) {
        Hyperlink link = new Hyperlink(label);
        link.getStyleClass().add("md-link");
        link.setFocusTraversable(false);
        link.setOnAction(e -> openSafeUrl(url));
        return link;
    }

    /**
     * Opens an http(s) link from rendered markdown in the system browser.
     * Other schemes are ignored.
     */
    private static void openSafeUrl(String url) {
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                return;
            }
            if (uri.getHost() == null || uri.getHost().isEmpty()) {
                return;
            }
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
            }
        } catch (Exception ignored) {
            // Links are best-effort; an invalid URL is simply not opened.
        }
    }
}
