package org.buzizi.deepseekpet;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.buzizi.deepseekpet.cognition.ChatResult;
import org.buzizi.deepseekpet.cognition.ChatService;
import org.buzizi.deepseekpet.cognition.MemoryContextBuilder;
import org.buzizi.deepseekpet.cognition.MemoryStore;
import org.buzizi.deepseekpet.cognition.MemorySummaryStore;
import org.buzizi.deepseekpet.cognition.Message;
import org.buzizi.deepseekpet.cognition.PromptService;
import org.buzizi.deepseekpet.cognition.Scene;
import org.buzizi.deepseekpet.cognition.SceneRouter;
import org.buzizi.deepseekpet.communication.persona.Persona;
import org.buzizi.deepseekpet.communication.ambient.AmbientLineManager;
import org.buzizi.deepseekpet.communication.post.ReplyPostProcessor;
import org.buzizi.deepseekpet.platform.command.DeepseekPetCommand;
import org.buzizi.deepseekpet.platform.extension.BoardRegistry;
import org.buzizi.deepseekpet.platform.extension.PetBagBridge;
import org.buzizi.deepseekpet.platform.extension.PetShopBridge;
import org.buzizi.deepseekpet.context.PlayerContextBuilder;
import org.buzizi.deepseekpet.platform.config.ConfigManager;
import org.buzizi.deepseekpet.avatar.PetInstance;
import org.buzizi.deepseekpet.avatar.PetManager;
import org.buzizi.deepseekpet.interaction.feeding.FeedingManager;
import org.buzizi.deepseekpet.interaction.gui.DialogGui;
import org.buzizi.deepseekpet.communication.listener.ChatInputListener;
import org.buzizi.deepseekpet.avatar.listener.JoinQuitListener;
import org.buzizi.deepseekpet.avatar.listener.PetOrphanListener;
import org.buzizi.deepseekpet.interaction.listener.PetInteractListener;
import org.buzizi.deepseekpet.interaction.listener.PetDamageListener;
import org.buzizi.deepseekpet.status.StatusContextProvider;
import org.buzizi.deepseekpet.status.MoodService;
import org.buzizi.deepseekpet.status.MoodContextProvider;
import org.buzizi.deepseekpet.status.MoodReactionService;
import org.buzizi.deepseekpet.status.AfkManager;
import org.buzizi.deepseekpet.platform.event.EventRegistry;
import org.buzizi.deepseekpet.interaction.action.InteractionService;
import org.buzizi.deepseekpet.platform.util.McNames;
import org.buzizi.deepseekpet.platform.util.PluginLog;
import org.buzizi.deepseekpet.platform.util.Text;
import org.buzizi.deepseekpet.platform.lang.Lang;
import org.buzizi.deepseekpet.platform.session.DialogSessionManager;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * DeepseekPet 核心：free 与 premium 共享的全部能力都从这里组装。
 */
public final class DeepseekPetCore {

    private final JavaPlugin plugin;
    private final boolean premium;

    private ConfigManager config;
    private Lang lang;
    private PluginLog log;
    private Persona persona;
    private MemoryStore memory;
    private ChatService chat;
    private PetManager pets;
    private AmbientLineManager ambient;
    private FeedingManager feeding;
    private PlayerContextBuilder context;
    private BoardRegistry boards;
    private DialogGui dialogGui;
    private MoodService mood;
    private MoodReactionService moodReaction;
    private AfkManager afk;
    private volatile PetBagBridge petBag;
    private volatile PetShopBridge petShop;
    private EventRegistry events;
    private InteractionService interactions;
    private PromptService promptService;
    private SceneRouter sceneRouter;
    private ReplyPostProcessor postProcessor;
    /** 记忆摘要存取（短期规则式 / 长期摘要文件）。 */
    private MemorySummaryStore memorySummary;
    /** 记忆上下文构建（把摘要注入 system prompt）。 */
    private MemoryContextBuilder memoryContext;
    /** 聊天栏对话会话管理（单一职责，见 DialogSessionManager）。 */
    private final DialogSessionManager dialogSessions = new DialogSessionManager();
    /** 伤害监听（保留引用以便玩家下线时清理其 per-player 冷却记录）。 */
    private PetDamageListener damageListener;

