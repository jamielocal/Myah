package dev.myah.ui.clickgui;

public enum ClickGuiCategory {
    ALL("All", "Every module in one list"),
    OVERVIEW("Overview", "Session and provider status"),
    GAME("Game", "BedWars overlays, alerts, and observations"),
    INTEGRATIONS("Integrations", "Statistics, flags, and connected providers"),
    CLIENT("Client", "Appearance and developer tools"),
    SETTINGS("Settings", "Input and supporting screens");

    private final String title;
    private final String description;

    ClickGuiCategory(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public String title() { return title; }
    public String description() { return description; }

    /** True when {@code module} belongs in this category's list. */
    public boolean accepts(ClickGuiCategory moduleCategory) {
        return this == ALL ? moduleCategory != SETTINGS && moduleCategory != OVERVIEW : this == moduleCategory;
    }

    public static ClickGuiCategory from(String value) {
        if (value != null) {
            for (ClickGuiCategory category : values()) {
                if (category.name().equalsIgnoreCase(value) || category.title.equalsIgnoreCase(value)) return category;
            }
        }
        return ALL;
    }
}
