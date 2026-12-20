package top.mrxiaom.pluginbase.func.gui;

import de.tr7zw.changeme.nbtapi.NBT;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.mrxiaom.pluginbase.BukkitPlugin;
import top.mrxiaom.pluginbase.api.IAction;
import top.mrxiaom.pluginbase.api.IRegistry;
import top.mrxiaom.pluginbase.data.SimpleRegistry;
import top.mrxiaom.pluginbase.material.IMaterial;
import top.mrxiaom.pluginbase.material.builtin.VanillaMaterial;
import top.mrxiaom.pluginbase.utils.*;
import top.mrxiaom.pluginbase.utils.depend.PAPI;

import java.util.*;

import static top.mrxiaom.pluginbase.actions.ActionProviders.loadActions;
import static top.mrxiaom.pluginbase.func.gui.IModifier.fit;

/**
 * 通用界面图标配置
 */
public class LoadedIcon {
    private static final IRegistry<IMaterial.Provider> materialRegistry = new SimpleRegistry<>();
    private static final List<ITagProvider> tagProviders = new ArrayList<>();
    private final boolean adventure = BukkitPlugin.getInstance().options.adventure();
    /**
     * 物品材质
     */
    public @NotNull String material;
    /**
     * 解析后的物品材质
     */
    public @NotNull IMaterial itemMaterial;
    /**
     * 物品数量
     */
    public int amount;
    /**
     * 物品显示名称
     */
    public @NotNull String display;
    /**
     * 物品 Lore
     */
    public @NotNull List<String> lore;
    /**
     * 物品是否发光，即物品是否添加一个附魔并隐藏，以产生附魔光泽
     */
    public boolean glow;
    /**
     * 物品的自定义模型标记
     */
    public @Nullable Integer customModelData;
    /**
     * 添加物品模型标记 (命名空间:键)
     */
    public @Nullable String itemModel;
    /**
     * 添加物品悬停提示样式 (命名空间:键)
     */
    public @Nullable String tooltipStyle;
    /**
     * 是否隐藏物品悬停提示
     */
    public boolean hideTooltip;
    /**
     * 物品描述是否自动换行
     */
    public boolean tooltipSplitLines;
    /**
     * 物品标记，用于隐藏属性等等
     */
    public List<ItemFlag> itemFlags;
    /**
     * 物品的额外 NBT
     */
    public @NotNull Map<String, String> nbtStrings;
    /**
     * 物品的额外 NBT
     */
    public @NotNull Map<String, String> nbtInts;
    /**
     * 左键点击物品执行的操作
     */
    public @NotNull List<IAction> leftClickCommands;
    /**
     * 右键点击物品执行的操作
     */
    public @NotNull List<IAction> rightClickCommands;
    /**
     * Shift+左键点击物品执行的操作
     */
    public @NotNull List<IAction> shiftLeftClickCommands;
    /**
     * Shift+右键点击物品执行的操作
     */
    public @NotNull List<IAction> shiftRightClickCommands;
    /**
     * 鼠标悬停，Q键点击物品执行的操作
     */
    public @NotNull List<IAction> dropCommands;
    /**
     * 物品的自定义标签，通过 ITagProvider 提供
     */
    public @Nullable Object tag;

    private final ConfigurationSection section;

