package cn.blockforge.generated.fabricfabricmp4mcfab;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Keeps a Shift range separate from explicit Ctrl additions and exclusions. */
final class TrackSelection {
    private final Set<String> range = new HashSet<>();
    private final HashMap<String, Boolean> overrides = new HashMap<>();
    private String anchor;

    boolean contains(String id) { return overrides.getOrDefault(id, range.contains(id)); }

    void clear() {
        range.clear();
        overrides.clear();
        anchor = null;
    }

    void retain(Set<String> ids) {
        range.retainAll(ids);
        overrides.keySet().retainAll(ids);
        if (anchor != null && !ids.contains(anchor)) anchor = null;
    }

    <T> void click(List<T> order, Function<T, String> idOf, int index, boolean shift, boolean ctrl) {
        String id = idOf.apply(order.get(index));
        if (shift) {
            int start = index;
            for (int i = 0; anchor != null && i < order.size(); i++) {
                if (anchor.equals(idOf.apply(order.get(i)))) { start = i; break; }
            }
            if (anchor == null) anchor = id;
            if (!ctrl) range.clear();
            for (int i = Math.min(start, index); i <= Math.max(start, index); i++) range.add(idOf.apply(order.get(i)));
        } else if (ctrl) {
            overrides.put(id, !contains(id));
            if (anchor == null) anchor = id;
        } else {
            clear();
            anchor = id;
            range.add(id);
        }
    }
}
