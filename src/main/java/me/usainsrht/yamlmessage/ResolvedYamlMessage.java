package me.usainsrht.yamlmessage;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Objects;

/**
 * An immutable, pre-resolved message payload containing Adventure {@link Component}s,
 * {@link Title}, and {@link Sound}s ready to be dispatched without re-parsing MiniMessage markup.
 *
 * <p>Instances are created via {@link YamlMessage#resolve(net.kyori.adventure.text.minimessage.tag.resolver.TagResolver...)}.
 * Dispatches are fail-safe: individual component delivery failures are silently swallowed.
 */
public final class ResolvedYamlMessage {

    private static final ResolvedYamlMessage EMPTY = new ResolvedYamlMessage(null, null, null, null);

    private final @Nullable List<Component> chat;
    private final @Nullable List<Sound>     sounds;
    private final @Nullable Component       actionbar;
    private final @Nullable Title           title;

    ResolvedYamlMessage(
            @Nullable List<Component> chat,
            @Nullable List<Sound>     sounds,
            @Nullable Component       actionbar,
            @Nullable Title           title) {
        this.chat      = (chat == null || chat.isEmpty()) ? null : List.copyOf(chat);
        this.sounds    = (sounds == null || sounds.isEmpty()) ? null : List.copyOf(sounds);
        this.actionbar = actionbar;
        this.title     = title;
    }

    /**
     * Returns an empty {@link ResolvedYamlMessage} whose {@link #isEmpty()} returns {@code true}.
     */
    public static @NotNull ResolvedYamlMessage empty() {
        return EMPTY;
    }

    /**
     * Returns the resolved chat components, or {@code null} if absent.
     * The returned list is unmodifiable.
     */
    public @Nullable @Unmodifiable List<Component> chat() {
        return chat;
    }

    /**
     * Returns the resolved Adventure sounds, or {@code null} if absent.
     * The returned list is unmodifiable.
     */
    public @Nullable @Unmodifiable List<Sound> sounds() {
        return sounds;
    }

    /**
     * Returns the resolved action-bar component, or {@code null} if absent.
     */
    public @Nullable Component actionbar() {
        return actionbar;
    }

    /**
     * Returns the resolved Adventure title, or {@code null} if absent.
     */
    public @Nullable Title title() {
        return title;
    }

    /**
     * Returns {@code true} when every component is absent or empty; i.e. sending
     * this message would be a no-op.
     */
    public boolean isEmpty() {
        return (chat == null || chat.isEmpty())
                && (sounds == null || sounds.isEmpty())
                && actionbar == null
                && title == null;
    }

    /**
     * Dispatches all resolved components to the given {@link Audience}.
     *
     * @param audience The target audience; must not be {@code null}.
     */
    public void send(@NotNull Audience audience) {
        Objects.requireNonNull(audience, "audience must not be null");

        if (chat != null) {
            for (Component line : chat) {
                try {
                    audience.sendMessage(line);
                } catch (Exception ignored) { }
            }
        }

        if (actionbar != null) {
            try {
                audience.sendActionBar(actionbar);
            } catch (Exception ignored) { }
        }

        if (title != null) {
            try {
                audience.showTitle(title);
            } catch (Exception ignored) { }
        }

        if (sounds != null) {
            for (Sound sound : sounds) {
                try {
                    audience.playSound(sound);
                } catch (Exception ignored) { }
            }
        }
    }

    /**
     * Dispatches all resolved components to the given {@link OfflinePlayer}.
     *
     * <p>Silent no-op if the player is offline.
     *
     * @param offlinePlayer The target player; must not be {@code null}.
     */
    public void send(@NotNull OfflinePlayer offlinePlayer) {
        Objects.requireNonNull(offlinePlayer, "offlinePlayer must not be null");
        Player player = offlinePlayer.getPlayer();
        if (player != null) {
            send((Audience) player);
        }
    }

    /**
     * Dispatches all resolved components to every non-null {@link Audience} in {@code audiences}.
     *
     * @param audiences The target audiences; must not be {@code null}. Null entries are skipped.
     */
    public void send(@NotNull Iterable<? extends Audience> audiences) {
        Objects.requireNonNull(audiences, "audiences must not be null");
        if (isEmpty()) return;
        for (Audience audience : audiences) {
            if (audience != null) {
                send(audience);
            }
        }
    }

    @Override
    public @NotNull String toString() {
        return "ResolvedYamlMessage{chat=" + chat
                + ", sounds=" + sounds
                + ", actionbar=" + actionbar
                + ", title=" + title + '}';
    }
}
