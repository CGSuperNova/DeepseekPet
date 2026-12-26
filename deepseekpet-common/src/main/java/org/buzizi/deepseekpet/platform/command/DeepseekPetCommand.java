package org.buzizi.deepseekpet.platform.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.buzizi.deepseekpet.DeepseekPetCore;
import org.buzizi.deepseekpet.avatar.PetInstance;
import org.buzizi.deepseekpet.platform.lang.Lang;
import org.buzizi.deepseekpet.platform.util.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * 主指令 /deepseekpet（别名 /dp）。
 */
public final class DeepseekPetCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of(
            "show", "hide", "toggle", "follow", "gui", "settings", "tp", "execute", "interact", "end",
            "hunger", "petbag", "reload", "info"
    );

    private final DeepseekPetCore core;
    private final Lang lang;

    public DeepseekPetCommand(DeepseekPetCore core) {
        this.core = core;
        this.lang = core.lang();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "show", "spawn" -> handleShow(sender);
            case "hide", "remove" -> handleHide(sender);
            case "toggle" -> handleToggle(sender);
            case "follow" -> handleFollow(sender, args);
            case "gui", "menu" -> handleGui(sender);
            case "settings", "setting", "set" -> handleSettings(sender, args);
            case "tp" -> handleTp(sender, args);
            case "execute" -> handleExecute(sender, args);
            case "interact" -> handleInteract(sender, args);
            case "end", "exit", "quit" -> handleEnd(sender);
            case "hunger" -> handleHunger(sender);
            case "petbag" -> handlePetBag(sender, args);
            case "reload" -> handleReload(sender);
            case "info", "version" -> handleInfo(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void handleShow(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        PetInstance pet = core.pets().spawnPet(player);
        if (pet != null) {
            player.sendMessage(lang.c("pet-spawned", "&b你的鲸鱼娘已经来到你身边啦～"));
        }
    }

    private void handleHide(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (core.pets().byPlayer(player.getUniqueId()) == null) {
            player.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
            return;
        }
        core.pets().despawnPet(player.getUniqueId());
        player.sendMessage(lang.c("pet-hidden", "&b鲸鱼娘已经隐藏啦（输入 /dp show 重新召唤）"));
    }

    private void handleToggle(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        boolean visible = core.pets().toggle(player);
        if (visible) {
            player.sendMessage(lang.c("pet-spawned", "&b你的鲸鱼娘已经来到你身边啦～"));
        } else {
            player.sendMessage(lang.c("pet-hidden", "&b鲸鱼娘已经隐藏啦（输入 /dp show 重新召唤）"));
        }
    }

    private void handleFollow(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        PetInstance pet = core.pets().byPlayer(player.getUniqueId());
        if (pet == null) {
            player.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
            return;
        }
        boolean next;
        if (args.length >= 2 && args[1].equalsIgnoreCase("on")) {
            next = true;
        } else if (args.length >= 2 && args[1].equalsIgnoreCase("off")) {
            next = false;
        } else {
            next = !pet.isFollowEnabled();
        }
        pet.setFollow(next);
        player.sendMessage(lang.c(next ? "follow-on" : "follow-off", next ? "&b鲸鱼娘开始跟随你啦～" : "&e鲸鱼娘已停止跟随"));
        core.log().event(player.getName(), "跟随切换", next ? "开" : "关");
    }

    private void handleGui(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        core.openInteractionGui(player);
        core.log().event(player.getName(), "打开主界面", "命令");
    }

    /** /dp settings [display|follow|status] [on|off] —— 打开设置界面或切换相关设置。 */
    private void handleSettings(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (args.length < 2 || args[1].isBlank()) {
            core.openSettingsGui(player);
            core.log().event(player.getName(), "打开设置界面", "命令");
            return;
        }
        String sub = args[1].toLowerCase();
        String raw = args.length >= 3 ? args[2].toLowerCase() : "";
        boolean autoToggle = raw.isBlank();
        Boolean parsed = autoToggle ? null : parseSwitch(raw);
        if (!autoToggle && parsed == null) {
            player.sendMessage(lang.c("cmd-settings-usage",
                    "&f/dp settings [display|follow|status] [on|off] &7打开设置界面或切换显示 / 跟随 / 头顶状态"));
            return;
        }
        switch (sub) {
            case "gui", "menu" -> {
                core.openSettingsGui(player);
                core.log().event(player.getName(), "打开设置界面", "命令");
            }
            case "display", "show", "hide" -> {
                PetInstance pet = core.pets().byPlayer(player.getUniqueId());
                boolean current = pet != null && pet.isValid();
                boolean target;
                if (parsed != null) {
                    target = parsed;
                } else if ("show".equals(sub)) {
                    target = true;
                } else if ("hide".equals(sub)) {
                    target = false;
                } else {
                    target = !current;
                }
                boolean now = core.setPetVisible(player, target);
                player.sendMessage(lang.c(now ? "pet-spawned" : "pet-hidden",
                        now ? "&b你的鲸鱼娘已经来到你身边啦～" : "&b鲸鱼娘已经隐藏啦（输入 /dp show 重新召唤）"));
                core.log().event(player.getName(), "显示设置", now ? "显示" : "隐藏");
            }
            case "follow" -> {
                PetInstance pet = core.pets().byPlayer(player.getUniqueId());
                if (pet == null || !pet.isValid()) {
                    player.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
                    return;
                }
                boolean target = parsed != null ? parsed : !pet.isFollowEnabled();
                pet.setFollow(target);
                player.sendMessage(lang.c(target ? "follow-on" : "follow-off",
                        target ? "&b鲸鱼娘开始跟随你啦～" : "&e鲸鱼娘已停止跟随"));
                core.log().event(player.getName(), "跟随切换", target ? "开" : "关");
            }
            case "status" -> {
                PetInstance pet = core.pets().byPlayer(player.getUniqueId());
                if (pet == null || !pet.isValid()) {
                    player.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
                    return;
                }
                boolean target = parsed != null ? parsed : !pet.isStatusVisible();
                pet.setStatusVisible(target);
                player.sendMessage(lang.c(target ? "settings-status-on" : "settings-status-off",
                        target ? "&b已开启鲸鱼娘头顶状态显示" : "&e已关闭鲸鱼娘头顶状态显示"));
                core.log().event(player.getName(), "状态显示", target ? "开" : "关");
            }
            default -> player.sendMessage(lang.c("cmd-settings-usage",
                    "&f/dp settings [display|follow|status] [on|off] &7打开设置界面或切换显示 / 跟随 / 头顶状态"));
        }
    }

    /** 解析开关值（on/off/true/false/1/0/show/hide 等），无法识别返回 null。 */
    private static Boolean parseSwitch(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw) {
            case "on", "true", "1", "开", "开启", "显示", "show" -> Boolean.TRUE;
            case "off", "false", "0", "关", "关闭", "隐藏", "hide" -> Boolean.FALSE;
            default -> null;
        };
    }

    private void handleTp(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        String mode = args.length >= 2 ? args[1].toLowerCase() : "";
        switch (mode) {
            case "pettoplayer" -> core.teleportPetToPlayer(player);
            case "playertopet" -> core.teleportPlayerToPet(player);
            default -> player.sendMessage(lang.c("cmd-tp-usage", "&f/dp tp pettoplayer &7把鲸鱼娘传送到你身边；&f/dp tp playertopet &7把自己传送到鲸鱼娘身边"));
        }
    }

    /** /dp execute <事件> <玩家|all> [-f] —— 直接触发鲸鱼娘事件。 */
    private void handleExecute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("deepseekpet.admin")) {
            sender.sendMessage(lang.c("cmd-no-permission", "&c你没有权限执行该命令"));
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(lang.c("cmd-execute-usage", "&f/dp execute <事件> <玩家|all> [-f] &7直接触发鲸鱼娘事件"));
            sender.sendMessage(Text.color(lang.tf("cmd-available-events", "&7可用事件：%s", String.join(", ", core.events().ids()))));
            return;
        }
        String eventId = args[1];
        String target = args[2];
        boolean force = args.length >= 4 && "-f".equalsIgnoreCase(args[3]);
        if (core.events().get(eventId) == null) {
            sender.sendMessage(Text.color(lang.tf("cmd-unknown-event", "&c未知事件：&f%s", eventId)));
            return;
        }
        if ("all".equalsIgnoreCase(target)) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                core.events().execute(eventId, player, force);
            }
            sender.sendMessage(Text.color(lang.tf("cmd-event-triggered-all", "&b已对全体玩家触发事件 &f%s", eventId)));
        } else {
            Player player = Bukkit.getPlayerExact(target);
            if (player == null) {
                sender.sendMessage(Text.color(lang.tf("cmd-player-offline", "&c玩家不在线：&f%s", target)));
                return;
            }
            boolean ok = core.events().execute(eventId, player, force);
            sender.sendMessage(Text.color(lang.t(ok ? "cmd-event-triggered" : "cmd-event-conflict", ok ? "&b已触发事件 &f" + eventId : "&e事件被冲突拒绝（可加 -f 强制）")));
        }
    }

    /** /dp interact <行为> —— 直接对鲸鱼娘执行互动（摸头 / 捏脸 / 抱抱 / 背起）。 */
    private void handleInteract(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(lang.c("cmd-interact-usage", "&f/dp interact <行为> &7对鲸鱼娘执行互动"));
            sender.sendMessage(Text.color(lang.tf("cmd-available-interactions", "&7可用行为：%s", availableInteractionNames())));
            return;
        }
        String id = args[1].toLowerCase();
        var action = core.interactions().action(id);
        if (action == null) {
            sender.sendMessage(Text.color(lang.tf("cmd-unknown-interact", "&c未知互动：&f%s", id)));
            sender.sendMessage(Text.color(lang.tf("cmd-available-interactions", "&7可用行为：%s", availableInteractionNames())));
            return;
        }
        core.interactions().execute(player, id);
    }

    private String availableInteractionNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (var action : core.interactions().actions()) {
            if (action.enabled()) {
                names.add(action.id());
            }
        }
        return names.isEmpty() ? lang.t("cmd-no-interactions", "（无可用互动）") : String.join(", ", names);
    }

    private void handleEnd(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        core.endDialog(player);
    }

    private void handleHunger(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        int hunger = core.feeding().hunger(player.getUniqueId());
        int max = core.feeding().maxHunger();
        player.sendMessage(Text.color(lang.tf("cmd-hunger", "&b鲸鱼娘的饱食度：&f%d/%d", hunger, max)));
    }

    /** /dp petbag [open|info|upgrade] —— 鲸鱼娘背包（仅 premium）。 */
    private void handlePetBag(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        var bag = core.petBag();
        if (bag == null || !bag.available()) {
            player.sendMessage(lang.c("cmd-petbag-unavailable", "&e鲸鱼娘背包是 Premium 专有功能"));
            return;
        }
        String sub = args.length >= 2 ? args[1].toLowerCase() : "open";
        switch (sub) {
            case "open", "gui" -> bag.openGui(player);
            case "upgrade" -> {
                var result = bag.upgrade(player);
                player.sendMessage(Text.color(result.message()));
            }
            case "info", "size" -> {
                int level = bag.level(player);
                int size = bag.size(player);
                player.sendMessage(Text.color(lang.tf("cmd-petbag-info",
                        "&b鲸鱼娘背包 &f等级 %d &7（容量 %d 格）", level, size)));
            }
            default -> player.sendMessage(lang.c("cmd-petbag-usage",
                    "&f/dp petbag [open|info|upgrade] &7打开/查看/升级鲸鱼娘背包"));
        }
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("deepseekpet.admin")) {
            sender.sendMessage(lang.c("cmd-no-permission-op", "&c你没有权限执行此操作"));
            return;
        }
        core.config().reload();
        core.lang().reload();
        core.ambient().reloadRules();
        core.feeding().reload();
        sender.sendMessage(lang.c("reloaded", "&aDeepseekPet 配置已重载"));
    }

    private void handleInfo(CommandSender sender) {
        sender.sendMessage(Text.color(lang.tf("cmd-info", "&bDeepseekPet &fv%s%s &f作者：buzizi",
                core.plugin().getDescription().getVersion(),
                core.isPremium() ? " &6(Premium)" : " &7(Free)")));
    }

    private Player requirePlayer(CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        sender.sendMessage(lang.c("cmd-player-only", "&c该指令只能由玩家执行"));
        return null;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(lang.c("cmd-help-header", "&b===== DeepseekPet 帮助 ====="));
        sender.sendMessage(lang.c("cmd-help-show", "&f/dp show &7召唤鲸鱼娘"));
        sender.sendMessage(lang.c("cmd-help-hide", "&f/dp hide &7收起鲸鱼娘"));
        sender.sendMessage(lang.c("cmd-help-toggle", "&f/dp toggle &7显示/隐藏切换"));
        sender.sendMessage(lang.c("cmd-help-follow", "&f/dp follow [on|off] &7切换跟随"));
        sender.sendMessage(lang.c("cmd-help-gui", "&f/dp gui &7打开鲸鱼娘主界面"));
        sender.sendMessage(lang.c("cmd-help-settings",
                "&f/dp settings [display|follow|status] [on|off] &7设置界面 / 切换显示、跟随、头顶状态"));
        sender.sendMessage(lang.c("cmd-help-tp", "&f/dp tp pettoplayer|playertopet &7传送鲸鱼娘 / 传送到鲸鱼娘"));
        sender.sendMessage(lang.c("cmd-help-interact", "&f/dp interact <行为> &7对鲸鱼娘互动（摸头/捏脸/抱抱/背起）"));
        sender.sendMessage(lang.c("cmd-help-end", "&f/dp end &7结束与鲸鱼娘的对话"));
        sender.sendMessage(lang.c("cmd-help-hunger", "&f/dp hunger &7查看鲸鱼娘的饱食度"));
        sender.sendMessage(lang.c("cmd-help-petbag", "&f/dp petbag [open|info|upgrade] &7鲸鱼娘背包（Premium）"));
        sender.sendMessage(lang.c("cmd-help-info", "&f/dp info &7查看版本"));
        if (sender.hasPermission("deepseekpet.admin")) {
            sender.sendMessage(lang.c("cmd-help-reload", "&f/dp reload &7重载配置"));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            List<String> out = new ArrayList<>();
            for (String s : SUBCOMMANDS) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2 && "interact".equalsIgnoreCase(args[0])) {
            String prefix = args[1].toLowerCase();
            List<String> out = new ArrayList<>();
            for (var action : core.interactions().actions()) {
                if (action.enabled() && action.id().startsWith(prefix)) {
                    out.add(action.id());
                }
            }
            return out;
        }
        if (args.length == 2 && "settings".equalsIgnoreCase(args[0])) {
            String prefix = args[1].toLowerCase();
            List<String> out = new ArrayList<>();
            for (String s : List.of("display", "follow", "status")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 3 && "settings".equalsIgnoreCase(args[0])) {
            String prefix = args[2].toLowerCase();
            List<String> out = new ArrayList<>();
            for (String s : List.of("on", "off")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2 && "petbag".equalsIgnoreCase(args[0])) {
            String prefix = args[1].toLowerCase();
            List<String> out = new ArrayList<>();
            for (String s : List.of("open", "info", "upgrade")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        return List.of();
    }
}
