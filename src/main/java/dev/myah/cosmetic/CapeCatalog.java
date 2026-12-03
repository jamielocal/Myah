package dev.myah.cosmetic;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Bundled Java cape textures; provenance and update instructions are in docs/cosmetics.md. */
public final class CapeCatalog {
    public static final List<String> SOURCES = Collections.unmodifiableList(Arrays.asList(
        "Account", "Minecraft", "Remote Cloak", "OptiFine", "Banner", "Custom PNG", "None"));
    public static final List<String> OPTIFINE_STYLES = Collections.unmodifiableList(Arrays.asList(
        "Standard", "White", "Gray", "Black", "Red", "Green", "Blue", "Yellow", "Purple", "Cyan", "Custom", "Username"));
    public static final List<String> ALIGNMENTS = Collections.unmodifiableList(Arrays.asList("Scale", "Top", "Middle", "Bottom"));
    public static final List<Entry> MINECRAFT = Collections.unmodifiableList(Arrays.asList(
        new Entry("Migrator", "2wxa6iqb"),
        new Entry("15th Anniversary", "2bb28565a1f8"),
        new Entry("Pan", "e581437f8f4a"),
        new Entry("Vanilla", "em6c58nw"),
        new Entry("Common", "a1b8896abad6"),
        new Entry("Cherry Blossom", "359bc2fceb75"),
        new Entry("Purple Heart", "12975945337e"),
        new Entry("Follower's", "d43a97fd511c"),
        new Entry("Menace", "dffd07b1bdd2"),
        new Entry("Mojang Office", "1b6fdd51d403"),
        new Entry("Home", "d59a7d94a955"),
        new Entry("Copper", "189704a196bc"),
        new Entry("Yearn", "f6f1e3f9911b"),
        new Entry("MCC 15th Year", "4ce3d857e92c"),
        new Entry("Zombie Horse", "cc66280650c9"),
        new Entry("Founder's", "e7a6c343f131"),
        new Entry("Minecraft Experience", "4efa2b1debdc"),
        new Entry("Builder", "8ef8a12c54c1"),
        new Entry("MINECON 2013", "tld19f5c"),
        new Entry("MINECON 2016", "ypkqduk"),
        new Entry("MINECON 2015", "ryud9kxp"),
        new Entry("MINECON 2012", "b3jd3aje"),
        new Entry("MINECON 2011", "k2rl6bhs"),
        new Entry("Moonlight Trail", "4f4125314779"),
        new Entry("Crafter", "f1f1d01defca"),
        new Entry("Realms Mapmaker", "ial1l2ma"),
        new Entry("Mojang", "caot2nxb"),
        new Entry("Mojang Studios", "ymstgxk"),
        new Entry("Translator", "v5mnej5o"),
        new Entry("Mojira Moderator", "w7igxpd2"),
        new Entry("Mojang (Classic)", "c40y7lk9"),
        new Entry("Cobalt", "7y130d9s"),
        new Entry("Scrolls Champion", "ro1ndnc"),
        new Entry("Test", "130cd88f8de4"),
        new Entry("Chinese Translator", "e2tbxfbt"),
        new Entry("Turtle", "3mhxecee"),
        new Entry("Birthday", "lpg7764s"),
        new Entry("dannyBstyle", "4dky1k3"),
        new Entry("Snowman", "8sfmuktj"),
        new Entry("Document", "f88002fe21e8"),
        new Entry("Millionth Customer", "fwtabqrt"),
        new Entry("Prismarine", "l0dx7abl"),
        new Entry("cheapsh0t", "mtpmgyf4a"),
        new Entry("MrMessiah", "t3quwwdx"),
        // Small bundled samples converted from the supplied cloak pack for offline testing.
        new Entry("Sample: 100 Cloak", "sample-100cloak"),
        new Entry("Sample: Angel", "sample-angel"),
        new Entry("Sample: Viper", "sample-viper")));

    private CapeCatalog() { }

    public static Entry find(String id) {
        for (Entry entry : MINECRAFT) {
            if (entry.id.equals(id)) {
                return entry;
            }
        }
        return null;
    }

    public static final class Entry {
        public final String name;
        public final String id;

        private Entry(String name, String id) {
            this.name = name;
            this.id = id;
        }
    }
}