    LoadedIcon(ConfigurationSection current) {
        this.section = current;
        ConfigurationSection section;

        String material, materialStr = current.getString("material");
        if (materialStr != null) {
            if (!materialStr.contains(":") && current.contains("data")) { // 兼容旧的选项
                material = materialStr + ":" + current.getInt("data");
            } else material = materialStr;
        } else material = "PAPER";
        this.material = material;
        this.itemMaterial = parseMaterial(material, VanillaMaterial.DEFAULT);

        this.amount = current.getInt("amount", 1);
        this.display = current.getString("display", "");
        this.lore = current.getStringList("lore");
        this.glow = current.getBoolean("glow");
        this.customModelData = current.contains("custom-model-data") ? current.getInt("custom-model-data") : null;
        this.itemModel = current.getString("item-model", null);
        this.tooltipStyle = current.getString("tooltip-style", null);
        this.hideTooltip = current.getBoolean("hide-tooltip", false);
        this.tooltipSplitLines = current.getBoolean("tooltip-split-lines", false);
        this.itemFlags = new ArrayList<>();
        for (String input : current.getStringList("item-flags")) {
            ItemFlag flag = Util.valueOr(ItemFlag.class, input, null);
            if (flag != null) {
                this.itemFlags.add(flag);
            }
        }
        this.nbtStrings = new HashMap<>();
        section = current.getConfigurationSection("nbt-strings");
        if (section != null) for (String key : section.getKeys(false)) {
            nbtStrings.put(key, section.getString(key, ""));
        }
        this.nbtInts = new HashMap<>();
        section = current.getConfigurationSection("nbt-ints");
        if (section != null) for (String key : section.getKeys(false)) {
            nbtInts.put(key, section.getString(key, ""));
        }
        this.leftClickCommands = loadActions(current, "left-click-commands", "left_click_commands");
        this.rightClickCommands = loadActions(current, "right-click-commands", "right_click_commands");
        this.shiftLeftClickCommands = loadActions(current, "shift-left-click-commands", "shift_left_click_commands");
        this.shiftRightClickCommands = loadActions(current, "shift-right-click-commands", "shift_right_click_commands");
        this.dropCommands = loadActions(current, "drop-commands", "drop_commands");
        Object tag = null;
        for (ITagProvider provider : tagProviders) {
            if ((tag = provider.provide(current)) != null) {
                break;
            }
        }
        this.tag = tag;
    }

    @NotNull
    public ConfigurationSection getSection() {
        return section;
    }

    /**
     * 生成一个新的物品
     * @param player 玩家，用于替换 PAPI 变量。使用 <code>null</code> 则不替换 PAPI 变量
     * @see LoadedIcon#generateIcon(ItemStack, Player, IModifier, IModifier)
     */
    @NotNull
    public ItemStack generateIcon(Player player) {
        return generateIcon(player, null, null);
    }

    /**
     * 生成一个新的物品
     * @param player 玩家，用于替换 PAPI 变量和生成物品
     * @param papi 是否替换 PAPI 变量
     * @see LoadedIcon#generateIcon(ItemStack, Player, IModifier, IModifier)
     */
    @NotNull
    public ItemStack generateIcon(Player player, boolean papi) {
        return generateIcon(player, papi, null, null);
    }

    /**
     * 生成一个新的物品
     * @param player 玩家，用于替换 PAPI 变量和生成物品
     * @param displayNameModifier 物品名称修饰器
     * @param loreModifier 物品Lore修饰器
     * @see LoadedIcon#generateIcon(ItemStack, Player, IModifier, IModifier)
     */
    @NotNull
    public ItemStack generateIcon(Player player, @Nullable IModifier<String> displayNameModifier, @Nullable IModifier<List<String>> loreModifier) {
        return generateIcon(player, true, displayNameModifier, loreModifier);
    }

    /**
     * 生成一个新的物品
     * @param player 玩家，用于替换 PAPI 变量和生成物品
     * @param papi 是否替换 PAPI 变量
     * @param displayNameModifier 物品名称修饰器
     * @param loreModifier 物品Lore修饰器
     * @see LoadedIcon#generateIcon(ItemStack, Player, IModifier, IModifier)
     */
    @NotNull
    public ItemStack generateIcon(Player player, boolean papi, @Nullable IModifier<String> displayNameModifier, @Nullable IModifier<List<String>> loreModifier) {
        if (material.equals("AIR") || amount == 0) return new ItemStack(Material.AIR);
        ItemStack item = itemMaterial.create(player, amount);
        return generateIcon(item, papi ? player : null, displayNameModifier, loreModifier);
    }

