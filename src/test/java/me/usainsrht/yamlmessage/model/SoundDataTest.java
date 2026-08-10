package me.usainsrht.yamlmessage.model;

import net.kyori.adventure.sound.Sound;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class SoundDataTest {

    @Test
    @DisplayName("Parse sound from CSV string")
    void testFromStringCSV() {
        SoundData sound1 = SoundData.fromString("entity.ender_dragon.death");
        assertEquals("entity.ender_dragon.death", sound1.key());
        assertEquals(1.0f, sound1.volume());
        assertEquals(1.0f, sound1.pitch());
        assertEquals(Sound.Source.MASTER, sound1.source());
        assertTrue(sound1.seed().isEmpty());

        SoundData sound2 = SoundData.fromString("ui.toast.challenge_complete,0.8,1.5,player,99999");
        assertEquals("ui.toast.challenge_complete", sound2.key());
        assertEquals(0.8f, sound2.volume());
        assertEquals(1.5f, sound2.pitch());
        assertEquals(Sound.Source.PLAYER, sound2.source());
        assertEquals(OptionalLong.of(99999L), sound2.seed());
    }

    @Test
    @DisplayName("Parse sound from map")
    void testFromMap() {
        Map<String, Object> map = Map.of(
                "type", "block.chest.open",
                "volume", 0.5,
                "pitch", 0.9,
                "source", "BLOCK",
                "seed", 123456L
        );
        SoundData sound = SoundData.fromMap(map);
        assertNotNull(sound);
        assertEquals("block.chest.open", sound.key());
        assertEquals(0.5f, sound.volume());
        assertEquals(0.9f, sound.pitch());
        assertEquals(Sound.Source.BLOCK, sound.source());
        assertEquals(OptionalLong.of(123456L), sound.seed());
    }

    @Test
    @DisplayName("Fail-safe CSV parsing defaults")
    void testFailSafeCSV() {
        SoundData sound = SoundData.fromString("some.sound,not_a_number,invalid_pitch,invalid_source");
        assertEquals("some.sound", sound.key());
        assertEquals(1.0f, sound.volume());
        assertEquals(1.0f, sound.pitch());
        assertEquals(Sound.Source.MASTER, sound.source());
    }
}
