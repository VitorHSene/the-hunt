package com.sene.vitor.npcailab.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

public final class SensesConfig {

    public boolean debug = true;
    public double minAudible = 0.05;
    public double earHeight = 1.5;
    public String heardParticle = "Alerted";
    public double maxUncertainty = 6;
    public double forgetSeconds = 8;

    public double breakStartDistance = 4;
    public double breakMaxDistance = 15;

    public double stepEveryBlocks = 2;
    public double stepStartDistance = 2;
    public double walkStepDistance = 6;
    public double runStepDistance = 14;
    public double sprintStepDistance = 22;
    public double jumpDistance = 8;
    public double landDistance = 10;
    public double hardLandDistance = 18;

    public double packShareRange = 16;
    public double packShareFactor = 0.8;
    public double packShareMinVolume = 0.15;

    public String scentItems = "*meat*";
    public double scentEveryBlocks = 1.5;
    public double scentLifetimeSeconds = 90;

    public double noveltySeconds = 300;
    public String fearBlocks = "*Campfire*,*Fire*,*Brazier*";

    public static boolean matchesAny(String id, String globs) {
        if (id == null || globs == null || globs.isBlank()) return false;
        for (String glob : globs.split(",")) {
            String regex = "(?i)" + java.util.regex.Pattern.quote(glob.trim()).replace("*", "\\E.*\\Q");
            if (id.matches(regex)) return true;
        }
        return false;
    }

    public static SensesConfig load(Path file) {
        SensesConfig config = new SensesConfig();
        try {
            Properties p = new Properties();
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) { p.load(r); }
            }
            for (Field f : fields()) {
                String value = p.getProperty(f.getName());
                if (value == null) continue;
                Class<?> type = f.getType();
                if (type == boolean.class) f.setBoolean(config, Boolean.parseBoolean(value.trim()));
                else if (type == double.class) f.setDouble(config, Double.parseDouble(value.trim()));
                else f.set(config, value.trim());
            }
            config.save(file);
        } catch (IOException | NumberFormatException | IllegalAccessException e) {
            throw new IllegalStateException("Bad senses config " + file + ": " + e.getMessage(), e);
        }
        return config;
    }

    private void save(Path file) throws IOException, IllegalAccessException {
        Properties p = new Properties();
        for (Field f : fields()) p.setProperty(f.getName(), String.valueOf(f.get(this)));
        Files.createDirectories(file.getParent());
        try (Writer w = Files.newBufferedWriter(file)) { p.store(w, "NPC senses tunables, distances in blocks, 0 = off"); }
    }

    private static Field[] fields() {
        return Arrays.stream(SensesConfig.class.getFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers()))
                .toArray(Field[]::new);
    }
}
