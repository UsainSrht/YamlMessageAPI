package me.usainsrht.yamlmessage;

import me.usainsrht.yamlmessage.model.SoundData;
import me.usainsrht.yamlmessage.model.TitleData;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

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
}
