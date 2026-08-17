package com.shawyrma.autoicel;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class AutoIcelMod implements ClientModInitializer {
    public static final String MOD_ID = "autoicel";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final String KEY_CATEGORY = "key.categories.autoicel.main";

    private static AutoIcelConfig config;
    private static KeyBinding openConfigKey;
    private static KeyBinding toggleKey;

    private final Set<UUID> handledDrinkers = new HashSet<>();
    private int throwCooldownTicks;
    private int restoreDelayTicks;
    private int restoreSelectedSlot = -1;
    private int swapBackScreenSlot = -1;
    private int swapBackHotbarButton = -1;

    public static AutoIcelConfig getConfig() {
        if (config == null) {
            config = AutoIcelConfig.load();
        }

        return config;
    }

    @Override
    public void onInitializeClient() {
        config = AutoIcelConfig.load();

        openConfigKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autoicel.open_config",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_O,
                KEY_CATEGORY
        ));

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autoicel.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                KEY_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndClientTick);
    }

    private void onEndClientTick(MinecraftClient client) {
        while (openConfigKey.wasPressed()) {
            client.setScreen(new AutoIcelConfigScreen(client.currentScreen));
        }

        while (toggleKey.wasPressed()) {
            config.enabled = !config.enabled;
            config.save();
            sendStatus(client, Text.translatable(config.enabled
                    ? "message.autoicel.enabled"
                    : "message.autoicel.disabled"));
        }

        if (client.world == null || client.player == null || client.interactionManager == null) {
            handledDrinkers.clear();
            clearPendingRestore();
            return;
        }

        if (client.currentScreen != null) {
            return;
        }

        processPendingRestore(client);
        if (hasPendingRestore()) {
            return;
        }

        pruneHandledDrinkers(client);

        if (!config.enabled || client.player.isUsingItem()) {
            return;
        }

        if (throwCooldownTicks > 0) {
            throwCooldownTicks--;
            return;
        }

        PlayerEntity target = findTarget(client);
        if (target == null) {
            return;
        }

        if (throwPotionAt(client, target)) {
            handledDrinkers.add(target.getUuid());
            throwCooldownTicks = config.cooldownTicks;
        } else {
            throwCooldownTicks = 20;
        }
    }

    private PlayerEntity findTarget(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return null;
        }

        double maxDistanceSquared = config.radius * config.radius;

        return client.world.getPlayers().stream()
                .filter(candidate -> candidate != player)
                .filter(LivingEntity::isAlive)
                .filter(candidate -> !candidate.isSpectator())
                .filter(candidate -> !handledDrinkers.contains(candidate.getUuid()))
                .filter(candidate -> player.squaredDistanceTo(candidate) <= maxDistanceSquared)
                .filter(candidate -> candidate.getHealth() <= config.healthThreshold)
                .filter(candidate -> !config.requireLineOfSight || player.canSee(candidate))
                .filter(AutoIcelMod::isDrinkingHealingPotion)
                .min(Comparator.comparingDouble(player::squaredDistanceTo))
                .orElse(null);
    }

    private boolean throwPotionAt(MinecraftClient client, PlayerEntity target) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) {
            return false;
        }

        PlayerInventory inventory = player.getInventory();
        int inventorySlot = findSplashHealingPotion(inventory);
        if (inventorySlot < 0) {
            sendStatus(client, Text.translatable("message.autoicel.no_potion"));
            return false;
        }

        int originalSelectedSlot = inventory.selectedSlot;
        int useHotbarSlot = inventorySlot;
        int inventoryScreenSlot = -1;

        if (inventorySlot >= 9) {
            inventoryScreenSlot = inventoryIndexToScreenSlot(inventorySlot);
            client.interactionManager.clickSlot(
                    player.currentScreenHandler.syncId,
                    inventoryScreenSlot,
                    originalSelectedSlot,
                    SlotActionType.SWAP,
                    player
            );
            useHotbarSlot = originalSelectedSlot;
        }

        inventory.selectedSlot = useHotbarSlot;
        aimAtTarget(player, target);

        ActionResult result = client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        boolean accepted = result.isAccepted();
        if (accepted) {
            player.swingHand(Hand.MAIN_HAND);
        }

        scheduleRestore(originalSelectedSlot, inventoryScreenSlot, originalSelectedSlot, accepted ? 3 : 1);
        return accepted;
    }

    private void aimAtTarget(ClientPlayerEntity player, PlayerEntity target) {
        Vec3d eyePos = player.getEyePos();
        double targetX = target.getX();
        double targetY = target.getY() + target.getHeight() * config.aimYOffset;
        double targetZ = target.getZ();

        double dx = targetX - eyePos.x;
        double dy = targetY - eyePos.y;
        double dz = targetZ - eyePos.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontalDistance));
        pitch = MathHelper.clamp((float) (pitch + config.pitchCompensationDegrees), -90.0F, 90.0F);

        player.setYaw(yaw);
        player.setPitch(pitch);
        player.setHeadYaw(yaw);
        player.setBodyYaw(yaw);
    }

    private static boolean isDrinkingHealingPotion(PlayerEntity player) {
        if (!player.isUsingItem()) {
            return false;
        }

        ItemStack activeStack = player.getActiveItem();
        return activeStack.isOf(Items.POTION) && isHealingPotion(activeStack);
    }

    private static boolean isSplashHealingPotion(ItemStack stack) {
        return stack.isOf(Items.SPLASH_POTION) && isHealingPotion(stack);
    }

    private static boolean isHealingPotion(ItemStack stack) {
        PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
        return contents != null
                && (contents.matches(Potions.HEALING) || contents.matches(Potions.STRONG_HEALING));
    }

    private static int findSplashHealingPotion(PlayerInventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            if (isSplashHealingPotion(inventory.getStack(slot))) {
                return slot;
            }
        }

        for (int slot = 9; slot < 36; slot++) {
            if (isSplashHealingPotion(inventory.getStack(slot))) {
                return slot;
            }
        }

        return -1;
    }

    private static int inventoryIndexToScreenSlot(int inventoryIndex) {
        return inventoryIndex;
    }

    private void pruneHandledDrinkers(MinecraftClient client) {
        handledDrinkers.removeIf(uuid -> client.world == null || client.world.getPlayers().stream()
                .noneMatch(player -> player.getUuid().equals(uuid) && isDrinkingHealingPotion(player)));
    }

    private void processPendingRestore(MinecraftClient client) {
        if (!hasPendingRestore() || client.player == null || client.interactionManager == null || client.currentScreen != null) {
            return;
        }

        restoreDelayTicks--;
        if (restoreDelayTicks > 0) {
            return;
        }

        if (swapBackScreenSlot >= 0) {
            client.interactionManager.clickSlot(
                    client.player.currentScreenHandler.syncId,
                    swapBackScreenSlot,
                    swapBackHotbarButton,
                    SlotActionType.SWAP,
                    client.player
            );
        }

        if (restoreSelectedSlot >= 0 && restoreSelectedSlot < 9) {
            client.player.getInventory().selectedSlot = restoreSelectedSlot;
        }

        clearPendingRestore();
    }

    private void scheduleRestore(int selectedSlot, int screenSlot, int hotbarButton, int delayTicks) {
        restoreSelectedSlot = selectedSlot;
        swapBackScreenSlot = screenSlot;
        swapBackHotbarButton = hotbarButton;
        restoreDelayTicks = Math.max(1, delayTicks);
    }

    private boolean hasPendingRestore() {
        return restoreDelayTicks > 0;
    }

    private void clearPendingRestore() {
        restoreDelayTicks = 0;
        restoreSelectedSlot = -1;
        swapBackScreenSlot = -1;
        swapBackHotbarButton = -1;
    }

    private static void sendStatus(MinecraftClient client, Text text) {
        if (client.player != null) {
            client.player.sendMessage(text, true);
        }
    }
}
