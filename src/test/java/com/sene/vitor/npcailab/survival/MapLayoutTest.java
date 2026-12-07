package com.sene.vitor.npcailab.survival;

import com.sene.vitor.npcailab.survival.MapLayout.Spot;
import com.sene.vitor.npcailab.survival.MapLayout.Type;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MapLayoutTest {

    @Test
    void picksTheSpotOnTheLookRay() {
        Spot ahead = new Spot(Type.hide, "wardrobe", 0.5, 64, 3.5);
        Spot side = new Spot(Type.key, "ground", 2.5, 64, 2.5);
        Spot picked = MapLayout.pickTarget(List.of(ahead, side), 0.5, 65.6, 0.5, 0, -0.3, 1, 3.5, 1.2);
        assertSame(ahead, picked);
        assertNull(MapLayout.pickTarget(List.of(ahead, side), 0.5, 65.6, 0.5, 0, 0, -1, 3.5, 1.2), "nothing behind");
    }

    @Test
    void doorIsAimedAtTheMiddleOfItsBox() {
        Spot door = new Spot(Type.door, "", 10, 64, 20);
        door.sy = 2;
        door.sz = 2;
        assertSame(door, MapLayout.pickTarget(List.of(door), 8, 65.6, 21, 1, -0.1, 0, 3.5, 1.2));
    }

    @Test
    void readsAndCleansAFile() {
        String json = "{\"map\":\"facility\",\"spots\":[{\"type\":\"hide\",\"kind\":\"bed\",\"x\":1,\"y\":2,\"z\":3},{\"type\":\"nonsense\"},null],\"intro\":[]}";
        MapLayout l = MapLayout.parse(new StringReader(json));
        assertEquals(1, l.spots.size());
        assertTrue(l.spots.getFirst().low());
        assertEquals("", l.spots.getFirst().block);
    }

    @Test
    void bundledLayoutsHaveEverythingAMatchNeeds() throws Exception {
        for (String map : List.of("facility")) try (var in = MapLayoutTest.class.getResourceAsStream("/survival/maps/" + map + ".layout.json")) {
            MapLayout l = MapLayout.parse(new InputStreamReader(in));
            for (Type t : List.of(Type.start, Type.lobby, Type.door, Type.den, Type.secret, Type.actor)) assertNotNull(l.first(t), map + " " + t.name());
            assertTrue(l.spots(Type.key).stream().map(s -> s.kind).distinct().count() >= 2, map + ": keys on several floors");
            assertTrue(l.spots(Type.key).size() >= 6, map + ": key candidates");
            assertTrue(l.spots(Type.hide).stream().allMatch(s -> MapLayout.HIDE_KINDS.contains(s.kind)));
            assertTrue(l.spots(Type.throwable).stream().noneMatch(s -> s.block.isEmpty()));
            assertFalse(l.intro.isEmpty());
        }
    }

    @Test
    void floorsAndFurnitureKinds() {
        assertEquals("cellar", MapLayout.floorOf(-19));
        assertEquals("ground", MapLayout.floorOf(4));
        assertEquals("attic", MapLayout.floorOf(29));
        assertEquals("wardrobe", MapLayout.hideKindOf("Furniture_Human_Ruins_Wardrobe"));
        assertEquals("bed", MapLayout.hideKindOf("Furniture_Village_Bed"));
        assertEquals("", MapLayout.hideKindOf("Rock_Bedrock"));
        assertEquals("table", MapLayout.hideKindOf("Furniture_Human_Ruins_Table"));
    }

    @Test
    void doorSizeParsing() {
        assertArrayEquals(new int[]{1, 2, 2}, MapLayout.parseSize("1x2x2"));
        assertNull(MapLayout.parseSize("2x2"));
        assertNull(MapLayout.parseSize("0x2x2"));
    }
}
