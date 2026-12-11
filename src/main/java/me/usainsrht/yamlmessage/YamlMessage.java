package me.usainsrht.yamlmessage;

import me.usainsrht.yamlmessage.model.SoundData;
import me.usainsrht.yamlmessage.model.TitleData;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.pointer.Pointered;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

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

    // ── Pre-resolution (parse once) ───────────────────────────────────────────────

    /**
     * Resolves all components of this message once into an immutable
     * {@link ResolvedYamlMessage} that can be dispatched repeatedly without
     * re-parsing MiniMessage markup.
     *
     * @param resolvers Zero or more tag resolvers applied during deserialization.
     * @return A non-null {@link ResolvedYamlMessage}.
     */
    public @NotNull ResolvedYamlMessage resolve(@NotNull TagResolver... resolvers) {
        return resolve((String) null, resolvers);
    }

    /**
     * Resolves all components of this message once into an immutable
     * {@link ResolvedYamlMessage}, prepending {@code chatPrefix} to each chat line.
     *
     * @param chatPrefix MiniMessage prefix to prepend to chat lines, or {@code null} / empty to skip.
     * @param resolvers  Zero or more tag resolvers applied during deserialization.
     * @return A non-null {@link ResolvedYamlMessage}.
     */
    public @NotNull ResolvedYamlMessage resolve(@Nullable String chatPrefix, @NotNull TagResolver... resolvers) {
        return resolveInternal(null, chatPrefix, resolvers);
    }

    /**
     * Resolves all components of this message once against a {@link Pointered} target
     * into an immutable {@link ResolvedYamlMessage}.
     *
     * @param target    The target {@link Pointered} instance for target-aware resolvers.
     * @param resolvers Zero or more tag resolvers applied during deserialization.
     * @return A non-null {@link ResolvedYamlMessage}.
     */
    public @NotNull ResolvedYamlMessage resolve(@NotNull Pointered target, @NotNull TagResolver... resolvers) {
        return resolve(target, null, resolvers);
    }

    /**
     * Resolves all components of this message once against a {@link Pointered} target
     * into an immutable {@link ResolvedYamlMessage}, prepending {@code chatPrefix} to each chat line.
     *
     * @param target     The target {@link Pointered} instance for target-aware resolvers.
     * @param chatPrefix MiniMessage prefix to prepend to chat lines, or {@code null} / empty to skip.
     * @param resolvers  Zero or more tag resolvers applied during deserialization.
     * @return A non-null {@link ResolvedYamlMessage}.
     */
    public @NotNull ResolvedYamlMessage resolve(
            @NotNull Pointered target,
            @Nullable String chatPrefix,
            @NotNull TagResolver... resolvers) {
        Objects.requireNonNull(target, "target must not be null");
        return resolveInternal(target, chatPrefix, resolvers);
    }

    private @NotNull ResolvedYamlMessage resolveInternal(
            @Nullable Pointered target,
            @Nullable String chatPrefix,
            @NotNull TagResolver... resolvers) {

        if (isEmpty()) {
            return ResolvedYamlMessage.empty();
        }

        MiniMessage mm = MiniMessage.miniMessage();

        // Chat
        List<Component> resolvedChat = null;
        if (chat != null && !chat.isEmpty()) {
            boolean hasPrefix = chatPrefix != null && !chatPrefix.isEmpty();
            List<Component> lines = new ArrayList<>(chat.size());
            for (String line : chat) {
                try {
                    String raw = hasPrefix ? chatPrefix + line : line;
                    Component component = target != null
                            ? mm.deserialize(raw, target, resolvers)
                            : mm.deserialize(raw, resolvers);
                    lines.add(component);
                } catch (Exception ignored) { /* malformed markup — skip */ }
            }
            if (!lines.isEmpty()) {
                resolvedChat = List.copyOf(lines);
            }
        }

        // Action bar
        Component resolvedActionbar = null;
        if (actionbar != null) {
            try {
                resolvedActionbar = target != null
                        ? mm.deserialize(actionbar, target, resolvers)
                        : mm.deserialize(actionbar, resolvers);
            } catch (Exception ignored) { }
        }

        // Title
        Title resolvedTitle = null;
        if (title != null) {
            try {
                resolvedTitle = target != null
                        ? title.toTitle(target, resolvers)
                        : title.toTitle(resolvers);
            } catch (Exception ignored) { }
        }

        // Sounds
        List<Sound> resolvedSounds = null;
        if (sounds != null && !sounds.isEmpty()) {
            List<Sound> built = new ArrayList<>(sounds.size());
            for (SoundData data : sounds) {
                try {
                    Sound sound = data.toSound();
                    if (sound != null) built.add(sound);
                } catch (Exception ignored) { /* invalid key — skip */ }
            }
            if (!built.isEmpty()) {
                resolvedSounds = List.copyOf(built);
            }
        }

        return new ResolvedYamlMessage(resolvedChat, resolvedSounds, resolvedActionbar, resolvedTitle);
    }

    // ── Send ──────────────────────────────────────────────────────────────────────

    /**
     * Dispatches all defined components (chat, action bar, title, sounds) to the
     * given {@link Audience}.
     *
     * <p>Resolution (MiniMessage deserialization) happens here, at the time of
     * sending, passing {@code audience} as a {@link Pointered} target so target-aware
     * resolvers work seamlessly.  Callers supply whatever {@link TagResolver}s they
     * need — this library makes no assumptions about which placeholder APIs are in use.
     *
     * <p>Individual failures (e.g. an invalid sound key) are silently swallowed so
     * that a misconfigured entry never prevents the rest of the message from sending.
     *
     * @param audience  The target audience; must not be {@code null}.
     * @param resolvers Zero or more tag resolvers (e.g. MiniPlaceholders, custom).
     */
    public void send(@NotNull Audience audience, @NotNull TagResolver... resolvers) {
        send(audience, null, resolvers);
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
        resolve(audience, chatPrefix, resolvers).send(audience);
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

    /**
     * Parses this message once using {@code resolvers} and sends the exact same
     * resolved components to every non-null {@link Audience} in {@code audiences}.
     *
     * <p>Use {@link #sendEach(Iterable, TagResolver...)} or
     * {@link #sendEach(Iterable, Function, TagResolver...)} when placeholders must
     * be resolved separately per audience.
     *
     * @param audiences The target audiences; must not be {@code null}. Null entries are skipped.
     * @param resolvers Zero or more shared tag resolvers.
     */
    public void send(@NotNull Iterable<? extends Audience> audiences, @NotNull TagResolver... resolvers) {
        send(audiences, null, resolvers);
    }

    /**
     * Parses this message once (with {@code chatPrefix} and {@code resolvers}) and sends
     * the exact same resolved components to every non-null {@link Audience} in {@code audiences}.
     *
     * @param audiences  The target audiences; must not be {@code null}. Null entries are skipped.
     * @param chatPrefix MiniMessage prefix to prepend to chat lines, or {@code null} / empty to skip.
     * @param resolvers  Zero or more shared tag resolvers.
     */
    public void send(
            @NotNull Iterable<? extends Audience> audiences,
            @Nullable String chatPrefix,
            @NotNull TagResolver... resolvers) {

        Objects.requireNonNull(audiences, "audiences must not be null");
        if (isEmpty() || (audiences instanceof Collection<?> c && c.isEmpty())) {
            return;
        }
        resolve(chatPrefix, resolvers).send(audiences);
    }

    /**
     * Resolves and dispatches this message separately for each non-null {@link Audience}
     * in {@code audiences}, passing each audience as a {@link Pointered} target to
     * {@code resolvers}.
     *
     * @param audiences The target audiences; must not be {@code null}. Null entries are skipped.
     * @param resolvers Zero or more tag resolvers (including target-aware resolvers).
     */
    public void sendEach(@NotNull Iterable<? extends Audience> audiences, @NotNull TagResolver... resolvers) {
        sendEach(audiences, (String) null, resolvers);
    }

    /**
     * Resolves and dispatches this message separately for each non-null {@link Audience}
     * in {@code audiences}, prepending {@code chatPrefix} and passing each audience as
     * a {@link Pointered} target to {@code resolvers}.
     *
     * @param audiences  The target audiences; must not be {@code null}. Null entries are skipped.
     * @param chatPrefix MiniMessage prefix to prepend to chat lines, or {@code null} / empty to skip.
     * @param resolvers  Zero or more tag resolvers (including target-aware resolvers).
     */
    public void sendEach(
            @NotNull Iterable<? extends Audience> audiences,
            @Nullable String chatPrefix,
            @NotNull TagResolver... resolvers) {

        Objects.requireNonNull(audiences, "audiences must not be null");
        if (isEmpty()) return;
        for (Audience audience : audiences) {
            if (audience != null) {
                send(audience, chatPrefix, resolvers);
            }
        }
    }

    /**
     * Resolves and dispatches this message separately for each non-null audience in
     * {@code audiences}, building per-audience placeholders via {@code resolverFunction}
     * combined with {@code sharedResolvers}. Per-audience tags take precedence on key collisions.
     *
     * @param audiences        The target audiences; must not be {@code null}. Null entries are skipped.
     * @param resolverFunction Produces a per-audience {@link TagResolver} (may return {@code null}).
     * @param sharedResolvers  Zero or more shared tag resolvers applied to every audience.
     * @param <T>              Audience subtype (e.g. {@link Player}).
     */
    public <T extends Audience> void sendEach(
            @NotNull Iterable<? extends T> audiences,
            @NotNull Function<? super T, ? extends TagResolver> resolverFunction,
            @NotNull TagResolver... sharedResolvers) {
        sendEach(audiences, null, resolverFunction, sharedResolvers);
    }

    /**
     * Resolves and dispatches this message separately for each non-null audience in
     * {@code audiences}, prepending {@code chatPrefix} and building per-audience
     * placeholders via {@code resolverFunction} combined with {@code sharedResolvers}.
     * Per-audience tags take precedence on key collisions.
     *
     * @param audiences        The target audiences; must not be {@code null}. Null entries are skipped.
     * @param chatPrefix       MiniMessage prefix to prepend to chat lines, or {@code null} / empty to skip.
     * @param resolverFunction Produces a per-audience {@link TagResolver} (may return {@code null}).
     * @param sharedResolvers  Zero or more shared tag resolvers applied to every audience.
     * @param <T>              Audience subtype (e.g. {@link Player}).
     */
    public <T extends Audience> void sendEach(
            @NotNull Iterable<? extends T> audiences,
            @Nullable String chatPrefix,
            @NotNull Function<? super T, ? extends TagResolver> resolverFunction,
            @NotNull TagResolver... sharedResolvers) {

        Objects.requireNonNull(audiences, "audiences must not be null");
        Objects.requireNonNull(resolverFunction, "resolverFunction must not be null");
        if (isEmpty()) return;

        for (T audience : audiences) {
            if (audience == null) continue;
            TagResolver perAudience = resolverFunction.apply(audience);
            send((Audience) audience, chatPrefix, combineResolvers(perAudience, sharedResolvers));
        }
    }

    private static @NotNull TagResolver[] combineResolvers(
            @Nullable TagResolver primary,
            @NotNull TagResolver... sharedResolvers) {
        if (sharedResolvers == null || sharedResolvers.length == 0) {
            return primary != null ? new TagResolver[]{ primary } : new TagResolver[0];
        }
        TagResolver.Builder builder = TagResolver.builder();
        for (TagResolver shared : sharedResolvers) {
            if (shared != null) {
                builder.resolver(shared);
            }
        }
        if (primary != null) {
            builder.resolver(primary);
        }
        return new TagResolver[]{ builder.build() };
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
