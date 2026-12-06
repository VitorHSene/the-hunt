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

public final class Tunables {

    private Tunables() {}

    public static <T> T load(T config, Path file, String header) {
        try {
            Properties p = new Properties();
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) { p.load(r); }
            }
            for (Field f : fields(config.getClass())) {
                String value = p.getProperty(f.getName());
                if (value == null) continue;
                Class<?> type = f.getType();
                if (type == boolean.class) f.setBoolean(config, Boolean.parseBoolean(value.trim()));
                else if (type == double.class) f.setDouble(config, Double.parseDouble(value.trim()));
                else if (type == int.class) f.setInt(config, Integer.parseInt(value.trim()));
                else f.set(config, value.trim());
            }
            save(config, file, header);
        } catch (IOException | NumberFormatException | IllegalAccessException e) {
            throw new IllegalStateException("Bad config " + file + ": " + e.getMessage(), e);
        }
        return config;
    }

    private static void save(Object config, Path file, String header) throws IOException, IllegalAccessException {
        Properties p = new Properties();
        for (Field f : fields(config.getClass())) p.setProperty(f.getName(), String.valueOf(f.get(config)));
        Files.createDirectories(file.getParent());
        try (Writer w = Files.newBufferedWriter(file)) { p.store(w, header); }
    }

    private static Field[] fields(Class<?> type) {
        return Arrays.stream(type.getFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers()))
                .toArray(Field[]::new);
    }
}
