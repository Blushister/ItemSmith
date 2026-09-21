package com.itemsmith.compat.apotheosis;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The part of the Apotheosis integration that can be tested without Apotheosis.
 *
 * <p>Which is the interesting part. {@link ApotheosisGear} is what a staff member's choices
 * look like before they touch another mod, and {@link ApotheosisGear#problem()} is the answer
 * both the client and the server give to "can this be applied" -- so a disagreement between
 * the two would be a refusal the editor never warned about.</p>
 */
class ApotheosisGearTest {

    @Test
    @DisplayName("an untouched item says nothing")
    void emptyIsEmpty() {
        assertTrue(ApotheosisGear.NONE.isEmpty());
        assertFalse(ApotheosisGear.NONE.setsSockets());
        assertNull(ApotheosisGear.NONE.problem());
    }

    @Test
    @DisplayName("zero sockets is a real answer, absent sockets is not")
    void zeroIsNotAbsent() {
        assertTrue(ApotheosisGear.NONE.withSockets(0).setsSockets());
        assertFalse(ApotheosisGear.NONE.withSockets(-1).setsSockets());
        assertFalse(ApotheosisGear.NONE.withSockets(0).isEmpty());
    }

    @Test
    @DisplayName("an affix can be added, retuned and taken off again")
    void affixesRoundTrip() {
        ApotheosisGear gear = ApotheosisGear.NONE
                .withAffix("apotheosis:sword/attribute/piercing", 0.5F)
                .withAffix("apotheosis:sword/attribute/piercing", 0.75F)
                .withAffix("apotheosis:armor/attribute/blessed", 0.25F);

        assertEquals(2, gear.affixes().size());
        assertEquals(0.75F, gear.affixes().get("apotheosis:sword/attribute/piercing"));

        ApotheosisGear fewer = gear.withoutAffix("apotheosis:armor/attribute/blessed");
        assertEquals(1, fewer.affixes().size());

        // Removing something that was never there is not an error, and changes nothing.
        assertEquals(fewer, fewer.withoutAffix("apotheosis:nothing/here"));
    }

    @Test
    @DisplayName("the gear does not share the map it was built from")
    void gearIsItsOwn() {
        Map<String, Float> source = new LinkedHashMap<>();
        source.put("apotheosis:one", 1.0F);

        ApotheosisGear gear = new ApotheosisGear("", -1, source);
        source.put("apotheosis:two", 1.0F);

        assertEquals(1, gear.affixes().size());
        assertThrows(UnsupportedOperationException.class,
                () -> gear.affixes().put("apotheosis:three", 1.0F));
    }

    // -- what will be refused -------------------------------------------------

    @Test
    @DisplayName("a level outside Apotheosis' own range is refused, not clamped")
    void levelsAreBounded() {
        assertNotNull(ApotheosisGear.NONE.withAffix("apotheosis:one", 2.5F).problem());
        assertNotNull(ApotheosisGear.NONE.withAffix("apotheosis:one", -0.1F).problem());
        assertNotNull(ApotheosisGear.NONE.withAffix("apotheosis:one", Float.NaN).problem());

        assertNull(ApotheosisGear.NONE.withAffix("apotheosis:one", 0.0F).problem());
        assertNull(ApotheosisGear.NONE.withAffix("apotheosis:one", 2.0F).problem());
    }

    @Test
    @DisplayName("too many sockets or affixes is refused")
    void ceilingsHold() {
        assertNotNull(ApotheosisGear.NONE
                .withSockets(ApotheosisGear.MAX_SOCKETS + 1).problem());
        assertNull(ApotheosisGear.NONE.withSockets(ApotheosisGear.MAX_SOCKETS).problem());

        ApotheosisGear many = ApotheosisGear.NONE;
        for (int i = 0; i <= ApotheosisGear.MAX_AFFIXES; i++) {
            many = many.withAffix("apotheosis:affix_" + i, 1.0F);
        }
        assertNotNull(many.problem());
    }

    /**
     * The ids come from a text field and end up in a codec. A malformed one is a parse failure
     * deep inside another mod, which surfaces as a refused edit with no explanation.
     */
    @Test
    @DisplayName("an id that is not an id is refused before it reaches a codec")
    void idsAreChecked() {
        assertNotNull(ApotheosisGear.NONE.withAffix("no namespace", 1.0F).problem());
        assertNotNull(ApotheosisGear.NONE.withAffix("Apotheosis:Shouty", 1.0F).problem());
        assertNotNull(ApotheosisGear.NONE.withAffix("a:b:c", 1.0F).problem());
        assertNotNull(ApotheosisGear.NONE.withAffix(":leading", 1.0F).problem());
        assertNotNull(ApotheosisGear.NONE.withAffix("trailing:", 1.0F).problem());
        assertNotNull(ApotheosisGear.NONE.withRarity("not an id").problem());

        assertNull(ApotheosisGear.NONE.withRarity("apotheosis:mythic").problem());
        assertNull(ApotheosisGear.NONE
                .withAffix("apotheosis:sword/attribute/piercing", 1.0F).problem());
    }

    @Test
    @DisplayName("surrounding whitespace on a rarity does not make it a different rarity")
    void rarityIsTrimmed() {
        assertEquals("apotheosis:rare", ApotheosisGear.NONE.withRarity("  apotheosis:rare  ")
                .rarity());
    }

    // -- gems in sockets -------------------------------------------------------

    @Test
    @DisplayName("a gem goes in the first free socket, and no further")
    void gemsFillSockets() {
        ApotheosisGear gear = ApotheosisGear.NONE.withSockets(2)
                .withGem("apotheosis:ballast", "FLAWLESS")
                .withGem("apotheosis:citrine", null);

        assertEquals(2, gear.gems().size());
        assertEquals(0, gear.freeSockets());
        assertEquals("FLAWLESS", gear.gems().get(0).purity());

        // A purity nobody named is the one a fresh gem starts at, not an empty string.
        assertEquals(ApotheosisGear.DEFAULT_PURITY, gear.gems().get(1).purity());

        // There is no third socket, so there is no third gem.
        assertEquals(gear, gear.withGem("apotheosis:spinel", "PERFECT"));
    }

    @Test
    @DisplayName("a socket can be re-cut or emptied")
    void socketsCanBeChanged() {
        ApotheosisGear gear = ApotheosisGear.NONE.withSockets(2)
                .withGem("apotheosis:ballast", "NORMAL")
                .withGem("apotheosis:citrine", "NORMAL");

        ApotheosisGear raised = gear.withGemAt(0, "apotheosis:ballast", "PERFECT");
        assertEquals("PERFECT", raised.gems().get(0).purity());

        ApotheosisGear emptied = raised.withGemAt(0, null, null);
        assertEquals(1, emptied.gems().size());
        assertEquals("apotheosis:citrine", emptied.gems().get(0).gem());

        // A socket that is not there is not an error.
        assertEquals(emptied, emptied.withGemAt(7, "apotheosis:spinel", "NORMAL"));
    }

    /**
     * The case that made the tab lie: Apotheosis ignores a gem in a socket that does not
     * exist, so an editor still showing one is describing an item nobody will receive.
     */
    @Test
    @DisplayName("taking sockets away takes the gems in them")
    void shrinkingDropsGems() {
        ApotheosisGear gear = ApotheosisGear.NONE.withSockets(3)
                .withGem("apotheosis:ballast", "NORMAL")
                .withGem("apotheosis:citrine", "NORMAL")
                .withGem("apotheosis:spinel", "NORMAL");

        assertEquals(1, gear.withSockets(1).gems().size());
        assertEquals("apotheosis:ballast", gear.withSockets(1).gems().get(0).gem());

        assertEquals(0, gear.withSockets(0).gems().size());
        assertEquals(0, gear.withSockets(-1).gems().size());
    }

    @Test
    @DisplayName("more gems than sockets is refused")
    void gemsNeedSockets() {
        ApotheosisGear crowded = new ApotheosisGear("", 1, Map.of(),
                List.of(new ApotheosisGear.Socketed("apotheosis:ballast", "NORMAL"),
                        new ApotheosisGear.Socketed("apotheosis:citrine", "NORMAL")), 0.0F);

        assertNotNull(crowded.problem());
    }

    @Test
    @DisplayName("a gem id that is not an id is refused")
    void gemIdsAreChecked() {
        assertNotNull(ApotheosisGear.NONE.withSockets(1)
                .withGem("not an id", "NORMAL").problem());
        assertNull(ApotheosisGear.NONE.withSockets(1)
                .withGem("apotheosis:ballast", "NORMAL").problem());
    }

    // -- durability ------------------------------------------------------------

    @Test
    @DisplayName("the durability bonus is bounded")
    void durabilityIsBounded() {
        assertNull(ApotheosisGear.NONE.withDurability(0.0F).problem());
        assertNull(ApotheosisGear.NONE.withDurability(ApotheosisGear.MAX_DURABILITY).problem());

        assertNotNull(ApotheosisGear.NONE.withDurability(-0.5F).problem());
        assertNotNull(ApotheosisGear.NONE
                .withDurability(ApotheosisGear.MAX_DURABILITY + 0.1F).problem());
        assertNotNull(ApotheosisGear.NONE.withDurability(Float.NaN).problem());
    }

    /** Everything must survive the round trip, or an edit silently drops half of itself. */
    @Test
    @DisplayName("changing one thing keeps the others")
    void nothingIsLostInPassing() {
        ApotheosisGear gear = ApotheosisGear.NONE
                .withRarity("apotheosis:mythic")
                .withSockets(2)
                .withGem("apotheosis:ballast", "PERFECT")
                .withAffix("apotheosis:generic/attribute/lucky", 1.0F)
                .withDurability(0.5F);

        ApotheosisGear renamed = gear.withRarity("apotheosis:rare");
        assertEquals(1, renamed.gems().size());
        assertEquals(1, renamed.affixes().size());
        assertEquals(0.5F, renamed.durability());

        ApotheosisGear reaffixed = gear.withAffix("apotheosis:generic/attribute/lucky", 2.0F);
        assertEquals(1, reaffixed.gems().size());
        assertEquals(0.5F, reaffixed.durability());
        assertEquals("apotheosis:mythic", reaffixed.rarity());

        ApotheosisGear stripped = gear.withoutAffix("apotheosis:generic/attribute/lucky");
        assertEquals(1, stripped.gems().size());
        assertEquals(0.5F, stripped.durability());
    }
}
