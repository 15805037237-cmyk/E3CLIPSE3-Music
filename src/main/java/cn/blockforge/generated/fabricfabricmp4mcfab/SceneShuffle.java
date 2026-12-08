package cn.blockforge.generated.fabricfabricmp4mcfab;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/** A scene keeps its progress even when another scene temporarily takes over. */
final class SceneShuffle {
    private final Set<String> heard = new HashSet<>();
    private String last;

    String next(List<String> choices, String current, RandomGenerator random) {
        if (choices.size() == 1) return choices.getFirst();
        heard.retainAll(choices);
        String avoid = current != null && choices.contains(current) ? current : last;
        var remaining = choices.stream().filter(id -> !heard.contains(id) && !id.equals(avoid)).toList();
        if (remaining.isEmpty()) {
            heard.clear();
            remaining = choices.stream().filter(id -> !id.equals(avoid)).toList();
        }
        return remaining.get(random.nextInt(remaining.size()));
    }

    void played(String id) {
        heard.add(id);
        last = id;
    }

}
