package me.usainsrht.yamlmessage.model;

import net.kyori.adventure.pointer.Pointered;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/**
 * An immutable, lazily-resolved holder for a title configuration parsed from YAML.
 *
 * <p>Both {@link #title()} and {@link #subtitle()} store <em>raw MiniMessage strings</em>.
 * They are never deserialized during parsing — deserialization only occurs inside
 * {@link #toTitle(TagResolver...)}, which lets callers supply {@link TagResolver}s
 * (e.g. MiniPlaceholders, custom resolvers) at dispatch time.
 *
 * <p>Times are stored in <em>ticks</em> (1 tick = 50 ms).
 *
 * <h2>YAML — string shorthand</h2>
 * <pre>{@code
 * title: "<red>!!!!!"
 * }</pre>
 * Sets only the main title; subtitle is absent, times are defaults.
 *
 * <h2>YAML — flat object</h2>
 * <pre>{@code
 * title:
 *   title: "yyyy"
 *   subtitle: "aaa"
 *   fadein: 10
 *   stay: 50
 *   out: 10
 * }</pre>
 * Aliases accepted: {@code fadein} / {@code fade-in}; {@code out} / {@code fadeout}
 * / {@code fade-out}.
 *
 * <h2>YAML — nested fade section</h2>
 * <pre>{@code
 * title:
 *   title: "yyyy"
 *   fade:
 *     in: 10
 *     stay: 50
 *     out: 10
 * }</pre>
 */
