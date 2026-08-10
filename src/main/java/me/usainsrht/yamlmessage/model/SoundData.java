package me.usainsrht.yamlmessage.model;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;

/**
 * An immutable, lazily-resolved holder for a single sound configuration
 * parsed from YAML.
 *
 * <p>Raw field values are stored exactly as they appear in the YAML file.
 * The actual Adventure {@link Sound} object is built on demand via
 * {@link #toSound()}; any malformed values are silently discarded at that
 * point, returning {@code null}.
 *
 * <p><b>String (CSV) format:</b>
 * <pre>{@code
 * type[,volume[,pitch[,source[,seed]]]]
 * }</pre>
 * Examples:
 * <ul>
 *   <li>{@code "entity.enderman.death"}</li>
 *   <li>{@code "entity.enderman.death,1.0,2.0"}</li>
 *   <li>{@code "entity.enderman.death,1.0,2.0,master"}</li>
 *   <li>{@code "entity.enderman.death,1.0,2.0,master,21345"}</li>
 * </ul>
 *
 * <p><b>Object (section / map) format keys:</b>
 * <ul>
 *   <li>{@code type} / {@code key} / {@code name} — sound identifier</li>
 *   <li>{@code volume} — float, default {@value #DEFAULT_VOLUME}</li>
 *   <li>{@code pitch}  — float, default {@value #DEFAULT_PITCH}</li>
 *   <li>{@code source} — {@link Sound.Source} name, default {@code MASTER}</li>
 *   <li>{@code seed}   — long, optional</li>
 * </ul>
 */
