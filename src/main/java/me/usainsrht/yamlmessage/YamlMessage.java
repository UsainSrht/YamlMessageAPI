package me.usainsrht.yamlmessage;

import me.usainsrht.yamlmessage.model.SoundData;
import me.usainsrht.yamlmessage.model.TitleData;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An immutable, lazily-resolved message payload that can carry any combination
 * of chat lines, sounds, an action bar, and a title — any of which may be absent.
 *
 * <p><b>Lazy resolution:</b> all string fields (chat, action bar) are stored as raw
 * MiniMessage markup.  They are only deserialized into Adventure {@link Component}s
 * at the moment a {@code send} method (or an explicit component accessor) is called.
 * This lets callers inject {@link TagResolver}s (e.g. from MiniPlaceholders or any
 * custom placeholder engine) without any coupling to a specific framework.
 *
 * <h2>Supported YAML structures</h2>
 *
 * <h3>Root-level shorthand — plain string</h3>
 * <pre>{@code
 * my-msg: "Hello <player>!"
 * }</pre>
 *
 * <h3>Root-level shorthand — list of strings</h3>
 * <pre>{@code
 * my-msg:
 *   - "<red>line 1"
 *   - "<green>line 2"
 * }</pre>
 *
 * <h3>Full object</h3>
 * <pre>{@code
 * my-msg:
 *   chat:
 *     - "<red>hi"
 *   actionbar: "<blue>yea"
 *   sound: "entity.enderman.death,1.0,2.0,master"
 *   title:
 *     title: "yyyy"
 *     subtitle: "aaa"
 *     fade-in: 10
 *     stay: 50
 *     out: 10
 * }</pre>
 *
 * <p>See {@link #parse(Object)} for the complete set of accepted structures.
 */
public final class YamlMessage {

    // ── Fields ────────────────────────────────────────────────────────────────────

    /** Raw MiniMessage strings (never null after construction, list may be empty). */
    private final @Nullable List<String>    chat;
    /** Parsed, unresolved sound data. */
    private final @Nullable List<SoundData> sounds;
    /** Raw MiniMessage string for the action bar. */
    private final @Nullable String          actionbar;
    /** Parsed, unresolved title data. */
    private final @Nullable TitleData       title;

    // ── Constructor ───────────────────────────────────────────────────────────────

    private YamlMessage(
            @Nullable List<String>    chat,
            @Nullable List<SoundData> sounds,
            @Nullable String          actionbar,
            @Nullable TitleData       title) {
        this.chat      = chat;
        this.sounds    = sounds;
        this.actionbar = actionbar;
        this.title     = title;
    }

    // ── Static factories ──────────────────────────────────────────────────────────

    /**
     * Returns a completely empty {@link YamlMessage} (all fields absent).
     * {@link #isEmpty()} returns {@code true} on this instance.
     */
    public static @NotNull YamlMessage empty() {
        return new YamlMessage(null, null, null, null);
    }

    /**
     * Convenience factory that produces a message containing a single chat line.
     *
     * @param miniMessageLine Raw MiniMessage string.
     */
    public static @NotNull YamlMessage chat(@NotNull String miniMessageLine) {
        return new YamlMessage(List.of(miniMessageLine), null, null, null);
    }

    /**
     * Parses a raw YAML value into a {@link YamlMessage}.
     *
     * <p>The type of {@code raw} determines the parsing strategy:
     * <ul>
     *   <li>{@code null}                    → {@link #empty()}</li>
     *   <li>{@link String}                  → single chat line</li>
     *   <li>{@link List}                    → list of chat lines (non-strings converted via {@code toString()})</li>
     *   <li>{@link ConfigurationSection}    → full object parse</li>
     *   <li>{@link Map}                     → full object parse (e.g. from {@code MemorySection.getValues()})</li>
     *   <li>Anything else                   → {@code String.valueOf(raw)} → single chat line</li>
     * </ul>
     *
     * <p>This method never throws; any malformed field is silently ignored.
     *
     * @param raw The raw object obtained from Bukkit's configuration API,
     *            typically via {@link ConfigurationSection#get(String)}.
     * @return A non-null {@link YamlMessage} (possibly {@link #empty()}).
     */
    public static @NotNull YamlMessage parse(@Nullable Object raw) {
        if (raw == null)                         return empty();
        if (raw instanceof String s)             return chat(s);
        if (raw instanceof List<?> list)         return fromRawList(list);
        if (raw instanceof ConfigurationSection s) return fromSection(s);
        if (raw instanceof Map<?, ?> map)        return fromMap(map);
        return chat(String.valueOf(raw));
    }

    // ── Accessors ─────────────────────────────────────────────────────────────────

    /**
     * Returns the raw MiniMessage chat lines, or {@code null} if absent.
     * The list is unmodifiable.
     */
    public @Nullable @Unmodifiable List<String> chat() {
        return chat == null ? null : Collections.unmodifiableList(chat);
    }

    /**
     * Returns the parsed (but unresolved) sound data, or {@code null} if absent.
     * The list is unmodifiable.
     */
    public @Nullable @Unmodifiable List<SoundData> sounds() {
        return sounds == null ? null : Collections.unmodifiableList(sounds);
    }

    /**
     * Returns the raw MiniMessage action-bar string, or {@code null} if absent.
     */
    public @Nullable String actionbar() {
        return actionbar;
    }

    /**
     * Returns the parsed (but unresolved) title data, or {@code null} if absent.
     */
    public @Nullable TitleData title() {
        return title;
    }

    /**
     * Returns {@code true} when every component is absent or empty; i.e. sending
     * this message to an audience would be a no-op.
     */
    public boolean isEmpty() {
        return (chat == null || chat.isEmpty())
                && (sounds == null || sounds.isEmpty())
                && actionbar == null
                && title == null;
    }

    // ── Component accessors (eager resolution) ────────────────────────────────────

    /**
     * Deserializes the first chat line into an Adventure {@link Component}.
     * Returns {@link Component#empty()} when no chat lines are present.
     *
     * @param resolvers Optional tag resolvers applied during deserialization.
     */
    public @NotNull Component firstChatComponent(@NotNull TagResolver... resolvers) {
        if (chat == null || chat.isEmpty()) return Component.empty();
        return MiniMessage.miniMessage().deserialize(chat.getFirst(), resolvers);
    }

    /**
     * Deserializes all chat lines into a list of Adventure {@link Component}s.
     * Returns an empty list when no chat lines are present.
     *
     * @param resolvers Optional tag resolvers applied during deserialization.
     */
    public @NotNull List<Component> chatComponents(@NotNull TagResolver... resolvers) {
        if (chat == null || chat.isEmpty()) return List.of();
        MiniMessage mm = MiniMessage.miniMessage();
        List<Component> out = new ArrayList<>(chat.size());
        for (String line : chat) {
            out.add(mm.deserialize(line, resolvers));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Deserializes the action-bar string into an Adventure {@link Component}.
     * Returns {@link Component#empty()} when no action bar is set.
     *
     * @param resolvers Optional tag resolvers applied during deserialization.
     */
    public @NotNull Component actionbarComponent(@NotNull TagResolver... resolvers) {
        if (actionbar == null) return Component.empty();
        return MiniMessage.miniMessage().deserialize(actionbar, resolvers);
    }

    // ── Send ──────────────────────────────────────────────────────────────────────

    /**
     * Dispatches all defined components (chat, action bar, title, sounds) to the
     * given {@link Audience}.
     *
     * <p>Resolution (MiniMessage deserialization) happens here, at the time of
     * sending.  Callers supply whatever {@link TagResolver}s they need — this
     * library makes no assumptions about which placeholder APIs are in use.
     *
     * <p>Individual failures (e.g. an invalid sound key) are silently swallowed so
     * that a misconfigured entry never prevents the rest of the message from sending.
     *
     * @param audience  The target audience; must not be {@code null}.
     * @param resolvers Zero or more tag resolvers (e.g. MiniPlaceholders, custom).
     */
    public void send(@NotNull Audience audience, @NotNull TagResolver... resolvers) {
        Objects.requireNonNull(audience, "audience must not be null");
        MiniMessage mm = MiniMessage.miniMessage();

        // Chat
        if (chat != null) {
            for (String line : chat) {
                try {
                    audience.sendMessage(mm.deserialize(line, resolvers));
                } catch (Exception ignored) { /* malformed markup — skip */ }
            }
        }

        // Action bar
        if (actionbar != null) {
            try {
                audience.sendActionBar(mm.deserialize(actionbar, resolvers));
            } catch (Exception ignored) { }
        }

        // Title
        if (title != null) {
            try {
                audience.showTitle(title.toTitle(resolvers));
            } catch (Exception ignored) { }
        }

        // Sounds
        if (sounds != null) {
            for (SoundData data : sounds) {
                try {
                    Sound sound = data.toSound();
                    if (sound != null) audience.playSound(sound);
                } catch (Exception ignored) { /* invalid key — skip */ }
            }
        }
    }

    /**
     * Dispatches this message to the given {@link OfflinePlayer}.
     *
     * <p>If the player is not currently online, this call is a silent no-op —
     * messages cannot be delivered to offline players, and no exception is thrown.
     *
     * @param offlinePlayer The target player; must not be {@code null}.
     * @param resolvers     Zero or more tag resolvers.
     */
    public void send(@NotNull OfflinePlayer offlinePlayer, @NotNull TagResolver... resolvers) {
        Objects.requireNonNull(offlinePlayer, "offlinePlayer must not be null");
        Player player = offlinePlayer.getPlayer();
        if (player != null) {
            send((Audience) player, resolvers);
        }
    }

    /**
     * Dispatches this message to the given {@link Audience} with a prefix string
     * prepended to every chat line.  The prefix is treated as raw MiniMessage markup
     * and is concatenated with each line before deserialization.
     *
     * @param audience    The target audience; must not be {@code null}.
     * @param chatPrefix  MiniMessage prefix to prepend, or {@code null} / blank to skip.
     * @param resolvers   Zero or more tag resolvers.
     */
    public void send(
            @NotNull Audience audience,
            @Nullable String chatPrefix,
            @NotNull TagResolver... resolvers) {

        Objects.requireNonNull(audience, "audience must not be null");
        MiniMessage mm = MiniMessage.miniMessage();

        // Chat (with optional prefix)
        if (chat != null) {
            boolean hasPrefix = chatPrefix != null && !chatPrefix.isEmpty();
            for (String line : chat) {
                try {
                    String raw = hasPrefix ? chatPrefix + line : line;
                    audience.sendMessage(mm.deserialize(raw, resolvers));
                } catch (Exception ignored) { }
            }
        }

        // Delegate remaining components through the prefix-less send
        if (actionbar != null) {
            try {
                audience.sendActionBar(mm.deserialize(actionbar, resolvers));
            } catch (Exception ignored) { }
        }
        if (title != null) {
            try {
                audience.showTitle(title.toTitle(resolvers));
            } catch (Exception ignored) { }
        }
        if (sounds != null) {
            for (SoundData data : sounds) {
                try {
                    Sound sound = data.toSound();
                    if (sound != null) audience.playSound(sound);
                } catch (Exception ignored) { }
            }
        }
    }

    /**
     * Dispatches this message to the given {@link OfflinePlayer} with a chat prefix.
     *
     * <p>Silent no-op if the player is offline.
     *
     * @param offlinePlayer The target player; must not be {@code null}.
     * @param chatPrefix    MiniMessage prefix to prepend, or {@code null} to skip.
     * @param resolvers     Zero or more tag resolvers.
     */
    public void send(
            @NotNull OfflinePlayer offlinePlayer,
            @Nullable String chatPrefix,
            @NotNull TagResolver... resolvers) {

        Objects.requireNonNull(offlinePlayer, "offlinePlayer must not be null");
        Player player = offlinePlayer.getPlayer();
        if (player != null) {
            send((Audience) player, chatPrefix, resolvers);
        }
    }

    // ── toString ──────────────────────────────────────────────────────────────────

    @Override
    public @NotNull String toString() {
        return "YamlMessage{chat=" + chat
                + ", sounds=" + sounds
                + ", actionbar='" + actionbar + '\''
                + ", title=" + title + '}';
    }

    // ═════════════════════════════════════════════════════════════════════════════
    // Internal parsing engine
    // ═════════════════════════════════════════════════════════════════════════════

    /** Root: raw List → list of chat lines. */
    private static @NotNull YamlMessage fromRawList(@NotNull List<?> list) {
        List<String> lines = new ArrayList<>(list.size());
        for (Object entry : list) {
            if (entry != null) lines.add(String.valueOf(entry));
        }
        return new YamlMessage(lines.isEmpty() ? null : List.copyOf(lines), null, null, null);
    }

    /** Root: ConfigurationSection → full object parse. */
    private static @NotNull YamlMessage fromSection(@NotNull ConfigurationSection section) {
        // ── Chat ─────────────────────────────────────────────────────────────────
        List<String> chat = readStringList(section, "chat");
        if (chat == null) chat = readStringList(section, "chats");

        // ── Sounds ───────────────────────────────────────────────────────────────
        List<SoundData> sounds = parseSounds(section.get("sound"));
        if (sounds == null)    sounds = parseSounds(section.get("sounds"));

        // ── Action bar ───────────────────────────────────────────────────────────
        String actionbar = section.getString("actionbar");
        if (actionbar == null) actionbar = section.getString("action-bar");

        // ── Title ────────────────────────────────────────────────────────────────
        TitleData title = TitleData.parse(section.get("title"));

        return new YamlMessage(chat, sounds, actionbar, title);
    }

    /** Root: Map → full object parse (e.g. from MemorySection.getValues(false)). */
    private static @NotNull YamlMessage fromMap(@NotNull Map<?, ?> map) {
        // ── Chat ─────────────────────────────────────────────────────────────────
        List<String> chat = readStringListFromMap(map, "chat");
        if (chat == null) chat = readStringListFromMap(map, "chats");

        // ── Sounds ───────────────────────────────────────────────────────────────
        List<SoundData> sounds = parseSounds(map.get("sound"));
        if (sounds == null)    sounds = parseSounds(map.get("sounds"));

        // ── Action bar ───────────────────────────────────────────────────────────
        Object abRaw = map.get("actionbar");
        if (abRaw == null) abRaw = map.get("action-bar");
        String actionbar = abRaw != null ? String.valueOf(abRaw) : null;

        // ── Title ────────────────────────────────────────────────────────────────
        TitleData title = TitleData.parse(map.get("title"));

        return new YamlMessage(chat, sounds, actionbar, title);
    }

    // ── String-list helpers ───────────────────────────────────────────────────────

    /**
     * Reads a string or list of strings from a {@link ConfigurationSection} key.
     * Returns {@code null} when the key is absent.
     */
    private static @Nullable List<String> readStringList(
            @NotNull ConfigurationSection section, @NotNull String key) {
        if (!section.contains(key)) return null;
        if (section.isList(key)) {
            List<String> list = section.getStringList(key);
            return list.isEmpty() ? List.of() : List.copyOf(list);
        }
        String single = section.getString(key);
        return single != null ? List.of(single) : null;
    }

    /**
     * Reads a string or list of strings from a {@link Map} key.
     * Returns {@code null} when the key is absent.
     */
    @SuppressWarnings("unchecked")
    private static @Nullable List<String> readStringListFromMap(
            @NotNull Map<?, ?> map, @NotNull String key) {
        Object raw = map.get(key);
        if (raw == null) return null;
        if (raw instanceof String s) return List.of(s);
        if (raw instanceof List<?> list) {
            List<String> out = new ArrayList<>(list.size());
            for (Object o : list) {
                if (o != null) out.add(String.valueOf(o));
            }
            return out.isEmpty() ? List.of() : List.copyOf(out);
        }
        return List.of(String.valueOf(raw));
    }

    // ── Sound parsing ─────────────────────────────────────────────────────────────

    /**
     * Dispatches sound parsing to the appropriate handler based on the runtime type
     * of {@code raw}.
     *
     * @return A non-empty, unmodifiable list of {@link SoundData}, or {@code null}
     *         when {@code raw} is {@code null} or cannot be interpreted as a sound.
     */
    @Nullable
    private static List<SoundData> parseSounds(@Nullable Object raw) {
        if (raw == null) return null;

        // String shorthand → single CSV entry
        if (raw instanceof String s) {
            return s.isBlank() ? null : List.of(SoundData.fromString(s));
        }

        // List → iterate elements; each may be a string, map, or section
        if (raw instanceof List<?> list) {
            return parseSoundList(list);
        }

        // Single object section
        if (raw instanceof ConfigurationSection section) {
            SoundData data = SoundData.fromSection(section);
            return data != null ? List.of(data) : null;
        }

        // Single object map
        if (raw instanceof Map<?, ?> map) {
            SoundData data = SoundData.fromMap(map);
            return data != null ? List.of(data) : null;
        }

        return null;
    }

    /** Iterates a list whose entries may each be a String, Map, or ConfigurationSection. */
    private static @Nullable List<SoundData> parseSoundList(@NotNull List<?> list) {
        List<SoundData> out = new ArrayList<>(list.size());
        for (Object entry : list) {
            if (entry instanceof String s) {
                if (!s.isBlank()) out.add(SoundData.fromString(s));
            } else if (entry instanceof ConfigurationSection section) {
                SoundData data = SoundData.fromSection(section);
                if (data != null) out.add(data);
            } else if (entry instanceof Map<?, ?> map) {
                SoundData data = SoundData.fromMap(map);
                if (data != null) out.add(data);
            } else if (entry != null) {
                // Fallback: treat as a bare sound key
                String fallback = String.valueOf(entry).trim();
                if (!fallback.isBlank()) out.add(SoundData.fromString(fallback));
            }
        }
        return out.isEmpty() ? null : List.copyOf(out);
    }
}