public record TitleData(
        /** Raw MiniMessage string for the main title, or {@code null}. */
        @Nullable String title,
        /** Raw MiniMessage string for the subtitle, or {@code null}. */
        @Nullable String subtitle,
        /** Fade-in duration in ticks. */
        int fadeIn,
        /** Stay duration in ticks. */
        int stay,
        /** Fade-out duration in ticks. */
        int fadeOut
) {

    // ── Defaults ─────────────────────────────────────────────────────────────────

    public static final int DEFAULT_FADE_IN  = 10;
    public static final int DEFAULT_STAY     = 40;
    public static final int DEFAULT_FADE_OUT = 10;

    // ── Factory ───────────────────────────────────────────────────────────────────

    /**
     * Parses a raw YAML object into a {@link TitleData}.
     *
     * @param raw May be {@link String}, {@link ConfigurationSection},
     *            {@link Map}, or any other type (converted via
     *            {@link String#valueOf(Object)}).
     * @return A {@link TitleData} instance, or {@code null} when {@code raw} is
     *         {@code null} or yields no useful title/subtitle text.
     */
    public static @Nullable TitleData parse(@Nullable Object raw) {
        if (raw == null) return null;

        if (raw instanceof String s) {
            return s.isBlank() ? null
                    : new TitleData(s, null, DEFAULT_FADE_IN, DEFAULT_STAY, DEFAULT_FADE_OUT);
        }
        if (raw instanceof ConfigurationSection section) {
            return fromSection(section);
        }
        if (raw instanceof Map<?, ?> map) {
            return fromMap(map);
        }
        // Fallback: treat the raw value's string representation as the main title
        String fallback = String.valueOf(raw);
        return fallback.isBlank() ? null
                : new TitleData(fallback, null, DEFAULT_FADE_IN, DEFAULT_STAY, DEFAULT_FADE_OUT);
    }

    // ── Resolution ────────────────────────────────────────────────────────────────

    /**
     * Resolves the stored raw MiniMessage strings into an Adventure {@link Title}.
     *
     * <p>Callers may pass any number of {@link TagResolver}s (e.g. produced by
     * MiniPlaceholders or a custom placeholder framework) — this API remains
     * agnostic about which resolvers are used.
     *
     * @param resolvers Zero or more tag resolvers to use during deserialization.
     * @return A fully-constructed Adventure {@link Title}.
     */
    public @NotNull Title toTitle(@NotNull TagResolver... resolvers) {
        return toTitleInternal(null, resolvers);
    }

    /**
     * Resolves the stored raw MiniMessage strings into an Adventure {@link Title}
     * using the given {@link Pointered} target for target-aware tag resolvers.
     *
     * @param target    The target {@link Pointered} instance; must not be {@code null}.
     * @param resolvers Zero or more tag resolvers to use during deserialization.
     * @return A fully-constructed Adventure {@link Title}.
     */
    public @NotNull Title toTitle(@NotNull Pointered target, @NotNull TagResolver... resolvers) {
        Objects.requireNonNull(target, "target must not be null");
        return toTitleInternal(target, resolvers);
    }

    private @NotNull Title toTitleInternal(@Nullable Pointered target, @NotNull TagResolver... resolvers) {
        MiniMessage mm = MiniMessage.miniMessage();
        Component titleComp = (title != null)
                ? (target != null ? mm.deserialize(title, target, resolvers) : mm.deserialize(title, resolvers))
                : Component.empty();
        Component subtitleComp = (subtitle != null)
                ? (target != null ? mm.deserialize(subtitle, target, resolvers) : mm.deserialize(subtitle, resolvers))
                : Component.empty();
        Title.Times times = Title.Times.times(
                Duration.ofMillis(fadeIn  * 50L),
                Duration.ofMillis(stay    * 50L),
                Duration.ofMillis(fadeOut * 50L)
        );
        return Title.title(titleComp, subtitleComp, times);
    }

    // ── Private section/map parsers ───────────────────────────────────────────────

    private static @Nullable TitleData fromSection(@NotNull ConfigurationSection section) {
        String title    = section.getString("title",    section.getString("main"));
        String subtitle = section.getString("subtitle", section.getString("sub"));
        if (title == null && subtitle == null) return null;

        // Prefer a nested `fade:` section over flat keys
        ConfigurationSection fadeSec = section.getConfigurationSection("fade");
        int fadeIn, stay, fadeOut;
        if (fadeSec != null) {
            fadeIn  = fadeSec.getInt("in",   DEFAULT_FADE_IN);
            stay    = fadeSec.getInt("stay",  DEFAULT_STAY);
            fadeOut = fadeSec.getInt("out",   DEFAULT_FADE_OUT);
        } else {
            fadeIn  = section.getInt("fadein",
                        section.getInt("fade-in",  DEFAULT_FADE_IN));
            stay    = section.getInt("stay",        DEFAULT_STAY);
            fadeOut = section.getInt("fadeout",
                        section.getInt("fade-out",
                          section.getInt("out",     DEFAULT_FADE_OUT)));
        }
        return new TitleData(title, subtitle, fadeIn, stay, fadeOut);
    }

    private static @Nullable TitleData fromMap(@NotNull Map<?, ?> map) {
        String title    = firstStringFromMap(map, "title", "main");
        String subtitle = firstStringFromMap(map, "subtitle", "sub");
        if (title == null && subtitle == null) return null;

        // Nested `fade:` map takes priority
        Object fadeRaw = map.get("fade");
        int fadeIn, stay, fadeOut;
        if (fadeRaw instanceof Map<?, ?> fadeMap) {
            fadeIn  = toInt(fadeMap.get("in"),   DEFAULT_FADE_IN);
            stay    = toInt(fadeMap.get("stay"),  DEFAULT_STAY);
            fadeOut = toInt(fadeMap.get("out"),   DEFAULT_FADE_OUT);
        } else {
            fadeIn  = firstInt(map, DEFAULT_FADE_IN,  "fadein", "fade-in");
            stay    = toInt(map.get("stay"),           DEFAULT_STAY);
            fadeOut = firstInt(map, DEFAULT_FADE_OUT,  "fadeout", "fade-out", "out");
        }
        return new TitleData(title, subtitle, fadeIn, stay, fadeOut);
    }

    // ── Utility ───────────────────────────────────────────────────────────────────

    private static @Nullable String firstStringFromMap(
            @NotNull Map<?, ?> map, @NotNull String... keys) {
        for (String k : keys) {
            Object val = map.get(k);
            if (val instanceof String s && !s.isBlank()) return s;
        }
        return null;
    }

    private static int firstInt(
            @NotNull Map<?, ?> map, int def, @NotNull String... keys) {
        for (String k : keys) {
            Object val = map.get(k);
            if (val != null) return toInt(val, def);
        }
        return def;
    }

    private static int toInt(@Nullable Object value, int def) {
        if (value instanceof Number n) return n.intValue();
        if (value != null) {
            try { return Integer.parseInt(String.valueOf(value).trim()); }
            catch (NumberFormatException ignored) { /* fall through */ }
        }
        return def;
    }
}
