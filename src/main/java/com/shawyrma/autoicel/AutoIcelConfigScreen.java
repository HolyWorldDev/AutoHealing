package com.shawyrma.autoicel;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

public final class AutoIcelConfigScreen extends Screen {
    private final Screen parent;
    private final AutoIcelConfig config;

    private ButtonWidget enabledButton;
    private ButtonWidget lineOfSightButton;

    public AutoIcelConfigScreen(Screen parent) {
        super(Text.translatable("screen.autoicel.title"));
        this.parent = parent;
        this.config = AutoIcelMod.getConfig();
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int y = Math.max(28, height / 2 - 106);

        enabledButton = ButtonWidget.builder(enabledText(), button -> {
            config.enabled = !config.enabled;
            config.save();
            button.setMessage(enabledText());
        }).dimensions(centerX - 100, y, 200, 20).build();
        addDrawableChild(enabledButton);

        addDrawableChild(new RadiusSlider(centerX - 100, y + 26, 200, 20, config));
        addDrawableChild(new HealthSlider(centerX - 100, y + 52, 200, 20, config));

        lineOfSightButton = ButtonWidget.builder(lineOfSightText(), button -> {
            config.requireLineOfSight = !config.requireLineOfSight;
            config.save();
            button.setMessage(lineOfSightText());
        }).dimensions(centerX - 100, y + 78, 200, 20).build();
        addDrawableChild(lineOfSightButton);

        addDrawableChild(new CooldownSlider(centerX - 100, y + 104, 200, 20, config));
        addDrawableChild(new AimYOffsetSlider(centerX - 100, y + 130, 200, 20, config));
        addDrawableChild(new PitchCompensationSlider(centerX - 100, y + 156, 200, 20, config));

        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.autoicel.done"), button -> close())
                .dimensions(centerX - 100, y + 190, 200, 20)
                .build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0x99000000);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.autoicel.banner"), width / 2, Math.max(4, height / 2 - 154), 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, Math.max(12, height / 2 - 132), 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        config.save();

        if (client != null) {
            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private Text enabledText() {
        return Text.translatable("screen.autoicel.enabled", stateText(config.enabled));
    }

    private Text lineOfSightText() {
        return Text.translatable("screen.autoicel.line_of_sight", stateText(config.requireLineOfSight));
    }

    private Text stateText(boolean value) {
        return Text.translatable(value ? "screen.autoicel.state_on" : "screen.autoicel.state_off");
    }

    private static final class RadiusSlider extends SliderWidget {
        private final AutoIcelConfig config;

        private RadiusSlider(int x, int y, int width, int height, AutoIcelConfig config) {
            super(x, y, width, height, Text.empty(), (config.radius - 1) / 4.0D);
            this.config = config;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("screen.autoicel.radius", config.radius));
        }

        @Override
        protected void applyValue() {
            config.radius = MathHelper.clamp(1 + (int) Math.round(value * 4.0D), 1, 5);
            config.save();
            updateMessage();
        }
    }

    private static final class HealthSlider extends SliderWidget {
        private final AutoIcelConfig config;

        private HealthSlider(int x, int y, int width, int height, AutoIcelConfig config) {
            super(x, y, width, height, Text.empty(), (config.healthThreshold - 1) / 19.0D);
            this.config = config;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("screen.autoicel.health", config.healthThreshold));
        }

        @Override
        protected void applyValue() {
            config.healthThreshold = MathHelper.clamp(1 + (int) Math.round(value * 19.0D), 1, 20);
            config.save();
            updateMessage();
        }
    }

    private static final class CooldownSlider extends SliderWidget {
        private final AutoIcelConfig config;

        private CooldownSlider(int x, int y, int width, int height, AutoIcelConfig config) {
            super(x, y, width, height, Text.empty(), (config.cooldownTicks - 1) / 99.0D);
            this.config = config;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("screen.autoicel.cooldown", config.cooldownTicks));
        }

        @Override
        protected void applyValue() {
            config.cooldownTicks = MathHelper.clamp(1 + (int) Math.round(value * 99.0D), 1, 100);
            config.save();
            updateMessage();
        }
    }

    private static final class AimYOffsetSlider extends SliderWidget {
        private final AutoIcelConfig config;

        private AimYOffsetSlider(int x, int y, int width, int height, AutoIcelConfig config) {
            super(x, y, width, height, Text.empty(), (config.aimYOffset - 0.1D) / 1.7D);
            this.config = config;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable(
                    "screen.autoicel.aim_y_offset",
                    String.format(Locale.ROOT, "%.2f", config.aimYOffset)
            ));
        }

        @Override
        protected void applyValue() {
            config.aimYOffset = MathHelper.clamp(0.1D + value * 1.7D, 0.1D, 1.8D);
            config.save();
            updateMessage();
        }
    }

    private static final class PitchCompensationSlider extends SliderWidget {
        private final AutoIcelConfig config;

        private PitchCompensationSlider(int x, int y, int width, int height, AutoIcelConfig config) {
            super(x, y, width, height, Text.empty(), (config.pitchCompensationDegrees + 20.0D) / 65.0D);
            this.config = config;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable(
                    "screen.autoicel.pitch_compensation",
                    (int) Math.round(config.pitchCompensationDegrees)
            ));
        }

        @Override
        protected void applyValue() {
            config.pitchCompensationDegrees = MathHelper.clamp(-20.0D + value * 65.0D, -20.0D, 45.0D);
            config.save();
            updateMessage();
        }
    }
}
