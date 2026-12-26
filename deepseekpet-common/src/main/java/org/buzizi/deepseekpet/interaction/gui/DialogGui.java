package org.buzizi.deepseekpet.interaction.gui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.action.DialogActionCallback;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.avatar.PetInstance;
import org.buzizi.deepseekpet.cognition.Message;
import org.buzizi.deepseekpet.platform.extension.PetShopBridge;
import org.buzizi.deepseekpet.platform.lang.Lang;
import org.buzizi.deepseekpet.platform.util.Text;
import org.buzizi.deepseekpet.status.Mood;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 鲸鱼娘 GUI（Paper 1.21.7+ Dialog API）。
 *
 * <p>三个页面：主界面（状态 / 显示开关 / 对话 / 互动）、对话界面（消息列表 + 文本输入 + 发送）、
 * 互动界面（喂食教程 + 传送按钮）。全部使用 Dialog 的原生布局、输入控件与动作按钮。</p>
 *
 * <p>所有文案统一通过 {@link #guiText(String, NamedTextColor)} 走 {@link Text#color(String)}，
 * 与聊天栏共用同一套 {@code &} / {@code §} 颜色码解析逻辑。</p>
 */
public final class DialogGui {

    private final DeepseekPetCore core;
    private final Lang lang;
    /** 处于「GUI 对话模式」的玩家（收到回复后自动刷新对话页面）。 */
    private final java.util.Set<java.util.UUID> guiDialog = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** 正在思考的玩家 -> 开始时间。 */
    private final Map<UUID, Long> thinkingSince = new ConcurrentHashMap<>();
    /** 思考计时任务。 */
    private final Map<UUID, Integer> thinkingTasks = new ConcurrentHashMap<>();

    public DialogGui(DeepseekPetCore core) {
        this.core = core;
        this.lang = core.lang();
    }

    public boolean isThinking(Player player) {
        return thinkingSince.containsKey(player.getUniqueId());
    }

    public long thinkingSeconds(Player player) {
        Long since = thinkingSince.get(player.getUniqueId());
        return since == null ? 0 : (System.currentTimeMillis() - since) / 1000L;
    }

    /** 进入思考状态：立即显示状态并每秒刷新一次计时。 */
    public void markThinking(Player player) {
        UUID id = player.getUniqueId();
        thinkingSince.put(id, System.currentTimeMillis());
        Integer old = thinkingTasks.remove(id);
        if (old != null) {
            Bukkit.getScheduler().cancelTask(old);
        }
        int taskId = Bukkit.getScheduler().runTaskTimer(core.plugin(), () -> {
            if (!thinkingSince.containsKey(id)) {
                return;
            }
            if (!player.isOnline()) {
                clearThinking(player);
                return;
            }
            // 安全上限：最多刷新 3 分钟，避免意外情况下反复弹出界面
            if (thinkingSeconds(player) > 180) {
                clearThinking(player);
                return;
            }
            refreshDialog(player);
        }, 20L, 20L).getTaskId();
        thinkingTasks.put(id, taskId);
    }

    /** 结束思考状态并取消计时。 */
    public void clearThinking(Player player) {
        thinkingSince.remove(player.getUniqueId());
        Integer taskId = thinkingTasks.remove(player.getUniqueId());
        if (taskId != null) {
            Bukkit.getScheduler().cancelTask(taskId);
        }
    }

    /** 重新展示对话页面（用于思考状态计时刷新）。 */
    public void refreshDialog(Player player) {
        if (player.isOnline() && isGuiDialog(player)) {
            player.showDialog(buildDialog(player));
        }
    }

    public boolean isGuiDialog(Player player) {
        return guiDialog.contains(player.getUniqueId());
    }

    public void markGuiDialog(Player player) {
        guiDialog.add(player.getUniqueId());
    }

    public void exitGuiDialog(Player player) {
        guiDialog.remove(player.getUniqueId());
    }

    /** 玩家下线时清理其 GUI 对话状态与思考计时（按 UUID）。 */
    public void exitGuiDialogById(UUID playerId) {
        guiDialog.remove(playerId);
        thinkingSince.remove(playerId);
        Integer taskId = thinkingTasks.remove(playerId);
        if (taskId != null) {
            Bukkit.getScheduler().cancelTask(taskId);
        }
    }

    // ------------------------------------------------------------ 主页面
    public void openMain(Player player) {
        player.showDialog(buildMain(player));
    }

    private Dialog buildMain(Player player) {
        PetInstance pet = core.pets().byPlayer(player.getUniqueId());
        boolean visible = pet != null && pet.isValid();

        List<DialogBody> body = new ArrayList<>();
        UUID pid = player.getUniqueId();
        int hunger = core.feeding().hunger(pid);
        int maxHunger = core.feeding().maxHunger();
        Mood mood = core.mood().mood(pid);
        int moodValue = core.mood().value(pid);

        // 状态区改为独立文本行直接展示（不再依赖图标悬停）
        body.add(DialogBody.plainMessage(
                guiText("━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)));
        body.add(DialogBody.plainMessage(guiText(
                lang.tf("gui-main-hunger", "&e饱食度：&f%s", hunger + "/" + maxHunger),
                NamedTextColor.YELLOW)));
        body.add(DialogBody.plainMessage(guiText(
                lang.tf("gui-main-mood", "&d心情：&f%s",
                        lang.t("mood-" + mood.name(), mood.display()) + "（" + moodValue + "/100）"),
                NamedTextColor.LIGHT_PURPLE)));
        body.add(DialogBody.plainMessage(guiText(
                lang.tf("gui-main-visible", "&a显示：&f%s",
                        lang.t(visible ? "gui-main-yes" : "gui-main-no", visible ? "是" : "否")),
                NamedTextColor.GREEN)));
        body.add(DialogBody.plainMessage(
                guiText("━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)));

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(lang.t("gui-main-btn-chat", "与鲸鱼娘对话"), NamedTextColor.GOLD,
                lang.t("gui-main-btn-chat-tip", "打开对话界面"), (view, audience) -> {
                    if (audience instanceof Player p) {
                        p.showDialog(buildDialog(p));
                    }
                }));
        buttons.add(button(lang.t("gui-main-btn-interact", "与鲸鱼娘互动"), NamedTextColor.GREEN,
                lang.t("gui-main-btn-interact-tip", "喂食教程 / 传送"), (view, audience) -> {
                    if (audience instanceof Player p) {
                        p.showDialog(buildInteract(p));
                    }
                }));
        buttons.add(button(lang.t("gui-main-btn-petbag", "查看鲸鱼娘背包"), NamedTextColor.BLUE,
                lang.t("gui-main-btn-petbag-tip", "查看 / 存入 / 取出物品（Premium）"), (view, audience) -> {
                    if (audience instanceof Player p) {
                        var bag = core.petBag();
                        if (bag == null || !bag.available()) {
                            p.sendMessage(lang.c("cmd-petbag-unavailable", "&e鲸鱼娘背包是 Premium 专有功能"));
                            return;
                        }
                        bag.openGui(p);
                    }
                }));
        PetShopBridge shop = core.petShop();
        if (shop != null && shop.available()) {
            buttons.add(button(lang.t("gui-main-btn-shop", "鲸鱼娘商店"), NamedTextColor.LIGHT_PURPLE,
                    lang.t("gui-main-btn-shop-tip", "购买与鲸鱼娘有关的物品（Premium）"), (view, audience) -> {
                        if (audience instanceof Player p) {
                            p.showDialog(buildShop(p, ""));
                        }
                    }));
        }
        buttons.add(button(lang.t("gui-main-btn-settings", "设置"), NamedTextColor.AQUA,
                lang.t("gui-main-btn-settings-tip", "显示切换 / 跟随切换 / 头顶状态"), (view, audience) -> {
                    if (audience instanceof Player p) {
                        p.showDialog(buildSettings(p));
                    }
                }));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                        guiText(lang.t("gui-main-title", "鲸鱼娘 · 主界面"), NamedTextColor.AQUA))
                        .body(body)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(buttons).build()));
    }

    // ------------------------------------------------------------ 设置页面
    public void openSettings(Player player) {
        player.showDialog(buildSettings(player));
    }

    private Dialog buildSettings(Player player) {
        PetInstance pet = core.pets().byPlayer(player.getUniqueId());
        boolean visible = pet != null && pet.isValid();
        boolean follow = visible && pet.isFollowEnabled();
        boolean statusOn = !visible || pet.isStatusVisible();

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                guiText("━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)));
        body.add(DialogBody.plainMessage(guiText(
                lang.tf("gui-settings-display", "&a显示鲸鱼娘：&f%s",
                        lang.t(visible ? "gui-main-yes" : "gui-main-no", visible ? "是" : "否")),
                NamedTextColor.GREEN)));
        body.add(DialogBody.plainMessage(guiText(
                lang.tf("gui-settings-follow", "&b跟随主人：&f%s",
                        lang.t(follow ? "gui-main-yes" : "gui-main-no", follow ? "是" : "否")),
                NamedTextColor.AQUA)));
        body.add(DialogBody.plainMessage(guiText(
                lang.tf("gui-settings-status", "&d头顶状态显示：&f%s",
                        lang.t(statusOn ? "gui-main-yes" : "gui-main-no", statusOn ? "是" : "否")),
                NamedTextColor.LIGHT_PURPLE)));
        body.add(DialogBody.plainMessage(
                guiText("━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)));
        body.add(DialogBody.plainMessage(guiText(
                lang.t("gui-settings-hint", "点击下方按钮即可切换对应设置，立即生效。"),
                NamedTextColor.GRAY)));

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(
                lang.t(visible ? "gui-settings-btn-hide" : "gui-settings-btn-show",
                        visible ? "隐藏鲸鱼娘" : "显示鲸鱼娘"),
                NamedTextColor.YELLOW,
                lang.t("gui-settings-btn-display-tip", "切换鲸鱼娘的显示 / 隐藏"),
                (view, audience) -> {
                    if (audience instanceof Player p) {
                        core.setPetVisible(p, !visible);
                        p.showDialog(buildSettings(p));
                    }
                }));
        buttons.add(button(
                lang.t(follow ? "gui-settings-btn-follow-off" : "gui-settings-btn-follow-on",
                        follow ? "关闭跟随" : "开启跟随"),
                NamedTextColor.AQUA,
                lang.t("gui-settings-btn-follow-tip", "切换鲸鱼娘是否跟随你"),
                (view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    PetInstance current = core.pets().byPlayer(p.getUniqueId());
                    if (current == null || !current.isValid()) {
                        p.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
                    } else {
                        boolean next = !current.isFollowEnabled();
                        current.setFollow(next);
                        p.sendMessage(lang.c(next ? "follow-on" : "follow-off",
                                next ? "&b鲸鱼娘开始跟随你啦～" : "&e鲸鱼娘已停止跟随"));
                        core.log().event(p.getName(), "跟随切换", next ? "开" : "关");
                    }
                    p.showDialog(buildSettings(p));
                }));
        buttons.add(button(
                lang.t(statusOn ? "gui-settings-btn-status-off" : "gui-settings-btn-status-on",
                        statusOn ? "关闭头顶状态" : "开启头顶状态"),
                NamedTextColor.LIGHT_PURPLE,
                lang.t("gui-settings-btn-status-tip", "切换头顶心情值 / 饥饿值悬浮字"),
                (view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    PetInstance current = core.pets().byPlayer(p.getUniqueId());
                    if (current == null || !current.isValid()) {
                        p.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
                    } else {
                        boolean next = !current.isStatusVisible();
                        current.setStatusVisible(next);
                        p.sendMessage(lang.c(next ? "settings-status-on" : "settings-status-off",
                                next ? "&b已开启鲸鱼娘头顶状态显示" : "&e已关闭鲸鱼娘头顶状态显示"));
                    }
                    p.showDialog(buildSettings(p));
                }));
        buttons.add(button(lang.t("gui-settings-btn-back", "返回主界面"), NamedTextColor.GRAY,
                lang.t("gui-settings-btn-back-tip", "回到主界面"), (view, audience) -> {
                    if (audience instanceof Player p) {
                        p.showDialog(buildMain(p));
                    }
                }));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                        guiText(lang.t("gui-settings-title", "鲸鱼娘 · 设置"), NamedTextColor.AQUA))
                        .body(body)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(buttons).build()));
    }

    // ------------------------------------------------------------ 鲸鱼娘商店页面（Premium）
    private Dialog buildShop(Player player, String notice) {
        PetShopBridge shop = core.petShop();
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(guiText(
                lang.t("gui-shop-intro", "这里售卖与鲸鱼娘有关的物品与升级，当前可用商品如下："),
                NamedTextColor.GRAY)));
        if (shop == null || !shop.available()) {
            body.add(DialogBody.plainMessage(guiText(
                    lang.t("gui-shop-unavailable", "鲸鱼娘商店当前不可用"), NamedTextColor.RED)));
        } else {
            if (notice != null && !notice.isBlank()) {
                body.add(DialogBody.plainMessage(guiText(
                        lang.tf("gui-shop-notice", "&e提示：%s", notice), NamedTextColor.YELLOW)));
            }
            body.add(DialogBody.plainMessage(guiText("━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)));
            for (PetShopBridge.ShopItem item : shop.items(player)) {
                body.add(DialogBody.item(icon(item.icon() == null ? Material.CHEST : item.icon(), item.name())).build());
                for (String desc : item.description()) {
                    if (desc != null && !desc.isBlank()) {
                        body.add(DialogBody.plainMessage(guiText(desc, NamedTextColor.GRAY)));
                    }
                }
                if (item.status() != null && !item.status().isBlank()) {
                    body.add(DialogBody.plainMessage(guiText(item.status(), NamedTextColor.YELLOW)));
                }
                body.add(DialogBody.plainMessage(guiText(" ", NamedTextColor.WHITE)));
            }
        }

        List<ActionButton> buttons = new ArrayList<>();
        if (shop != null && shop.available()) {
            for (PetShopBridge.ShopItem item : shop.items(player)) {
                String tip = item.description().isEmpty() ? item.name()
                        : lang.tf("gui-shop-btn-buy-tip", "&7购买：%s", item.name());
                buttons.add(button(lang.t("gui-shop-btn-buy", "购买") + " · " + item.name(),
                        item.purchasable() ? NamedTextColor.GOLD : NamedTextColor.GRAY, tip, (view, audience) -> {
                            if (!(audience instanceof Player p)) {
                                return;
                            }
                            PetShopBridge.PurchaseResult result = shop.purchase(p, item.id());
                            p.sendMessage(Text.color(result.message()));
                            p.showDialog(buildShop(p, result.message()));
                        }));
            }
        }
        buttons.add(button(lang.t("gui-shop-btn-back", "返回主界面"), NamedTextColor.GRAY,
                lang.t("gui-shop-btn-back-tip", "回到主界面"), (view, audience) -> {
                    if (audience instanceof Player p) {
                        p.showDialog(buildMain(p));
                    }
                }));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                        guiText(lang.t("gui-shop-title", "鲸鱼娘商店"), NamedTextColor.LIGHT_PURPLE))
                        .body(body)
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(buttons).build()));
    }

    // ------------------------------------------------------------ 对话页面
    public void openDialogPage(Player player) {
        player.showDialog(buildDialog(player));
    }

    private Dialog buildDialog(Player player) {
        List<DialogBody> body = new ArrayList<>();
        // 状态行：思考中（黄色，带计时）/ 空闲（绿色）
        if (isThinking(player)) {
            body.add(DialogBody.plainMessage(guiText(
                    lang.tf("gui-chat-thinking", "状态：思考中（已思考 %d 秒）", thinkingSeconds(player)),
                    NamedTextColor.YELLOW)));
        } else {
            body.add(DialogBody.plainMessage(guiText(
                    lang.t("gui-chat-idle", "状态：空闲中"), NamedTextColor.GREEN)));
        }
        body.add(DialogBody.plainMessage(
                guiText("━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)));

        List<Message> history = core.memory().getHistory(player.getUniqueId());
        int from = Math.max(0, history.size() - 6);
        if (from >= history.size()) {
            body.add(DialogBody.plainMessage(guiText(
                    lang.t("gui-chat-empty", "还没有对话，试着说点什么吧～"), NamedTextColor.GRAY)));
        }
        for (int i = from; i < history.size(); i++) {
            Message m = history.get(i);
            boolean assistant = "assistant".equals(m.getRole());
            String who = assistant
                    ? lang.t("gui-chat-whale", "鲸鱼娘：")
                    : lang.t("gui-chat-you", "你：");
            NamedTextColor color = assistant ? NamedTextColor.AQUA : NamedTextColor.WHITE;
            // 与聊天栏共用 Text.color 解析 &/§ 颜色码，避免对话框显示字面量 &7
            Component line = guiText(who, color).append(Text.color(m.getContent()));
            body.add(DialogBody.plainMessage(line));
        }

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                        guiText(lang.t("gui-chat-title", "与鲸鱼娘对话"), NamedTextColor.AQUA))
                        .body(body)
                        .inputs(List.of(
                                DialogInput.text("message", 300,
                                        guiText(lang.t("gui-chat-input", "要发送的消息"), NamedTextColor.WHITE),
                                        true, "", 256, null)
                        ))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(List.of(
                        button(lang.t("gui-chat-btn-send", "发送"), NamedTextColor.GREEN,
                                lang.t("gui-chat-btn-send-tip", "把消息发给鲸鱼娘"), (view, audience) -> {
                            if (!(audience instanceof Player p)) {
                                return;
                            }
                            String msg = view.getText("message");
                            if (msg == null || msg.isBlank()) {
                                openDialogPage(p);
                                return;
                            }
                            core.sendGuiDialogMessage(p, msg);
                        }),
                        button(lang.t("gui-chat-btn-exit", "退出对话"), NamedTextColor.RED,
                                lang.t("gui-chat-btn-exit-tip", "结束与鲸鱼娘的对话"), (view, audience) -> {
                            if (audience instanceof Player p) {
                                core.exitGuiDialog(p);
                                p.closeDialog();
                            }
                        })
                )).build()));
    }

    // ------------------------------------------------------------ 互动页面
    private Dialog buildInteract(Player player) {
        List<ActionButton> buttons = new ArrayList<>();
        String prefix = lang.t("gui-interact-btn-prefix", "与鲸鱼娘");
        for (org.buzizi.deepseekpet.interaction.action.InteractionAction action : core.interactions().actions()) {
            String name = lang.t("interact-name-" + action.id(), action.name());
            buttons.add(button(name, NamedTextColor.LIGHT_PURPLE, prefix + name, (view, audience) -> {
                if (audience instanceof Player p) {
                    core.interactions().execute(p, action.id());
                    p.showDialog(buildInteract(p));
                }
            }));
        }
        buttons.add(button(lang.t("gui-interact-btn-tp-pet", "将鲸鱼娘传送至身边"), NamedTextColor.YELLOW,
                lang.t("gui-interact-btn-tp-pet-tip", "把鲸鱼娘拉到你身边"), (view, audience) -> {
            if (audience instanceof Player p) {
                core.teleportPetToPlayer(p);
                p.closeDialog();
            }
        }));
        buttons.add(button(lang.t("gui-interact-btn-tp-player", "将自己传送至鲸鱼娘"), NamedTextColor.YELLOW,
                lang.t("gui-interact-btn-tp-player-tip", "传送到鲸鱼娘身边"), (view, audience) -> {
            if (audience instanceof Player p) {
                core.teleportPlayerToPet(p);
                p.closeDialog();
            }
        }));
        buttons.add(button(lang.t("gui-interact-btn-back", "返回主界面"), NamedTextColor.GRAY,
                lang.t("gui-interact-btn-back-tip", "回到主界面"), (view, audience) -> {
            if (audience instanceof Player p) {
                p.showDialog(buildMain(p));
            }
        }));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(
                        guiText(lang.t("gui-interact-title", "与鲸鱼娘互动"), NamedTextColor.AQUA))
                        .body(List.of(
                                DialogBody.item(icon(Material.BREAD,
                                        lang.t("gui-interact-feed-title", "喂食教程"))).build(),
                                DialogBody.plainMessage(guiText(
                                        lang.t("gui-interact-feed-line1",
                                                "手持可食用物品右键鲸鱼娘：第一次提示确认，第二次右键（默认 3 秒内）即可喂食。"),
                                        NamedTextColor.GRAY)),
                                DialogBody.plainMessage(guiText(
                                        lang.t("gui-interact-feed-line2",
                                                "不同食物恢复的饱食度不同（金苹果恢复更多），饱食度归零后鲸鱼娘会拒绝对话。"),
                                        NamedTextColor.GRAY))
                        ))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(buttons).build()));
    }

    // ------------------------------------------------------------ 工具
    private ActionButton button(String label, NamedTextColor color, String tooltip, DialogActionCallback callback) {
        return ActionButton.create(
                guiText(label, color),
                guiText(tooltip, NamedTextColor.GRAY),
                150,
                DialogAction.customClick(callback, ClickCallback.Options.builder().uses(1).build())
        );
    }

    /**
     * 把含 {@code &} / {@code §} 的文案转成组件，并给未显式着色的部分套上兜底色。
     * 聊天栏与对话框共用 {@link Text#color(String)}，不再出现字面量 {@code &7}。
     */
    private Component guiText(String raw, NamedTextColor fallback) {
        return Component.empty().color(fallback).append(Text.color(raw));
    }

    /** 构造带自定义显示名的图标物品（1.21.9+ ItemStack + ItemMeta）。 */
    private ItemStack icon(Material material, String displayName) {
        ItemStack stack = new ItemStack(material);
        stack.editMeta(meta -> {
            if (displayName != null && !displayName.isBlank()) {
                meta.displayName(guiText(displayName, NamedTextColor.WHITE));
            }
        });
        return stack;
    }
}
