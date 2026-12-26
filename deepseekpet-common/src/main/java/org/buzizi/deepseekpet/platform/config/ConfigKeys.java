package org.buzizi.deepseekpet.platform.config;

/**
 * 配置键常量：统一收敛散落在 {@link ConfigManager}、{@code PromptService}、
 * {@code MoodService}、{@code FeedingConfig}、{@code InteractionService} 等处的
 * 魔法字符串，避免改名时漏改。
 *
 * <p>只收敛「跨类共享、易漏改」的核心键；一次性读取的键仍可直接字面量。</p>
 */
public final class ConfigKeys {

    private ConfigKeys() {
    }

    // ---- config.yml ----
    public static final String LANGUAGE = "language";

    public static final String PET_AUTO_SPAWN = "pet.auto-spawn-on-join";
    public static final String PET_ENTITY_ID = "pet.entity-id";
    public static final String PET_NAME_FORMAT = "pet.name-format";
    public static final String PET_SHOW_NAME_TAG = "pet.show-name-tag";

    public static final String AI_RAG_URL = "ai.rag-url";
    public static final String AI_RAG_API_KEY = "ai.rag-api-key";
    public static final String AI_TIMEOUT = "ai.timeout-seconds";
    public static final String AI_FALLBACK_TO_LLM = "ai.fallback-to-llm";
    public static final String AI_LLM_BASE_URL = "ai.llm.base-url";
    public static final String AI_LLM_API_KEY = "ai.llm.api-key";
    public static final String AI_LLM_MODEL = "ai.llm.model";
    public static final String AI_LLM_TEMPERATURE = "ai.llm.temperature";
    public static final String AI_LLM_MAX_TOKENS = "ai.llm.max-tokens";
    public static final String AI_MEMORY_MAX_TURNS = "ai.memory-max-turns";

    public static final String AMBIENT_ENABLED = "ambient.enabled";
    public static final String AMBIENT_FLOAT_SECONDS = "ambient.float-seconds";
    public static final String AMBIENT_CHECK_INTERVAL = "ambient.check-interval-seconds";

    public static final String AFK_SECONDS = "afk.seconds";
    public static final String FOLLOW_DEFAULT = "follow.default-enabled";

    public static final String FALLBACK_AS_FOLLOW_DIST = "fallback.armorstand.follow-distance";
    public static final String FALLBACK_AS_TP_DIST = "fallback.armorstand.tp-distance";
    public static final String FALLBACK_AS_HEAD = "fallback.armorstand.head-texture";

    // ---- model（BetterModel 渲染层）----
    public static final String MODEL_PROVIDER = "model.provider";
    public static final String MODEL_BM_ID = "model.bettermodel-id";
    public static final String MODEL_FLOAT_HEIGHT = "model.float-text-height";
    public static final String MODEL_HITBOX_BONES = "model.hitbox-bones";
    public static final String MODEL_ANIMATIONS = "model.animations";
    public static final String MODEL_HITBOX_SCALE = "model.hitbox-scale";
    public static final String MODEL_RENDER_SCALE = "model.render-scale";
    public static final String MODEL_WOLF_TELEPORT_DIST = "model.wolf-teleport-distance";
    public static final String MODEL_RUN_SPEED_THRESHOLD = "model.run-speed-threshold";

    public static final String ATTACK_ENABLED = "attack.enabled";
    public static final String ATTACK_COOLDOWN = "attack.cooldown-seconds";
    public static final String ATTACK_LINES = "attack.lines";
    public static final String ATTACK_KNOCKBACK = "attack.knockback-strength";

    public static final String MOOD_INITIAL = "mood.initial";
    public static final String MOOD_RULES = "mood.rules";
    public static final String MOOD_STYLES = "mood.styles";
    public static final String MOOD_REACTIONS_ENABLED = "mood.reactions.enabled";
    public static final String MOOD_REACTIONS_RULES = "mood.reactions.rules";

    public static final String INTERACTIONS = "interactions";

    public static final String STATUS_DISPLAY = "status.display";
    public static final String STATUS_FORMAT = "status.format";

    public static final String CHAT_MAX_LENGTH = "chat.max-message-length";
    public static final String CHAT_REPLY_DELAY_MIN = "chat.reply-delay-min-ms";
    public static final String CHAT_REPLY_DELAY_MAX = "chat.reply-delay-max-ms";

    public static final String INFO_ENABLED = "info.enabled";
    public static final String INFO_VAULT = "info.vault";
    public static final String INFO_INVENTORY = "info.inventory";
    public static final String INFO_CACHE_SECONDS = "info.cache-seconds";
    public static final String INFO_CUSTOM_PLACEHOLDERS = "info.custom-placeholders";

    // ---- persona.yml（layers） ----
    public static final String LAYERS = "layers";

    // ---- feeding/config.yml ----
    public static final String FEED_ENABLED = "enabled";
    public static final String FEED_MAX = "hunger.max";
    public static final String FEED_INITIAL = "hunger.initial";
    public static final String FEED_NATURAL_AMOUNT = "hunger.natural.amount";
    public static final String FEED_NATURAL_RATE = "hunger.natural.rate";
    public static final String FEED_NATURAL_INTERVAL = "hunger.natural.interval-seconds";
    public static final String FEED_DIALOG_COST = "hunger.dialog-cost";
    public static final String FEED_HUNGRY_THRESHOLD = "hunger.hungry-threshold";
    public static final String FEED_HUNGRY_INTERVAL = "hunger.hungry-interval-seconds";
    public static final String FEED_HUNGRY_LINES = "hunger.hungry-lines";
    public static final String FEED_REFUSE_LINE = "hunger.refuse-line";
    public static final String FEED_FULL_LINE = "hunger.full-line";
    public static final String FEED_CONFIRM_WINDOW = "feeding.confirm-window-seconds";
    public static final String FEED_CONFIRM_LINE = "feeding.confirm-line";
    public static final String FEED_SUCCESS_LINE = "feeding.success-line";
    public static final String FEED_CONSUME_WHEN_FULL = "feeding.consume-when-full";
    public static final String FEED_FULL_FEED_LINE = "feeding.full-feed-line";
}
