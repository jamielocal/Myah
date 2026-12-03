package dev.myah.ui.clickgui;

/** Top level rail destinations. Each section owns the categories it exposes in the category card. */
public enum ClickGuiSection {
    MODULES("Modules", "Client modules"),
    SETTINGS("Settings", "Input and supporting screens");

    private final String title;
    private final String caption;

    ClickGuiSection(String title, String caption) {
        this.title = title;
        this.caption = caption;
    }

    public String title() { return title; }
    public String caption() { return caption; }

    /** Categories listed in the category card, or an empty array when the section has no sub navigation. */
    public ClickGuiCategory[] categories() {
        if (this == MODULES) {
            return new ClickGuiCategory[] {
                ClickGuiCategory.ALL, ClickGuiCategory.OVERVIEW, ClickGuiCategory.GAME,
                ClickGuiCategory.INTEGRATIONS, ClickGuiCategory.CLIENT };
        }
        return new ClickGuiCategory[0];
    }

    public ClickGuiCategory defaultCategory() {
        return this == MODULES ? ClickGuiCategory.ALL : ClickGuiCategory.SETTINGS;
    }

    public boolean contains(ClickGuiCategory category) {
        for (ClickGuiCategory candidate : categories()) {
            if (candidate == category) return true;
        }
        return category == defaultCategory();
    }

    public static ClickGuiSection from(String value) {
        if (value != null) {
            for (ClickGuiSection section : values()) {
                if (section.name().equalsIgnoreCase(value) || section.title.equalsIgnoreCase(value)) return section;
            }
        }
        return MODULES;
    }

    public static ClickGuiSection of(ClickGuiCategory category) {
        return category == ClickGuiCategory.SETTINGS ? SETTINGS : MODULES;
    }
}
