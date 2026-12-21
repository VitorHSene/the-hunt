package com.sene.vitor.npcailab.survival;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The authored spots on the map (hiding places, keys, rubble, doors, the den, the start) and the
 * intro camera shots, saved as JSON.
 * pickTarget chooses the spot closest to the player's view ray.
 */
public final class MapLayout {

    public enum Type { hide, key, throwable, food, bats, start, lobby, secret, door, den, actor }

    public static final List<String> HIDE_KINDS = List.of("wardrobe", "bed", "table", "crawl", "chest");

    public static final class Spot {
        public Type type;
        public String kind = "";
        public double x, y, z;
        public float yaw;
        public double radius;
        public String block = "";
        public int rotation;
        public int sx = 1, sy = 1, sz = 1;

        public Spot() {}

        public Spot(Type type, String kind, double x, double y, double z) {
            this.type = type;
            this.kind = kind == null ? "" : kind;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public boolean low() {
            return type == Type.hide && !kind.equals("wardrobe");
        }

        double aimX() { return type == Type.door ? bx() + Math.max(1, sx) / 2.0 : x; }
        double aimY() { return type == Type.door ? by() + Math.max(1, sy) / 2.0 - 0.5 : y; }
        double aimZ() { return type == Type.door ? bz() + Math.max(1, sz) / 2.0 : z; }

        public int bx() { return (int) Math.floor(x); }
        public int by() { return (int) Math.floor(y); }
        public int bz() { return (int) Math.floor(z); }

        public double distanceTo(double ox, double oy, double oz) {
            double dx = x - ox, dy = y - oy, dz = z - oz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        public String describe() {
            return String.format("%s%s at %.1f %.1f %.1f", type, kind.isEmpty() ? "" : " " + kind, x, y, z);
        }
    }

    public static final class Shot {
        public double x, y, z, lookX, lookY, lookZ;
        public double seconds = 4;

        public Shot() {}

        public Shot(double x, double y, double z, double lookX, double lookY, double lookZ, double seconds) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.lookX = lookX;
            this.lookY = lookY;
            this.lookZ = lookZ;
            this.seconds = seconds;
        }
    }

    public static String floorOf(int relY) {
        if (relY <= 0) return "cellar";
        if (relY <= 13) return "ground";
        if (relY <= 20) return "f2";
        if (relY <= 27) return "f3";
        if (relY <= 40) return "attic";
        return "towers";
    }

    public static String hideKindOf(String blockId) {
        if (blockId == null) return "";
        List<String> words = List.of(blockId.toLowerCase().split("_"));
        if (words.contains("wardrobe") || words.contains("closet") || words.contains("cabinet")) return "wardrobe";
        if (words.contains("bed")) return "bed";
        if (words.contains("table") || words.contains("desk")) return "table";
        if (words.contains("chest") || words.contains("coffin")) return "chest";
        return "";
    }

    public static int[] parseSize(String text) {
        String[] p = text.toLowerCase().split("x");
        if (p.length != 3) return null;
        try {
            int[] out = {Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
            for (int v : out) if (v < 1 || v > 16) return null;
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public String map = "";
    public List<Spot> spots = new ArrayList<>();
    public List<Shot> intro = new ArrayList<>();

    public List<Spot> spots(Type type) {
        return spots.stream().filter(s -> s.type == type).toList();
    }

    public Spot first(Type type) {
        for (Spot s : spots) if (s.type == type) return s;
        return null;
    }

    public Spot nearest(double x, double y, double z, double within) {
        Spot best = null;
        for (Spot s : spots) {
            double d = s.distanceTo(x, y, z);
            if (d <= within && (best == null || d < best.distanceTo(x, y, z))) best = s;
        }
        return best;
    }

    public static Spot pickTarget(Collection<Spot> candidates, double ex, double ey, double ez,
                                  double dx, double dy, double dz, double range, double aimRadius) {
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len == 0) return null;
        dx /= len; dy /= len; dz /= len;
        Spot best = null;
        double bestOff = Double.MAX_VALUE;
        for (Spot s : candidates) {
            double px = s.aimX() - ex, py = s.aimY() + 0.5 - ey, pz = s.aimZ() - ez;
            double along = px * dx + py * dy + pz * dz;
            double off;
            if (along < 0 || along > range) {
                double d = Math.sqrt(px * px + py * py + pz * pz);
                if (d > aimRadius) continue;
                off = d;
            } else {
                double cx = px - along * dx, cy = py - along * dy, cz = pz - along * dz;
                off = Math.sqrt(cx * cx + cy * cy + cz * cz);
            }
            if (off <= aimRadius && off < bestOff) {
                bestOff = off;
                best = s;
            }
        }
        return best;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static MapLayout parse(Reader reader) {
        MapLayout layout = GSON.fromJson(reader, MapLayout.class);
        if (layout == null) return new MapLayout();
        layout.spots.removeIf(s -> s == null || s.type == null);
        for (Spot s : layout.spots) {
            if (s.kind == null) s.kind = "";
            if (s.block == null) s.block = "";
        }
        return layout;
    }

    public static MapLayout load(Path file) {
        try (Reader r = Files.newBufferedReader(file)) {
            return parse(r);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Bad survival layout " + file + ": " + e.getMessage(), e);
        }
    }

    public void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) { GSON.toJson(this, w); }
        } catch (IOException e) {
            throw new IllegalStateException("Could not save survival layout " + file + ": " + e.getMessage(), e);
        }
    }
}