    public DeepseekPetCore(JavaPlugin plugin, boolean premium) {
        this.plugin = plugin;
        this.premium = premium;
    }

    public void enable() {
        this.log = new PluginLog(plugin);
        this.config = new ConfigManager(plugin);
        this.config.reload();
        this.lang = new Lang(config);
        McNames.load(plugin);
        this.persona = new Persona(config);
        this.memory = new MemoryStore(plugin, config);
        this.chat = new ChatService(plugin, config, persona);
        this.pets = new PetManager(plugin, config);
        this.feeding = new FeedingManager(plugin, config, this);
        this.ambient = new AmbientLineManager(plugin, config, this);
        this.context = new PlayerContextBuilder(config);
        this.context.register(new StatusContextProvider(this));
        this.context.register(new MoodContextProvider(this));
        this.boards = new BoardRegistry();
        this.dialogGui = new DialogGui(this);
        this.mood = new MoodService(plugin, this);
        this.moodReaction = new MoodReactionService(this);
        this.afk = new AfkManager(plugin, this);
        this.events = new EventRegistry(plugin);
        this.interactions = new InteractionService(this);
        this.promptService = new PromptService(persona, config);
        this.sceneRouter = new SceneRouter(promptService);
        this.memorySummary = new MemorySummaryStore(plugin);
        this.memoryContext = new MemoryContextBuilder(config, memorySummary);
        this.postProcessor = new ReplyPostProcessor(plugin, config);

        plugin.getServer().getPluginManager().registerEvents(new JoinQuitListener(this), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PetOrphanListener(this), plugin);
        plugin.getServer().getPluginManager().registerEvents(new PetInteractListener(this), plugin);
        this.damageListener = new PetDamageListener(this);
        plugin.getServer().getPluginManager().registerEvents(damageListener, plugin);
        plugin.getServer().getPluginManager().registerEvents(new ChatInputListener(this), plugin);
        plugin.getServer().getPluginManager().registerEvents(afk, plugin);

        registerCommand();

        this.feeding.enable();
        this.ambient.start();
        this.ambient.registerEvents(events);
        this.events.start(this);
        this.mood.start();
        this.afk.start();
        startPetSweeper();
        startFollowTicker();

        log.info("DeepseekPet" + (premium ? " (premium)" : " (free)") + " 已启用，作者：buzizi；宠物后端：" + backendName());
    }

    public void disable() {
        if (boards != null) {
            boards.disableAll(this);
        }
        ambient.shutdown();
        if (events != null) {
            events.stop();
        }
        if (mood != null) {
            mood.disable();
        }
        if (afk != null) {
            afk.disable();
        }
        if (feeding != null) {
            feeding.disable();
        }
        pets.despawnAll();
        memory.flushAll();
        dialogSessions.clear();
        log.info("DeepseekPet 已禁用");
    }

    private void registerCommand() {
        var cmd = plugin.getCommand("deepseekpet");
        if (cmd != null) {
            DeepseekPetCommand executor = new DeepseekPetCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    private void startPetSweeper() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> pets.sweepInvalid(), 200L, 200L);
        // 启动后延迟清扫一次：清掉上次异常停机/重启遗留的鲸鱼娘锚点（含 BetterModel 恢复出的模型）
        Bukkit.getScheduler().runTaskLater(plugin, () -> pets.cleanupOrphans(), 20L);
        // 低频率兜底清扫（未触发区块加载事件的残留场景）
        Bukkit.getScheduler().runTaskTimer(plugin, () -> pets.cleanupOrphans(), 6000L, 6000L);
    }

