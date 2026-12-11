package me.usainsrht.yamlmessage;

import me.usainsrht.yamlmessage.model.SoundData;
import me.usainsrht.yamlmessage.model.TitleData;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.pointer.Pointer;
import net.kyori.adventure.pointer.Pointers;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class YamlMessageTest {

    @Test
    @DisplayName("Empty message parsing and detection")
    void testEmptyMessage() {
        YamlMessage empty = YamlMessage.empty();
        assertTrue(empty.isEmpty());
        assertNull(empty.chat());
        assertNull(empty.sounds());
        assertNull(empty.actionbar());
        assertNull(empty.title());

        YamlMessage parsedNull = YamlMessage.parse(null);
        assertTrue(parsedNull.isEmpty());
    }

    @Test
    @DisplayName("Parse simple string shorthand as chat")
    void testParseStringShorthand() {
        String input = "<gradient:red:gold>Hello World!</gradient>";
        YamlMessage msg = YamlMessage.parse(input);

        assertFalse(msg.isEmpty());
        assertNotNull(msg.chat());
        assertNull(msg.actionbar());
        assertNull(msg.title());
        assertNull(msg.sounds());

        assertEquals(1, msg.chat().size());
        assertEquals(input, msg.chat().get(0));

        List<Component> components = msg.chatComponents();
        assertEquals(1, components.size());
    }

    @Test
    @DisplayName("Parse string list shorthand as multi-line chat")
    void testParseListShorthand() {
        List<String> input = List.of("<red>Line 1", "<green>Line 2", "<blue>Line 3");
        YamlMessage msg = YamlMessage.parse(input);

        assertFalse(msg.isEmpty());
        assertNotNull(msg.chat());
        assertEquals(3, msg.chat().size());
        assertEquals("<red>Line 1", msg.chat().get(0));
        assertEquals("<green>Line 2", msg.chat().get(1));
        assertEquals("<blue>Line 3", msg.chat().get(2));
    }

    @Test
    @DisplayName("Parse full multi-component map structure")
    void testParseFullMap() {
        Map<String, Object> map = Map.of(
                "chat", List.of("<gold>Welcome!</gold>", "<gray>Enjoy your stay.</gray>"),
                "actionbar", "<green>Active Boost: 2x XP</green>",
                "sound", "entity.player.levelup,1.0,1.2,master",
                "title", Map.of(
                        "title", "<bold>QUEST COMPLETE</bold>",
                        "subtitle", "<yellow>+500 Coins</yellow>",
                        "fade-in", 10,
                        "stay", 40,
                        "fade-out", 10
                )
        );

        YamlMessage msg = YamlMessage.parse(map);

        assertFalse(msg.isEmpty());
        assertNotNull(msg.chat());
        assertNotNull(msg.actionbar());
        assertNotNull(msg.sounds());
        assertNotNull(msg.title());

        assertEquals(2, msg.chat().size());
        assertEquals("<green>Active Boost: 2x XP</green>", msg.actionbar());

        List<SoundData> sounds = msg.sounds();
        assertEquals(1, sounds.size());
        assertEquals("entity.player.levelup", sounds.get(0).key());
        assertEquals(1.0f, sounds.get(0).volume());
        assertEquals(1.2f, sounds.get(0).pitch());
        assertEquals(Sound.Source.MASTER, sounds.get(0).source());

        TitleData title = msg.title();
        assertNotNull(title);
        assertEquals("<bold>QUEST COMPLETE</bold>", title.title());
        assertEquals("<yellow>+500 Coins</yellow>", title.subtitle());
        assertEquals(10, title.fadeIn());
        assertEquals(40, title.stay());
        assertEquals(10, title.fadeOut());
    }

    @Test
    @DisplayName("Fail-safe behavior on malformed inputs")
    void testFailSafeParsing() {
        assertDoesNotThrow(() -> YamlMessage.parse(12345));
        assertDoesNotThrow(() -> YamlMessage.parse(List.of()));
        assertDoesNotThrow(() -> YamlMessage.parse(Map.of("invalid_key", "value")));

        YamlMessage msgNull = YamlMessage.parse(null);
        assertTrue(msgNull.isEmpty());

        YamlMessage msgEmptyList = YamlMessage.parse(List.of());
        assertTrue(msgEmptyList.isEmpty());
    }

    private static final Pointer<String> NAME_POINTER =
            Pointer.pointer(String.class, Key.key("test", "name"));

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private static final class RecordingAudience implements Audience {
        final List<Component> chat = new ArrayList<>();
        final List<Component> actionbars = new ArrayList<>();
        final List<Title> titles = new ArrayList<>();
        final List<Sound> sounds = new ArrayList<>();
        private final Pointers pointers;

        RecordingAudience(String name) {
            this.pointers = name == null
                    ? Pointers.empty()
                    : Pointers.builder().withStatic(NAME_POINTER, name).build();
        }

        @Override
        public @NotNull Pointers pointers() {
            return pointers;
        }

        @Override
        public void sendMessage(@NotNull Component message) {
            chat.add(message);
        }

        @Override
        public void sendActionBar(@NotNull Component message) {
            actionbars.add(message);
        }

        @Override
        public void showTitle(@NotNull Title title) {
            titles.add(title);
        }

        @Override
        public void playSound(@NotNull Sound sound) {
            sounds.add(sound);
        }
    }

    @Test
    @DisplayName("Broadcast send(Iterable) parses once and delivers identical components")
    void testBroadcastParseOnce() {
        YamlMessage msg = YamlMessage.parse(Map.of(
                "chat", List.of("Hello <event>!", "Join <event>"),
                "actionbar", "AB <event>",
                "sound", "entity.player.levelup,1.0,1.0,master",
                "title", Map.of("title", "Title <event>", "subtitle", "Sub <event>")
        ));

        AtomicInteger evaluations = new AtomicInteger();
        TagResolver countingResolver = TagResolver.resolver("event", (args, ctx) -> {
            evaluations.incrementAndGet();
            return Tag.inserting(Component.text("SpringFest"));
        });

        RecordingAudience baseline = new RecordingAudience("Baseline");
        msg.send(baseline, "[Server] ", countingResolver);
        int singlePassEvaluations = evaluations.get();
        assertTrue(singlePassEvaluations > 0);
        evaluations.set(0);

        RecordingAudience a1 = new RecordingAudience("Alice");
        RecordingAudience a2 = new RecordingAudience("Bob");
        RecordingAudience a3 = new RecordingAudience("Charlie");

        msg.send(Arrays.asList(a1, null, a2, a3), "[Server] ", countingResolver);

        // Broadcasting to 3 audiences evaluates the resolver only once (same as 1 audience)
        assertEquals(singlePassEvaluations, evaluations.get());

        for (RecordingAudience a : List.of(a1, a2, a3)) {
            assertEquals(2, a.chat.size());
            assertEquals("[Server] Hello SpringFest!", plain(a.chat.get(0)));
            assertEquals("[Server] Join SpringFest", plain(a.chat.get(1)));
            assertEquals(1, a.actionbars.size());
            assertEquals("AB SpringFest", plain(a.actionbars.get(0)));
            assertEquals(1, a.titles.size());
            assertEquals("Title SpringFest", plain(a.titles.get(0).title()));
            assertEquals("Sub SpringFest", plain(a.titles.get(0).subtitle()));
            assertEquals(1, a.sounds.size());
        }

        // Empty audience collection short-circuits without evaluating placeholders
        evaluations.set(0);
        msg.send(List.of(), countingResolver);
        assertEquals(0, evaluations.get());
    }

    @Test
    @DisplayName("resolve() creates reusable ResolvedYamlMessage without re-parsing")
    void testResolveReusableMessage() {
        YamlMessage msg = YamlMessage.parse(Map.of(
                "chat", "Winner: <winner>",
                "actionbar", "GG <winner>",
                "sound", "ui.button.click,1.0,1.0,ui",
                "title", Map.of("title", "<winner>", "subtitle", "Congrats")
        ));

        AtomicInteger evaluations = new AtomicInteger();
        TagResolver countingResolver = TagResolver.resolver("winner", (args, ctx) -> {
            evaluations.incrementAndGet();
            return Tag.inserting(Component.text("Alex"));
        });

        ResolvedYamlMessage resolved = msg.resolve("[Win] ", countingResolver);
        assertFalse(resolved.isEmpty());
        assertNotNull(resolved.chat());
        assertEquals(1, resolved.chat().size());
        assertEquals("[Win] Winner: Alex", plain(resolved.chat().get(0)));
        assertNotNull(resolved.actionbar());
        assertEquals("GG Alex", plain(resolved.actionbar()));
        assertNotNull(resolved.title());
        assertEquals("Alex", plain(resolved.title().title()));
        assertNotNull(resolved.sounds());
        assertEquals(1, resolved.sounds().size());
        int resolvedEvaluations = evaluations.get();
        assertTrue(resolvedEvaluations > 0);

        RecordingAudience a1 = new RecordingAudience("Alice");
        RecordingAudience a2 = new RecordingAudience("Bob");

        resolved.send(a1);
        resolved.send(Arrays.asList(a2, null));

        // Sending resolved message never re-evaluates TagResolver
        assertEquals(resolvedEvaluations, evaluations.get());
        assertEquals("[Win] Winner: Alex", plain(a1.chat.get(0)));
        assertEquals("[Win] Winner: Alex", plain(a2.chat.get(0)));

        ResolvedYamlMessage emptyResolved = ResolvedYamlMessage.empty();
        assertTrue(emptyResolved.isEmpty());
        assertNull(emptyResolved.chat());
        assertNull(emptyResolved.sounds());
        assertNull(emptyResolved.actionbar());
        assertNull(emptyResolved.title());
    }

    @Test
    @DisplayName("sendEach(Iterable, Function) resolves separate placeholders per audience with override precedence")
    void testSendEachWithCallback() {
        YamlMessage msg = YamlMessage.parse(Map.of(
                "chat", "Hi <player> on <server>",
                "actionbar", "User: <player>",
                "title", Map.of("title", "<player>", "subtitle", "<server>")
        ));

        RecordingAudience alice = new RecordingAudience("Alice");
        RecordingAudience bob = new RecordingAudience("Bob");
        RecordingAudience fallback = new RecordingAudience("Fallback");

        TagResolver sharedServer = Placeholder.unparsed("server", "Survival");
        TagResolver sharedPlayerFallback = Placeholder.unparsed("player", "Guest");

        msg.sendEach(
                Arrays.asList(alice, null, bob, fallback),
                "[Chat] ",
                audience -> audience == fallback ? null : Placeholder.unparsed("player",
                        audience.pointers().get(NAME_POINTER).orElse("Unknown")),
                sharedServer,
                sharedPlayerFallback
        );

        assertEquals("[Chat] Hi Alice on Survival", plain(alice.chat.get(0)));
        assertEquals("User: Alice", plain(alice.actionbars.get(0)));
        assertEquals("Alice", plain(alice.titles.get(0).title()));
        assertEquals("Survival", plain(alice.titles.get(0).subtitle()));

        assertEquals("[Chat] Hi Bob on Survival", plain(bob.chat.get(0)));
        assertEquals("User: Bob", plain(bob.actionbars.get(0)));

        assertEquals("[Chat] Hi Guest on Survival", plain(fallback.chat.get(0)));
        assertEquals("User: Guest", plain(fallback.actionbars.get(0)));
    }

    @Test
    @DisplayName("send and sendEach pass Audience as Pointered target for target-aware TagResolvers")
    void testPointeredTargetResolution() {
        YamlMessage msg = YamlMessage.parse(Map.of(
                "chat", "Target: <target_name>",
                "actionbar", "AB: <target_name>",
                "title", Map.of("title", "Hi <target_name>", "subtitle", "Welcome")
        ));

        TagResolver targetAware = TagResolver.resolver("target_name", (args, ctx) -> {
            String name = ctx.target() != null
                    ? ctx.target().get(NAME_POINTER).orElse("none")
                    : "none";
            return Tag.inserting(Component.text(name));
        });

        RecordingAudience single = new RecordingAudience("Solo");
        msg.send(single, targetAware);
        assertEquals("Target: Solo", plain(single.chat.get(0)));
        assertEquals("AB: Solo", plain(single.actionbars.get(0)));
        assertEquals("Hi Solo", plain(single.titles.get(0).title()));

        RecordingAudience a1 = new RecordingAudience("Alice");
        RecordingAudience a2 = new RecordingAudience("Bob");
        msg.sendEach(List.of(a1, a2), "[P] ", targetAware);

        assertEquals("[P] Target: Alice", plain(a1.chat.get(0)));
        assertEquals("AB: Alice", plain(a1.actionbars.get(0)));
        assertEquals("Hi Alice", plain(a1.titles.get(0).title()));

        assertEquals("[P] Target: Bob", plain(a2.chat.get(0)));
        assertEquals("AB: Bob", plain(a2.actionbars.get(0)));
        assertEquals("Hi Bob", plain(a2.titles.get(0).title()));
    }
}
