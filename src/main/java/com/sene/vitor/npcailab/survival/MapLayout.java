package com.sene.vitor.npcailab.survival;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class MapLayout {

    public static final List<String> SPOT_TYPES = List.of("hide", "door", "lure", "brazier", "key", "exit", "den", "start", "point");

    public static final class Region {
        public String name;
        public int minX, minY, minZ, maxX, maxY, maxZ;
        public double floorNoise = 1;
        public double darkness = 0;
        public double scent = 1;
        public boolean outdoor;

        public Region() {}

        public Region(String name, int x1, int y1, int z1, int x2, int y2, int z2) {
            this.name = name;
            minX = Math.min(x1, x2); minY = Math.min(y1, y2); minZ = Math.min(z1, z2);
            maxX = Math.max(x1, x2); maxY = Math.max(y1, y2); maxZ = Math.max(z1, z2);
        }

        public boolean contains(double x, double y, double z) {
            return x >= minX && x < maxX + 1 && y >= minY && y < maxY + 1 && z >= minZ && z < maxZ + 1;
        }

        long volume() {
            return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }

        public String describe() {
            return String.format("%s [%d %d %d .. %d %d %d] floor %.2f dark %.2f scent %.2f%s", name, minX, minY, minZ,
                    maxX, maxY, maxZ, floorNoise, darkness, scent, outdoor ? " outdoor" : "");
        }
    }

    public static final class Spot {
        public String type;
        public String kind = "";
        public double x, y, z;
        public double radius;

        public Spot() {}

        public Spot(String type, String kind, double x, double y, double z, double radius) {
            this.type = type;
            this.kind = kind == null ? "" : kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
        }

        public double distanceTo(double ox, double oy, double oz) {
            double dx = x - ox, dy = y - oy, dz = z - oz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        public String describe() {
            return String.format("%s%s at %.1f %.1f %.1f", type, kind.isEmpty() ? "" : " (" + kind + ")", x, y, z);
        }
    }

    public List<Region> regions = new ArrayList<>();
    public List<Spot> spots = new ArrayList<>();

    public Region regionAt(double x, double y, double z) {
        Region best = null;
        for (Region r : regions) {
            if (r.contains(x, y, z) && (best == null || r.volume() < best.volume())) best = r;
        }
        return best;
    }

    public double floorNoiseAt(double x, double y, double z) {
        Region r = regionAt(x, y, z);
        return r == null ? 1 : r.floorNoise;
    }

    public Region region(String name) {
        for (Region r : regions) if (r.name.equalsIgnoreCase(name)) return r;
        return null;
    }

    public List<Spot> spots(String type) {
        return spots.stream().filter(s -> s.type.equals(type)).toList();
    }

    public Spot first(String type) {
        for (Spot s : spots) if (s.type.equals(type)) return s;
        return null;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static MapLayout load(Path file) {
        if (!Files.exists(file)) return new MapLayout();
        try (Reader r = Files.newBufferedReader(file)) {
            MapLayout layout = GSON.fromJson(r, MapLayout.class);
            return layout == null ? new MapLayout() : layout;
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Bad survival map " + file + ": " + e.getMessage(), e);
        }
    }

    public void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) { GSON.toJson(this, w); }
        } catch (IOException e) {
            throw new IllegalStateException("Could not save survival map " + file + ": " + e.getMessage(), e);
        }
    }
}