    /**
     * 基于已有物品，覆盖图标配置到该物品上。这个方法会忽略 <code>material</code> 选项。
     * @param item 原物品
     * @param player 玩家，用于替换 PAPI 变量。使用 <code>null</code> 则不替换 PAPI 变量
     * @return <code>item</code> 的引用
     * @see LoadedIcon#generateIcon(ItemStack, Player, IModifier, IModifier)
     */
    @NotNull
    public ItemStack generateIcon(@Nullable ItemStack item, @Nullable Player player) {
        return generateIcon(item, player, null, null);
    }

    /**
     * 基于已有物品，覆盖图标配置到该物品上。这个方法会忽略 <code>material</code> 选项。
     * @param item 原物品
     * @param player 玩家，用于替换 PAPI 变量。使用 <code>null</code> 则不替换 PAPI 变量
     * @param displayNameModifier 物品名称修饰器
     * @param loreModifier 物品Lore修饰器
     * @return 如果 <code>item</code> 不是 <code>null</code>，返回原物品的引用
     */
    @NotNull
    public ItemStack generateIcon(@Nullable ItemStack item, @Nullable Player player, @Nullable IModifier<String> displayNameModifier, @Nullable IModifier<List<String>> loreModifier) {
        if (item == null || amount == 0) return new ItemStack(Material.AIR);
        item.setAmount(amount);
        applyItemMeta(item, player, displayNameModifier, loreModifier);
        return item;
    }

    /**
     * 应用该图标配置中的 物品名、物品Lore、发光、自定义标记… 等元数据到指定物品
     * @param item 原物品
     * @param player 玩家，用于替换 PAPI 变量。使用 <code>null</code> 则不替换 PAPI 变量
     * @see LoadedIcon#applyItemMeta(ItemStack, Player, IModifier, IModifier)
     */
    public void applyItemMeta(@NotNull ItemStack item, @Nullable Player player) {
        applyItemMeta(item, player, null, null);
    }

