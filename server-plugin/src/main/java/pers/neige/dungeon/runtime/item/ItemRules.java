package pers.neige.dungeon.runtime.item;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.manager.GuiManager;
import pers.neige.engine.utils.condition.item.ConditionContainer;
import pers.neige.engine.utils.condition.item.ConditionInstance;
import pers.neige.neigeitems.config.ConfigReader;

/** 后台编译的玩法快照。单条规则按需取值，只有投递目标共用批量索引。 */
public final class ItemRules {
    private final @NonNull Map<String, ItemMatcher> singles = new HashMap<>();
    private final @NonNull Map<String, Delivery> deliveries = new HashMap<>();
    private final @NonNull Map<String, Integer> slots = new HashMap<>();
    private final @Nullable ConditionContainer<?> index;

    public static @NonNull Map<String, ItemCondition> load(@NonNull Path root) throws IOException {
        val directory = root.resolve("item-conditions");
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw new IOException("缺少物品条件目录 item-conditions");
        val sources = new HashMap<String, Path>();
        val config = ConfigFolder.CONDITIONS.loadDirectory(directory, sources);
        val named = new HashMap<String, ItemCondition>();
        for (val id : config.getKeys(false)) {
            try {
                ItemMatcher.validateId(id);
                if (id.equals("this")) throw new IllegalArgumentException("this 保留给内联条件");
                val section = config.getConfigurationSection(id);
                if (section == null) throw new IllegalArgumentException("需要配置节");
                val raw = ItemMatcher.validate(GuiManager.rawMap(section));
                named.put(id, new ItemCondition(id, new ConditionInstance(ConfigReader.parse(raw)), raw));
            } catch (IllegalArgumentException e) {
                throw new IOException(sources.get(id) + " 中 " + id + " 无效，" + e.getMessage(), e);
            }
        }
        return Map.copyOf(named);
    }

    public ItemRules(@NonNull ConfigurationSection root, @NonNull Map<String, ItemCondition> named) {
        if (Bukkit.isPrimaryThread()) throw new IllegalStateException("请在后台编译物品规则");
        for (val path : new String[]{"policy.ticket", "policy.blocked-items"}) {
            val node = root.getConfigurationSection(path);
            if (node != null) singles.put(path, compile(node, named));
        }
        val devices = root.getConfigurationSection("interactions");
        if (devices != null) for (val id : devices.getKeys(false)) {
            val node = devices.getConfigurationSection(id);
            if (node != null && (node.contains("item-condition") || node.contains("rule"))) {
                singles.put(node.getCurrentPath(), compile(node, named));
            }
        }
        val conditions = new ArrayList<ConditionInstance>();
        val goals = root.getConfigurationSection("deliveries");
        if (goals != null) for (val id : goals.getKeys(false)) {
            val node = goals.getConfigurationSection(id);
            if (node == null) continue; // 关卡结构校验会指出非配置节的目标。
            val matcher = compile(node, named);
            for (val key : matcher.rule().names()) {
                slots.computeIfAbsent(key, name -> {
                    conditions.add(named.get(name).getConditionInstance());
                    return conditions.size() - 1;
                });
            }
            // 同名引用只占一位，this 只属于当前目标。
            int local = -1;
            if (matcher.local() != null) {
                local = conditions.size();
                conditions.add(matcher.local());
            }
            deliveries.put(id, new Delivery(matcher.rule(), local));
        }
        index = conditions.isEmpty() ? null : ConditionContainer.of(conditions);
    }

    private static @NonNull ItemMatcher compile(@NonNull ConfigurationSection node, @NonNull Map<String, ItemCondition> named) {
        try {
            return ItemMatcher.load(node, node.getCurrentPath(), named);
        } catch (IOException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    public @NonNull ItemMatcher single(@NonNull ConfigurationSection node) {
        val matcher = singles.get(node.getCurrentPath());
        if (matcher == null) throw new IllegalArgumentException(node.getCurrentPath() + " 需要 item-condition 或 rule");
        return matcher;
    }

    public @NonNull Delivery delivery(@NonNull String id) {
        val rule = deliveries.get(id);
        if (rule == null) throw new IllegalArgumentException("deliveries." + id + " 缺少物品规则");
        return rule;
    }

    public @NonNull BitSet matchDeliveries(@NonNull ItemStack stack) {
        if (index == null) throw new IllegalStateException("玩法未配置投递");
        return index.testBitSet(stack);
    }

    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    public final class Delivery {
        private final @NonNull ItemRule expression;
        private final int local;

        public boolean test(@NonNull BitSet hits) {
            return expression.test(id -> hits.get(id.equals("this") ? local : slots.get(id)));
        }
    }
}
