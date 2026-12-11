package me.usainsrht.yamlmessage.model;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TitleDataTest {

    @Test
    @DisplayName("Parse TitleData from simple string")
    void testParseString() {
        TitleData title = TitleData.parse("<gold>GAME OVER</gold>");
        assertNotNull(title);
        assertEquals("<gold>GAME OVER</gold>", title.title());
        assertNull(title.subtitle());
        assertEquals(TitleData.DEFAULT_FADE_IN, title.fadeIn());
        assertEquals(TitleData.DEFAULT_STAY, title.stay());
        assertEquals(TitleData.DEFAULT_FADE_OUT, title.fadeOut());
    }

    @Test
    @DisplayName("Parse TitleData from map with nested fade section")
    void testParseMapWithFade() {
        Map<String, Object> map = Map.of(
                "title", "<red>VICTORY!</red>",
                "subtitle", "<gray>You won the match</gray>",
                "fade", Map.of(
                        "in", 20,
                        "stay", 60,
                        "out", 20
                )
        );
        TitleData title = TitleData.parse(map);
        assertNotNull(title);
        assertEquals("<red>VICTORY!</red>", title.title());
        assertEquals("<gray>You won the match</gray>", title.subtitle());
        assertEquals(20, title.fadeIn());
        assertEquals(60, title.stay());
        assertEquals(20, title.fadeOut());
    }

    @Test
    @DisplayName("Null or blank returns null TitleData")
    void testNullOrBlank() {
        assertNull(TitleData.parse(null));
        assertNull(TitleData.parse("   "));
    }

    @Test
    @DisplayName("Resolve Adventure Title with times and TagResolver")
    void testToTitleResolution() {
        TitleData data = TitleData.parse(Map.of(
                "title", "<gold>Hello <player></gold>",
                "subtitle", "<gray>Score: <score></gray>",
                "fade-in", 5,
                "stay", 30,
                "fade-out", 15
        ));
        assertNotNull(data);

        Title title = data.toTitle(
                Placeholder.unparsed("player", "Steve"),
                Placeholder.unparsed("score", "100")
        );
        assertNotNull(title);
        assertEquals("Hello Steve", PlainTextComponentSerializer.plainText().serialize(title.title()));
        assertEquals("Score: 100", PlainTextComponentSerializer.plainText().serialize(title.subtitle()));

        Title.Times times = title.times();
        assertNotNull(times);
        assertEquals(Duration.ofMillis(250), times.fadeIn());
        assertEquals(Duration.ofMillis(1500), times.stay());
        assertEquals(Duration.ofMillis(750), times.fadeOut());
    }
}
