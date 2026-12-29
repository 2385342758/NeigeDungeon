package pers.neige.dungeon.runtime.challenge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import pers.neige.dungeon.config.Template;
import pers.neige.dungeon.runtime.encounter.EncounterPlan;

/** 从提议到结算始终携带同一份已验证的开本参数。 */
public record Launch(@NonNull String template, @NonNull String map, @NonNull Map<String, Object> parameters) {
    public record Parameter(@NonNull String type, @NonNull List<String> choices, int min, int max, @Nullable Object fallback) {
        private @NonNull Object parse(@NonNull String key, @NonNull String value) {
            if (type.equals("integer")) {
                if (value.matches("-?[0-9]{1,10}")) {
                    long number = Long.parseLong(value);
                    if (min <= number && number <= max) return (int) number;
                }
                throw new IllegalArgumentException(key + " 需要 " + min + " 至 " + max + " 的整数");
            }
            if (!choices.contains(value)) throw new IllegalArgumentException(key + " 仅接受 " + choices);
            return type.equals("boolean") ? Boolean.valueOf(value) : value;
        }
    }

    public static @NonNull Parameter parameter(@NonNull ConfigurationSection node, @NonNull Template base,
                                         @NonNull Function<String, Template> lookup) {
        val type = EncounterPlan.text(node, "type");
        val def = node.get("default");
        val map = node.getName().equals("map");
        if (map && !type.equals("enum")) throw new IllegalArgumentException("map 必须是地图枚举");
        switch (type) {
            case "integer" -> {
                EncounterPlan.keys(node, "type", "default", "min", "max");
                if (!node.isInt("min") || !node.isInt("max") || node.getInt("min") > node.getInt("max"))
                    throw new IllegalArgumentException("需要有序整数 min 和 max");
                int min = node.getInt("min"), max = node.getInt("max");
                if (def != null && (!(def instanceof Integer n) || n < min || n > max))
                    throw new IllegalArgumentException("default 需要范围内的整数");
                return new Parameter(type, List.of(), min, max, def);
            }
            case "boolean" -> {
                EncounterPlan.keys(node, "type", "default");
                if (def != null && !(def instanceof Boolean)) throw new IllegalArgumentException("default 需要布尔值");
                return new Parameter(type, List.of("true", "false"), 0, 0, def);
            }
            case "enum" -> {
                EncounterPlan.keys(node, "type", "default", "values");
                val choices = new ArrayList<String>();
                for (val item : node.getList("values", List.of())) {
                    if (!(item instanceof String id) || !EncounterPlan.id(id) || choices.contains(id))
                        throw new IllegalArgumentException("values 需要不重复的合法 ID");
                    if (map) {
                        val candidate = lookup.apply(id);
                        if (candidate == null || !base.area().equals(candidate.area())
                                || !base.ticking().getCore().equals(candidate.ticking().getCore())
                                || !base.ticking().getSelection().equals(candidate.ticking().getSelection()))
                            throw new IllegalArgumentException("values 地图不存在或范围与走刻区不匹配 " + id);
                    }
                    choices.add(id);
                }
                if (choices.isEmpty() || def != null && !choices.contains(def))
                    throw new IllegalArgumentException("values 不能为空，default 必须在其中");
                return new Parameter(type, List.copyOf(choices), 0, 0, def);
            }
            default -> throw new IllegalArgumentException("type 需要 enum、boolean 或 integer");
        }
    }

    public static @NonNull Launch parse(@NonNull String template, @NonNull ChallengeRules rule, String @NonNull [] args) {
        Map<String, Parameter> schema = rule.encounter() == null ? Map.of() : rule.encounter().parameters;
        val values = new LinkedHashMap<String, Object>();
        for (val arg : args) {
            int split = arg.indexOf('=');
            if (split < 1) throw new IllegalArgumentException("请使用 参数名=值");
            val key = arg.substring(0, split);
            val parameter = schema.get(key);
            if (parameter == null || values.containsKey(key)) throw new IllegalArgumentException("参数未知或重复，可用参数 " + schema.keySet());
            values.put(key, parameter.parse(key, arg.substring(split + 1)));
        }
        schema.forEach((key, parameter) -> {
            if (!values.containsKey(key) && parameter.fallback == null) throw new IllegalArgumentException("缺少参数 " + key);
            values.putIfAbsent(key, parameter.fallback);
        });
        return new Launch(template, (String) values.getOrDefault("map", rule.map()), Map.copyOf(values));
    }

    public @NonNull Map<String, Object> bindings() {
        val data = new HashMap<String, Object>();
        data.put("templateId", template);
        data.put("mapId", map);
        data.put("startParams", parameters);
        return data;
    }
}
