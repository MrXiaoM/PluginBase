package top.mrxiaom.pluginbase;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextDecoration;
import top.mrxiaom.pluginbase.api.IAdventureHandler;
import top.mrxiaom.pluginbase.api.message.ITagSerializer;
import top.mrxiaom.pluginbase.utils.adventure.DefaultAdventureHandler;
import top.mrxiaom.pluginbase.utils.adventure.SparrowMiniMessage;

import java.util.Arrays;

public class MiniMessageTestShared {
    private final IAdventureHandler handler = new DefaultAdventureHandler(null);
    private final String version;
    public MiniMessageTestShared(String version) {
        this.version = version;
    }

    public void basicFormatting() {
        test("Basic text, escape, colors and decorations", "A normal text <red><bold>Red bold text</bold></red> \\<Not a tag>");
    }

    public void colorTransitions() {
        test("Gradient, rainbow and transition", "<gradient:#ff0000:#00ff00>A gradient text</gradient> <rainbow:!>Rainbow Text</rainbow> <transition:#00ffff:#ff00ff:0.25>Transition Text</transition>");
    }

    public void interactiveEvents() {
        test("Click event, hover event and insertion", "<click:run_command:'/say hello'><hover:show_text:'<yellow>Something to show</yellow>'><insertion:inserted>Interaction text</insertion></hover></click>");
    }

    public void removingItemTagsDoesNotChangeChat() {
        String input = "<click:run_command:'/say hello'><hover:show_text:'提示'>点击这里</hover></click>";
        Component interactive = Component.text("点击这里")
                .clickEvent(ClickEvent.runCommand("/say hello"))
                .hoverEvent(Component.text("提示").decoration(TextDecoration.ITALIC, false))
                .decoration(TextDecoration.ITALIC, false);
        ITagSerializer chat = handler.miniMessage();
        if (!(chat instanceof SparrowMiniMessage)) {
            throw new AssertionError("此测试必须使用 Sparrow 解析器");
        }
        assertComponent("初始化物品解析器前的聊天消息", interactive, chat.deserialize(input));

        ITagSerializer.Builder itemBuilder = handler.builder();
        ITagSerializer beforeEdit = itemBuilder.build();
        // 与 AdventureItemStack.init 使用相同的标签编辑。
        ITagSerializer item = itemBuilder.editTags(tags -> tags.removeTags(Arrays.asList("hover", "click"))).build();

        assertComponent("初始化物品解析器后的聊天消息", interactive, chat.deserialize(input));
        assertComponent("复用构建器不影响已构建的解析器", interactive, beforeEdit.deserialize(input));
        assertComponent("新建聊天解析器", interactive, handler.builder().build().deserialize(input));
        assertComponent("物品解析器仍禁用点击和悬浮标签", Component.text(input).decoration(TextDecoration.ITALIC, false), item.deserialize(input));
    }

    private static void assertComponent(String name, Component expected, Component actual) {
        Component compacted = actual.compact();
        HoverEvent<?> hover = compacted.hoverEvent();
        if (hover != null && hover.action() == HoverEvent.Action.SHOW_TEXT) {
            compacted = compacted.hoverEvent(((Component) hover.value()).compact());
        }
        if (!expected.equals(compacted)) {
            throw new AssertionError(name + "：预期 " + expected + "，实际 " + compacted);
        }
    }

    public void componentReferences() {
        test("Translatable, keybinding, selector, scoreboard and NBT", "<lang:minecraft.item.apple> <key:key.jump> <selector:@a> <score:Player:objective> <nbt:entity:@s:Health>");
    }

    public void modernComponents() {
        test("Font, shadow, sprite and head", "<font:minecraft:default><shadow:#11223380>Font and shadow</shadow></font> <sprite:minecraft:gui/icons> <head:Mirai>");
    }

    private void test(String name, String input) {
        ITagSerializer miniMessage = handler.miniMessage();
        String output = miniMessage.serialize(miniMessage.deserialize(input));

        System.out.println("========== " + name + " ==========");
        System.out.println("Adventure: " + version);
        System.out.println("Serializer: " + miniMessage.getClass().getName());
        System.out.println("Input : " + input);
        System.out.println("Output: " + output);
    }
}
