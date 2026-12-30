package dev.frostkeys.ime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

enum ToolbarItem {
    SETTINGS(R.string.keyboard_settings),
    CLIPBOARD(R.string.clipboard),
    MIC(R.string.voice_input),
    SMILE(R.string.emoji),
    LEFT(R.string.move_cursor_left),
    RIGHT(R.string.move_cursor_right),
    DOWN(R.string.hide_keyboard);

    static final String ORDER = "keys_toolbar_order";
    final int label;
    final String preference;

    ToolbarItem(int label) {
        this.label = label;
        preference = "keys_toolbar_" + name();
    }

    static List<ToolbarItem> order(String saved) {
        List<ToolbarItem> items = new ArrayList<>();
        if (!saved.isEmpty()) {
            for (String id : saved.split(",")) {
                try {
                    ToolbarItem item = valueOf(id);
                    if (!items.contains(item)) items.add(item);
                } catch (IllegalArgumentException ignored) {
                    // Ignore controls removed in a later version.
                }
            }
        }
        for (ToolbarItem item : values()) if (!items.contains(item)) items.add(item);
        return items;
    }

    static String move(List<ToolbarItem> items, int from, int to) {
        Collections.swap(items, from, to);
        StringBuilder saved = new StringBuilder();
        for (ToolbarItem item : items) {
            if (saved.length() > 0) saved.append(',');
            saved.append(item.name());
        }
        return saved.toString();
    }

    boolean available(boolean clipboardAllowed, boolean textAllowed, boolean inPanel) {
        return switch (this) {
            case CLIPBOARD -> clipboardAllowed;
            case MIC, SMILE -> textAllowed;
            case LEFT, RIGHT -> !inPanel;
            default -> true;
        };
    }
}