public record SoundData(
        /** Raw sound identifier (e.g. {@code entity.enderman.death}). */
        @NotNull String key,
        float volume,
        float pitch,
        @NotNull Sound.Source source,
        /** Non-empty only when a seed was explicitly provided. */
        @NotNull OptionalLong seed
) {

    // ── Defaults ─────────────────────────────────────────────────────────────────

    public static final float DEFAULT_VOLUME = 1.0f;
    public static final float DEFAULT_PITCH  = 1.0f;
    public static final Sound.Source DEFAULT_SOURCE = Sound.Source.MASTER;

    // ── Factories ─────────────────────────────────────────────────────────────────

    /**
     * Parses a CSV string of the form
     * {@code type[,volume[,pitch[,source[,seed]]]]}.
     * Missing parts receive their defaults; malformed numbers fall back to
     * defaults without throwing.
     */
    public static @NotNull SoundData fromString(@NotNull String csv) {
        String[] parts = csv.split(",", 5);
        String key     = parts[0].trim();
        float  volume  = parts.length > 1 ? parseFloat(parts[1].trim(), DEFAULT_VOLUME) : DEFAULT_VOLUME;
        float  pitch   = parts.length > 2 ? parseFloat(parts[2].trim(), DEFAULT_PITCH)  : DEFAULT_PITCH;
        Sound.Source source = parts.length > 3 ? parseSource(parts[3].trim()) : DEFAULT_SOURCE;
        OptionalLong seed   = parts.length > 4 ? parseLong(parts[4].trim())   : OptionalLong.empty();
        return new SoundData(key, volume, pitch, source, seed);
    }

    /**
     * Parses a {@link ConfigurationSection} whose keys match the object format.
     *
     * @return {@code null} when no valid sound key can be found.
     */
    public static @Nullable SoundData fromSection(@NotNull ConfigurationSection section) {
        String key = firstString(section, "type", "key", "name");
        if (key == null || key.isBlank()) return null;

        float volume = section.contains("volume")
                ? (float) section.getDouble("volume", DEFAULT_VOLUME) : DEFAULT_VOLUME;
        float pitch  = section.contains("pitch")
                ? (float) section.getDouble("pitch",  DEFAULT_PITCH)  : DEFAULT_PITCH;
        Sound.Source source = section.contains("source")
                ? parseSource(section.getString("source", "MASTER")) : DEFAULT_SOURCE;
        OptionalLong seed = section.contains("seed")
                ? OptionalLong.of(section.getLong("seed")) : OptionalLong.empty();

        return new SoundData(key, volume, pitch, source, seed);
    }

    /**
     * Parses a raw {@link Map} whose keys match the object format.
     *
     * @return {@code null} when no valid sound key can be found.
     */
    public static @Nullable SoundData fromMap(@NotNull Map<?, ?> map) {
        String key = firstStringFromMap(map, "type", "key", "name");
        if (key == null || key.isBlank()) return null;

        float volume = map.containsKey("volume")
                ? toFloat(map.get("volume"), DEFAULT_VOLUME) : DEFAULT_VOLUME;
        float pitch  = map.containsKey("pitch")
                ? toFloat(map.get("pitch"),  DEFAULT_PITCH)  : DEFAULT_PITCH;
        Sound.Source source = map.containsKey("source")
                ? parseSource(String.valueOf(map.get("source"))) : DEFAULT_SOURCE;
        OptionalLong seed = map.containsKey("seed")
                ? toLong(map.get("seed")) : OptionalLong.empty();

        return new SoundData(key, volume, pitch, source, seed);
    }

    // ── Resolution ────────────────────────────────────────────────────────────────

    /**
     * Builds and returns an Adventure {@link Sound} from this data.
     *
     * <p>The sound key is normalised: if no namespace is present, {@code minecraft:}
     * is prepended.  Returns {@code null} (never throws) if the key is blank or
     * syntactically invalid.
     */
    public @Nullable Sound toSound() {
        if (key.isBlank()) return null;
        try {
            Key adventureKey = resolveKey(key);
            Sound.Builder builder = Sound.sound()
                    .type(adventureKey)
                    .source(source)
                    .volume(volume)
                    .pitch(pitch);
            if (seed.isPresent()) {
                builder = builder.seed(seed.getAsLong());
            }
            return builder.build();
        } catch (Exception ignored) {
            return null;
        }
    }

    // ── Internal helpers ─────────────────────────────────────────────────────────

    private static @NotNull Key resolveKey(@NotNull String raw) {
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return normalized.contains(":")
                ? Key.key(normalized)
                : Key.key("minecraft", normalized);
    }

    private static @NotNull Sound.Source parseSource(@Nullable String raw) {
        if (raw == null || raw.isBlank()) return DEFAULT_SOURCE;
        try {
            return Sound.Source.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return DEFAULT_SOURCE;
        }
    }

    private static float parseFloat(@NotNull String s, float def) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    private static @NotNull OptionalLong parseLong(@NotNull String s) {
        try {
            return OptionalLong.of(Long.parseLong(s));
        } catch (NumberFormatException ignored) {
            return OptionalLong.empty();
        }
    }

    private static float toFloat(@Nullable Object value, float def) {
        if (value instanceof Number n) return n.floatValue();
        if (value != null) {
            try { return Float.parseFloat(String.valueOf(value)); }
            catch (NumberFormatException ignored) { /* fall through */ }
        }
        return def;
    }

    private static @NotNull OptionalLong toLong(@Nullable Object value) {
        if (value instanceof Number n) return OptionalLong.of(n.longValue());
        if (value != null) {
            try { return OptionalLong.of(Long.parseLong(String.valueOf(value))); }
            catch (NumberFormatException ignored) { /* fall through */ }
        }
        return OptionalLong.empty();
    }

    private static @Nullable String firstString(
            @NotNull ConfigurationSection section, @NotNull String... keys) {
        for (String k : keys) {
            String val = section.getString(k);
            if (val != null && !val.isBlank()) return val;
        }
        return null;
    }

    private static @Nullable String firstStringFromMap(
            @NotNull Map<?, ?> map, @NotNull String... keys) {
        for (String k : keys) {
            Object val = map.get(k);
            if (val instanceof String s && !s.isBlank()) return s;
        }
        return null;
    }
}