    /**
     * 应用该图标配置中的 物品名、物品Lore、发光、自定义标记… 等元数据到指定物品
     * @param item 原物品
     * @param player 玩家，用于替换 PAPI 变量。使用 <code>null</code> 则不替换 PAPI 变量
     * @param displayNameModifier 物品名称修饰器
     * @param loreModifier 物品Lore修饰器
     */
    public void applyItemMeta(@NotNull ItemStack item, @Nullable Player player, @Nullable IModifier<String> displayNameModifier, @Nullable IModifier<List<String>> loreModifier) {
        if (!itemFlags.isEmpty()) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                boolean modified = false;
                for (ItemFlag flag : itemFlags) {
                    if (!meta.hasItemFlag(flag)) {
                        meta.addItemFlags(flag);
                        modified = true;
                    }
                }
                if (modified) {
                    item.setItemMeta(meta);
                }
            }
        }
        if (!display.isEmpty()) {
            String displayName;
            if (player == null) {
                displayName = fit(displayNameModifier, display);
            } else {
                displayName = PAPI.setPlaceholders(player, fit(displayNameModifier, display));
            }
            if (adventure) {
                AdventureItemStack.setItemDisplayName(item, displayName);
            } else {
                ItemStackUtil.setItemDisplayName(item, displayName);
            }
        }
        if (!lore.isEmpty()) {
            List<String> loreList;
            if (player == null) {
                loreList = fit(loreModifier, lore);
            } else {
                loreList = PAPI.setPlaceholders(player, fit(loreModifier, lore));
            }
            if (adventure) {
                AdventureItemStack.setItemLoreMiniMessage(item, loreList);
            } else {
                ItemStackUtil.setItemLore(item, loreList);
            }
        }
        if (glow) {
            ItemStackUtil.setGlow(item);
        }
        if (customModelData != null) {
            ItemStackUtil.setCustomModelData(item, customModelData);
        }
        if (itemModel != null) {
            ItemStackUtil.setItemModel(item, itemModel);
        }
        if (tooltipStyle != null) {
            ItemStackUtil.setTooltipStyle(item, tooltipStyle);
        }
        if (hideTooltip) {
            ItemStackUtil.setHideTooltip(item, true);
        }
        ItemStackUtil.setTooltipSplitLines(item, tooltipSplitLines);
        if (!nbtStrings.isEmpty() || !nbtInts.isEmpty()) {
            NBT.modify(item, nbt -> {
                for (Map.Entry<String, String> entry : nbtStrings.entrySet()) {
                    String value;
                    if (player == null) {
                        value = entry.getValue();
                    } else {
                        value = PAPI.setPlaceholders(player, entry.getValue());
                    }
                    nbt.setString(entry.getKey(), value);
                }
                for (Map.Entry<String, String> entry : nbtInts.entrySet()) {
                    String value;
                    if (player == null) {
                        value = entry.getValue();
                    } else {
                        value = PAPI.setPlaceholders(player, entry.getValue());
                    }
                    Integer i = Util.parseInt(value).orElse(null);
                    if (i == null) continue;
                    nbt.setInteger(entry.getKey(), i);
                }
            });
        }
    }

    /**
     * 获取图标点击操作
     * @param type 具体点击操作类型
     * @return 可能会返回空列表，例如不支持该点击类型，或者用户未配置
     */
    @NotNull
    public List<IAction> getClickActions(@NotNull ClickType type) {
        switch (type) {
            case LEFT:
                return leftClickCommands;
            case RIGHT:
                return rightClickCommands;
            case SHIFT_LEFT:
                return shiftLeftClickCommands;
            case SHIFT_RIGHT:
                return shiftRightClickCommands;
            case DROP:
                return dropCommands;
        }
        return new ArrayList<>();
    }

    /**
     * 处理图标点击操作
     * @param player 点击该图标的玩家
     * @param type 具体点击操作类型
     */
    public void click(@NotNull Player player, @NotNull ClickType type) {
        click(player, type, null);
    }

    /**
     * 处理图标点击操作
     * @param player 点击该图标的玩家
     * @param type 具体点击操作类型
     * @param replacements 替换变量列表
     */
    public void click(@NotNull Player player, @NotNull ClickType type, @Nullable List<Pair<String, Object>> replacements) {
        List<IAction> actions = getClickActions(type);
        if (actions.isEmpty()) return;
        ListPair<String, Object> args = new ListPair<>();
        args.add("__internal__loaded_icon", this);
        if (replacements != null) args.addAll(replacements);
        for (IAction action : actions) {
            action.run(player, args);
        }
    }

    /**
     * 加载图标配置
     * @param section 配置根部分
     */
    @NotNull
    public static LoadedIcon load(@NotNull ConfigurationSection section) {
        return load(section, null);
    }

    /**
     * 加载图标配置
     * @param section 配置
     * @param id 配置根部分的位置键，若为 <code>null</code>，则配置根部分为 <code>section</code>
     */
    @NotNull
    public static LoadedIcon load(@NotNull ConfigurationSection section, @Nullable String id) {
        ConfigurationSection current = id == null ? section : section.getConfigurationSection(id);
        if (current == null) throw new IllegalArgumentException("Can't find root section of LoadedIcon");

        return new LoadedIcon(current);
    }

    /**
     * 注册 ITagProvider 标签提供器
     */
    public static void registerTagProvider(ITagProvider provider) {
        tagProviders.add(provider);
        tagProviders.sort(Comparator.comparingInt(ITagProvider::priority));
    }

    public static IRegistry<IMaterial.Provider> material() {
        return materialRegistry;
    }

    @Nullable
    @Contract("_,!null->!null")
    public static IMaterial parseMaterial(@Nullable String input, IMaterial def) {
        if (input == null || input.isEmpty()) return def;
        for (IMaterial.Provider provider : materialRegistry.all()) {
            IMaterial material = provider.parse(input);
            if (material != null) {
                return material;
            }
        }
        return def;
    }
}
