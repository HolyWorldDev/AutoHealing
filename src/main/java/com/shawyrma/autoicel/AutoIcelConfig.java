package com.shawyrma.autoicel;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.MathHelper;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AutoIcelConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    public int radius = 5;
    public int healthThreshold = 20;
    public boolean requireLineOfSight = true;
    public int cooldownTicks = 12;
    public double aimYOffset = 0.75D;
    public double pitchCompensationDegrees = 20.0D;

    public static AutoIcelConfig load() {
        Path path = path();

        try {
            if (!Files.exists(path)) {
                AutoIcelConfig config = new AutoIcelConfig();
                config.save();
                return config;
            }

            try (Reader reader = Files.newBufferedReader(path)) {
                AutoIcelConfig config = GSON.fromJson(reader, AutoIcelConfig.class);
                if (config == null) {
                    config = new AutoIcelConfig();
                }

                config.sanitize();
                config.save();
                return config;
            }
        } catch (Exception exception) {
            AutoIcelMod.LOGGER.warn("Could not load AutoIcel config, using defaults", exception);
            AutoIcelConfig config = new AutoIcelConfig();
            config.save();
            return config;
        }
    }

    public void save() {
        sanitize();
        Path path = path();

        try {
            Files.createDirectories(path.getParent());

            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(this, writer);
            }
        } catch (Exception exception) {
            AutoIcelMod.LOGGER.warn("Could not save AutoIcel config", exception);
        }
    }

    public void sanitize() {
        radius = MathHelper.clamp(radius, 1, 5);
        healthThreshold = MathHelper.clamp(healthThreshold, 1, 20);
        cooldownTicks = MathHelper.clamp(cooldownTicks, 1, 100);
        aimYOffset = MathHelper.clamp(aimYOffset, 0.1D, 1.8D);
        pitchCompensationDegrees = MathHelper.clamp(pitchCompensationDegrees, -20.0D, 45.0D);
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("autoicel.json");
    }
}
