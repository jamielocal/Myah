package dev.myah.api.flags;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FlagMerger {
    private FlagMerger() { }

    /** De-duplicates identical source/tag pairs while retaining every provider attribution. */
    public static List<PlayerFlag> merge(List<PlayerFlagResult> results) {
        Map<String, PlayerFlag> merged = new LinkedHashMap<String, PlayerFlag>();
        for (PlayerFlagResult result : results) {
            for (PlayerFlag flag : result.getFlags()) {
                String key = flag.getProviderId() + '\u0000' + flag.getTag();
                if (!merged.containsKey(key)) merged.put(key, flag);
            }
        }
        return new ArrayList<PlayerFlag>(merged.values());
    }
}
