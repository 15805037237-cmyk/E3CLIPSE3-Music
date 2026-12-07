package cn.blockforge.generated.fabricfabricmp4mcfab;

import cn.blockforge.generated.fabricfabricmp4mcfab.mixin.BossHealthAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class BossMusic {
    private static final String ENTITY = "boss/entity/";
    private static final String TRANSLATION = "boss/translation/";
    private static final String NAME = "boss/name/";
    static final int MAX_NAME = 160, MAX_ID = 256;
    private static final Pattern TRANSLATION_KEY = Pattern.compile("[a-zA-Z0-9_.:/-]{1," + MAX_NAME + "}");
    private static final Set<String> seen = new LinkedHashSet<>();
    private static Map<String, String> entityByTranslation;
    static final List<String> BUILT_IN = List.of(entityKey("minecraft:ender_dragon"), entityKey("minecraft:wither"));

    static List<String> active(Minecraft client) {
        var events = ((BossHealthAccessor) client.gui.getBossOverlay()).custommusic$events();
        if (events.isEmpty() || client.level == null) return List.of();
        if (entityByTranslation == null) {
            var types = new HashMap<String, String>();
            for (var type : BuiltInRegistries.ENTITY_TYPE) {
                String rule = entityKey(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
                // A shared translation key cannot reliably identify a type.
                if (rule != null) types.merge(type.getDescriptionId(), rule, (a, b) -> "");
            }
            entityByTranslation = types;
        }
        var bindings = GeneratedMod.LIBRARY.data.bossEntityBindings;
        var keys = new LinkedHashSet<String>();
        for (var event : events.values()) {
            var entity = client.level.getEntity(event.getId());
            String direct = entity instanceof LivingEntity
                    ? entityKey(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()) : null;
            var rules = rulesForBar(event.getName(), direct, bindings, entityByTranslation);
            keys.addAll(rules);
            // Prefer showing the actionable type when we recognized it; keep unknown bars selectable by title.
            if (!rules.isEmpty() && seen.size() < 256) seen.add(rules.getFirst());
        }
        keys.add(MusicScenes.BOSS);
        return List.copyOf(keys);
    }

    static List<String> rulesForBar(Component title, String direct, Map<String, String> bindings, Map<String, String> types) {
        var rules = new LinkedHashSet<String>();
        String titleRule = key(title);
        String literal = nameKey(title.getString(MAX_NAME + 1));
        String entity = direct;
        if (entity == null && literal != null) entity = bindings.get(literal);
        if (entity == null && titleRule != null && titleRule.startsWith(TRANSLATION)) {
            entity = types.get(titleRule.substring(TRANSLATION.length()));
        }
        if (entity != null && entity.startsWith(ENTITY)) rules.add(entity);
        if (titleRule != null) rules.add(titleRule);
        if (literal != null) rules.add(literal);
        return List.copyOf(rules);
    }

    static List<String> options(MusicLibrary library) {
        var keys = new LinkedHashSet<>(BUILT_IN);
        keys.addAll(library.data.bossEntityBindings.values());
        library.data.worldPlaylists.keySet().stream().filter(BossMusic::valid).forEach(keys::add);
        keys.addAll(seen);
        return List.copyOf(keys);
    }

    static String entityKey(String input) {
        String value = input.strip();
        if (value.length() > MAX_ID || value.indexOf(':') <= 0) return null;
        Identifier id = Identifier.tryParse(value);
        return id != null && !id.getPath().isEmpty() && id.toString().equals(value) ? ENTITY + value : null;
    }

    static String key(Component title) {
        if (title.getContents() instanceof TranslatableContents translation && translation.getArgs().length == 0
                && title.getSiblings().isEmpty() && TRANSLATION_KEY.matcher(translation.getKey()).matches()) {
            return TRANSLATION + translation.getKey();
        }
        return nameKey(title.getString(MAX_NAME + 1));
    }

    static String nameKey(String title) {
        String name = title.strip();
        if (name.isEmpty() || name.length() > MAX_NAME || name.codePoints().anyMatch(Character::isISOControl)) return null;
        return NAME + name;
    }

    static boolean validBinding(String nameRule, String entityRule) {
        return nameRule != null && nameRule.startsWith(NAME) && valid(nameRule)
                && entityRule != null && entityRule.startsWith(ENTITY) && valid(entityRule);
    }

    static boolean valid(String rule) {
        if (rule == null) return false;
        if (rule.startsWith(ENTITY)) return rule.equals(entityKey(rule.substring(ENTITY.length())));
        if (rule.startsWith(TRANSLATION)) return TRANSLATION_KEY.matcher(rule.substring(TRANSLATION.length())).matches();
        return rule.startsWith(NAME) && rule.equals(nameKey(rule.substring(NAME.length())));
    }

    static Component label(String rule) {
        if (MusicScenes.BOSS.equals(rule)) return MusicScreen.msg("rules.boss_default");
        if (rule.startsWith(ENTITY)) {
            String id = rule.substring(ENTITY.length());
            return BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(id))
                    .map(type -> MusicScreen.msg("rules.boss_entity_label", type.getDescription(), id))
                    .orElseGet(() -> Component.literal(id));
        }
        if (rule.startsWith(TRANSLATION)) return Component.translatable(rule.substring(TRANSLATION.length()));
        return Component.literal(rule.substring(NAME.length()));
    }
}