    private void startFollowTicker() {
        // 每 1 tick 驱动一次跟随 / 悬浮字同步（头顶悬浮字 1 tick 传送一次，避免跟随滞后）；
        // 状态悬浮字每 10 tick（0.5 秒）刷新一次即可。
        Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int statusCounter;

            @Override
            public void run() {
                if (statusCounter++ % 10 == 0) {
                    refreshPetStatuses();
                }
                pets.tickFollow();
            }
        }, 1L, 1L);
    }

    /** 把当前心情值 / 饥饿值同步到每只鲸鱼娘的头顶状态悬浮字（数值未变不重发）。 */
    private void refreshPetStatuses() {
        if (mood == null || feeding == null || pets == null) {
            return;
        }
        for (PetInstance pet : pets.all()) {
            if (!pet.isValid()) {
                continue;
            }
            UUID id = pet.owner().getUniqueId();
            pet.setStatus(mood.value(id), feeding.hunger(id));
        }
    }

    private String backendName() {
        if (Bukkit.getPluginManager().isPluginEnabled("BetterModel")
                && "bettermodel".equalsIgnoreCase(config.modelProvider())) {
            return "BetterModel";
        }
        return "ArmorStand";
    }

    // ------------------------------------------------------------ 对话框
    public boolean isInDialog(UUID playerId) {
        return dialogSessions.contains(playerId);
    }

    public void startDialog(Player player) {
        dialogSessions.add(player.getUniqueId());
        player.sendMessage(lang.c("dialog-start",
                "&b现在可以和鲸鱼娘聊天啦，直接输入文字发送即可，输入 &f/dp end &b结束对话"));
    }

    public void endDialog(Player player) {
        dialogSessions.remove(player.getUniqueId());
        player.sendMessage(lang.c("dialog-end", "&b和鲸鱼娘的对话结束啦～"));
    }

    /** 静默退出对话模式（不发送提示），用于玩家下线等场景。 */
    public void clearDialog(UUID playerId) {
        dialogSessions.remove(playerId);
    }

    /**
     * 玩家下线时的统一清理入口：清理所有按玩家持有的临时状态，
     * 避免互动次数历史 / 上下文缓存 / RAG 熔断 / 伤害冷却等 Map 无限增长。
     */
    public void onPlayerQuit(UUID playerId) {
        dialogSessions.remove(playerId);
        if (interactions != null) {
            interactions.clearPlayer(playerId);
        }
        if (context != null) {
            context.clearPlayer(playerId);
        }
        if (chat != null) {
            chat.clearPlayer(playerId);
        }
        if (damageListener != null) {
            damageListener.clearPlayer(playerId);
        }
        if (events != null) {
            events.clearPlayer(playerId);
        }
        if (dialogGui != null) {
            dialogGui.exitGuiDialogById(playerId);
        }
    }

    public void openInteractionGui(Player player) {
        dialogGui.openMain(player);
    }

    /** 打开设置界面（显示切换 / 跟随切换 / 头顶状态开关）。 */
    public void openSettingsGui(Player player) {
        dialogGui.openSettings(player);
    }

    /**
     * 设置鲸鱼娘的显示状态（与 /dp show、/dp hide 等价），返回切换后是否为显示状态。
     */
    public boolean setPetVisible(Player player, boolean show) {
        PetInstance existing = pets.byPlayer(player.getUniqueId());
        boolean now = existing != null && existing.isValid();
        if (show == now) {
            return now;
        }
        if (show) {
            return pets.spawnPet(player) != null;
        }
        pets.despawnPet(player.getUniqueId());
        return false;
    }

    public DialogGui dialogGui() {
        return dialogGui;
    }

    /** GUI 对话：发送一条消息，界面保持打开并显示「思考中」状态。 */
    public void sendGuiDialogMessage(Player player, String text) {
        dialogGui.markGuiDialog(player);
        dialogGui.markThinking(player);
        dialogGui.refreshDialog(player);
        handleDialogMessage(player, text, true);
    }

    /** GUI 对话：退出对话。 */
    public void exitGuiDialog(Player player) {
        dialogGui.exitGuiDialog(player);
        dialogGui.clearThinking(player);
        dialogSessions.remove(player.getUniqueId());
        player.sendMessage(lang.c("dialog-end", "&b和鲸鱼娘的对话结束啦～"));
    }

    /** 把鲸鱼娘传送到玩家身边。 */
    public void teleportPetToPlayer(Player player) {
        PetInstance pet = pets.byPlayer(player.getUniqueId());
        if (pet == null || !pet.isValid() || pet.entity() == null) {
            player.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
            return;
        }
        pet.entity().teleport(player.getLocation());
        pet.syncFloatingText();
        player.sendMessage(lang.c("teleport-pet-to-player", "&b鲸鱼娘已来到你身边～"));
        log.event(player.getName(), "传送", "鲸鱼娘→玩家");
    }

    /** 把玩家传送到鲸鱼娘身边。 */
    public void teleportPlayerToPet(Player player) {
        PetInstance pet = pets.byPlayer(player.getUniqueId());
        if (pet == null || !pet.isValid() || pet.entity() == null) {
            player.sendMessage(lang.c("no-pet", "&e你还没有鲸鱼娘，输入 /dp show 召唤一只吧"));
            return;
        }
        player.teleport(pet.entity().getLocation());
        player.sendMessage(lang.c("teleport-player-to-pet", "&b已传送到鲸鱼娘身边～"));
        log.event(player.getName(), "传送", "玩家→鲸鱼娘");
    }

    /** 处理一条来自玩家的对话消息（线程安全：内部会异步调用 AI）。 */
    public void handleDialogMessage(Player player, String text) {
        handleDialogMessage(player, text, false);
    }

    /** @param gui 为 true 时（GUI 对话）不往聊天栏发「思考中」提示 */
    public void handleDialogMessage(Player player, String text, boolean gui) {
        if (!feeding.canTalk(player.getUniqueId())) {
            player.sendMessage(Text.color(feeding.refuseLine()));
            log.event(player.getName(), "对话被拒绝", "饥饿值为 0");
            // 修复：GUI 对话被饥饿拒绝时，必须清除「思考中」状态并刷新/关闭对话框，
            // 否则界面会一直停留在「思考中」且无法用 Esc 正常关闭。
            if (gui && dialogGui != null) {
                dialogGui.clearThinking(player);
                dialogGui.exitGuiDialog(player);
                player.closeDialog();
            }
            return;
        }
        feeding.onDialog(player);

        UUID id = player.getUniqueId();
        List<Message> prior = List.copyOf(memory.getHistory(id));
        memory.append(id, "user", text);
        if (!gui) {
            player.sendMessage(lang.c("thinking", "&7鲸鱼娘正在思考中…"));
        }
        log.event(player.getName(), "发送对话", truncate(text));

        // 编排：主线程准备上下文 → 异步计算 → 主线程回发（见三个私有方法）
        Bukkit.getScheduler().runTask(plugin, () -> prepareAndCompute(player, id, text, prior));
    }

    /** 主线程：构建玩家信息 + 记忆上下文 + 场景路由 + 分层提示词，然后调度异步计算。 */
    private void prepareAndCompute(Player player, UUID id, String text, List<Message> prior) {
        String playerContext = context.build(player);
        String memoryCtx = memoryContext.build(id, prior);
        Scene scene = sceneRouter.detect(player, text);
        String system = promptService.buildSystem(scene, playerContext, memoryCtx);

        // 心情反应：日常对话（陪玩）时按内容调整心情；提问（答疑）不改。
        if (moodReaction != null && scene == Scene.PLAY) {
            moodReaction.react(id, text, false);
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> computeAndReply(player, id, text, prior, system, scene));
    }

    /** 异步线程：阻塞调用 AI，写入回复记忆，再切回主线程回发。 */
    private void computeAndReply(Player player, UUID id, String text, List<Message> prior, String system, Scene scene) {
        ChatResult result = computeReply(id, text, prior, system);
        memory.append(id, "assistant", result.answer());
        log.event(player.getName(), "收到回复", truncate(result.answer()));

        Bukkit.getScheduler().runTask(plugin, () -> sendWhaleReply(player, result.answer(), scene));
    }

    /** 阻塞调用 AI 并兜底错误信息（仅在异步线程调用）。 */
    private ChatResult computeReply(UUID id, String text, List<Message> prior, String system) {
        try {
            return chat.ask(id, text, prior, system);
        } catch (Exception e) {
            log.error("AI 调用失败", e);
            String err = lang.t("ai-error", "&c鲸鱼娘暂时开小差啦：%error%")
                    .replace("%error%", e.getMessage() == null ? "未知错误" : e.getMessage());
            return new ChatResult(err, false, List.of(), "error");
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 120 ? s.substring(0, 120) + "…" : s;
    }

    private void sendWhaleReply(Player player, String answer, Scene scene) {
        List<String> segments = postProcessor.process(player, answer, scene);
        Component prefix = Component.text(lang.t("reply-prefix", "[鲸鱼娘] "), NamedTextColor.AQUA);
        int delayMin = Math.max(0, config.replyDelayMinMs());
        int delayMax = Math.max(delayMin, config.replyDelayMaxMs());
        for (int i = 0; i < segments.size(); i++) {
            final String segment = segments.get(i);
            if (segment.isEmpty()) {
                continue;
            }
            final boolean first = i == 0;
            int ticks = 0;
            if (i > 0) {
                int ms = delayMax > delayMin ? delayMin + ThreadLocalRandom.current().nextInt(delayMax - delayMin + 1) : delayMin;
                ticks = Math.max(1, ms / 50);
            }
            final int delay = ticks;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                player.sendMessage(first ? prefix.append(Text.color(segment)) : Text.color("　 " + segment));
            }, delay);
        }
        PetInstance pet = pets.byPlayer(player.getUniqueId());
        if (pet != null && pet.isValid()) {
            pet.playClickSound();
        }
        if (dialogGui != null && dialogGui.isGuiDialog(player)) {
            dialogGui.clearThinking(player);
            dialogGui.openDialogPage(player);
        }
    }

    // ------------------------------------------------------------ getters
    public JavaPlugin plugin() {
        return plugin;
    }

    public boolean isPremium() {
        return premium;
    }

    public ConfigManager config() {
        return config;
    }

    public Lang lang() {
        return lang;
    }

    public Persona persona() {
        return persona;
    }

    public MemoryStore memory() {
        return memory;
    }

    public ChatService chat() {
        return chat;
    }

    /** 记忆摘要存取（Free 规则式 / Premium 大模型式读写同一份文件）。 */
    public MemorySummaryStore memorySummary() {
        return memorySummary;
    }

    public PetManager pets() {
        return pets;
    }

    public AmbientLineManager ambient() {
        return ambient;
    }

    public FeedingManager feeding() {
        return feeding;
    }

    public PluginLog log() {
        return log;
    }

    public PlayerContextBuilder context() {
        return context;
    }

    public BoardRegistry boards() {
        return boards;
    }

    public MoodService mood() {
        return mood;
    }

    public MoodReactionService moodReaction() {
        return moodReaction;
    }

    public AfkManager afk() {
        return afk;
    }

    /** 鲸鱼娘背包桥（Premium 注入；Free 为 null）。 */
    public PetBagBridge petBag() {
        return petBag;
    }

    /** 由 Premium 在注册背包功能时注入实现。 */
    public void setPetBag(PetBagBridge petBag) {
        this.petBag = petBag;
    }

    /** 鲸鱼娘商店桥（Premium 注入；Free 为 null）。 */
    public PetShopBridge petShop() {
        return petShop;
    }

    /** 由 Premium 在注册商店功能时注入实现。 */
    public void setPetShop(PetShopBridge petShop) {
        this.petShop = petShop;
    }

    public EventRegistry events() {
        return events;
    }

    public InteractionService interactions() {
        return interactions;
    }
}
