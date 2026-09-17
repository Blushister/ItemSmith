package com.itemsmith.visual;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A particle needs four things to agree, and nothing checks that at build time.
 *
 * <p>A type registered with no texture draws the missing-texture chequerboard. A texture with
 * no definition file is ignored. A definition naming a texture that is not there fails at
 * atlas stitching, in a log line nobody reads. And a type with no provider spawns nothing at
 * all -- which happened, and cost a round of "the custom particles look too vanilla" before
 * anyone realised none of them were rendering.</p>
 *
 * <p>None of those show up as a compile error. This is the cheapest place to catch all four.</p>
 */
class ParticleAssetsTest {

    private static final Path DEFINITIONS =
            Path.of("src/main/resources/assets/itemsmith/particles");
    private static final Path TEXTURES =
            Path.of("src/main/resources/assets/itemsmith/textures/particle");

    private static Set<String> namesIn(Path directory, String suffix) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(suffix))
                    .map(name -> name.substring(0, name.length() - suffix.length()))
                    .collect(Collectors.toSet());
        }
    }

    /** The bare names our ids refer to, without the namespace. */
    private static Set<String> declared() {
        return ItemsmithParticles.IDS.stream()
                .map(id -> id.substring(id.indexOf(':') + 1))
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("every particle offered in the editor has a definition and a texture")
    void everyDeclaredParticleHasAssets() throws IOException {
        Set<String> definitions = namesIn(DEFINITIONS, ".json");
        Set<String> textures = namesIn(TEXTURES, ".png");

        for (String name : declared()) {
            assertTrue(definitions.contains(name),
                    name + " is offered in the editor but has no particles/" + name + ".json");
            assertTrue(textures.contains(name),
                    name + " has no textures/particle/" + name + ".png");
        }
    }

    @Test
    @DisplayName("nothing is shipped that the editor never offers")
    void noOrphanAssets() throws IOException {
        Set<String> declared = declared();

        for (String name : namesIn(DEFINITIONS, ".json")) {
            assertTrue(declared.contains(name),
                    "particles/" + name + ".json is shipped but unreachable: add it to IDS");
        }
        for (String name : namesIn(TEXTURES, ".png")) {
            assertTrue(declared.contains(name),
                    "textures/particle/" + name + ".png is shipped but unused");
        }
    }

    @Test
    @DisplayName("each definition names its own texture, in our namespace")
    void definitionsPointAtTheirTexture() throws IOException {
        for (String name : declared()) {
            String json = Files.readString(DEFINITIONS.resolve(name + ".json"));

            // A definition pointing at someone else's texture, or at a sibling by a typo, is
            // the failure that surfaces as a chequerboard rather than as an error.
            assertTrue(json.contains("\"itemsmith:" + name + "\""),
                    name + ".json should list itemsmith:" + name + ", was: " + json);
        }
    }

    @Test
    @DisplayName("every particle we register is reachable from the editor")
    void everyParticleIsOffered() {
        var offered = com.itemsmith.client.visual.AuraCatalogue.SUGGESTED;

        for (String id : ItemsmithParticles.IDS) {
            assertTrue(offered.contains(id),
                    id + " is registered but absent from the catalogue the editor lists");
        }
    }

    @Test
    @DisplayName("the editor lists them all, rather than the first handful")
    void nothingIsTruncatedAway() {
        // The list showed eight at a time while the catalogue held fourteen of ours plus two
        // dozen vanilla, so the last six were registered, shipped, and unreachable unless you
        // already knew their names. A cap below the size of the catalogue is that bug.
        int shown = com.itemsmith.client.visual.AuraCatalogue.search("", 96).size();

        assertTrue(shown >= ItemsmithParticles.IDS.size(),
                "only " + shown + " of " + ItemsmithParticles.IDS.size() + " reachable");
    }

    @Test
    @DisplayName("ours are listed before vanilla, since ours are the ones that take a tint")
    void oursComeFirst() {
        var offered = com.itemsmith.client.visual.AuraCatalogue.SUGGESTED;

        for (int i = 0; i < ItemsmithParticles.IDS.size(); i++) {
            assertEquals(ItemsmithParticles.IDS.get(i), offered.get(i));
        }
    }

    @Test
    @DisplayName("the ids are well formed and there are no duplicates")
    void idsAreClean() {
        List<String> ids = ItemsmithParticles.IDS;

        assertEquals(ids.size(), Set.copyOf(ids).size(), "a duplicate id shadows a particle");
        assertFalse(ids.isEmpty());

        for (String id : ids) {
            assertTrue(id.startsWith("itemsmith:"), id + " should be in our namespace");
            assertTrue(id.substring(10).matches("[a-z_]+"),
                    id + " must be a valid resource path");
        }
    }
}
