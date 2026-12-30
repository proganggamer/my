package com.example.spcombat;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class SpCombatClient implements ClientModInitializer {
    // Settings you can change
    private static final double AIM_EXTRA_RANGE = 1.5; // blocks beyond your attack reach
    private static final float AIM_FOV = 30f;          // max degrees from crosshair
    private static final float AIM_SPEED = 6f;         // max degrees turned per tick
    private static final float MIN_COOLDOWN = 1.0f;    // 1.0 = fully charged hit

    private boolean aimOn = false;
    private boolean triggerOn = false;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("spcombat", "main"));
        KeyMapping aimKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spcombat.aim", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, category));
        KeyMapping triggerKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spcombat.trigger", InputConstants.Type.KEYBOARD, InputConstants.KEY_Y, category));

        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            while (aimKey.consumeClick()) {
                aimOn = !aimOn;
                say(mc, "Aim assist: " + (aimOn ? "ON" : "OFF"));
            }
            while (triggerKey.consumeClick()) {
                triggerOn = !triggerOn;
                say(mc, "Triggerbot: " + (triggerOn ? "ON" : "OFF"));
            }

            LocalPlayer player = mc.player;
            if (player == null || mc.level == null || mc.gui.screen() != null) return;
            if (!isPrivateSingleplayer(mc) || player.isSpectator()) return;

            if (aimOn) aim(mc, player);
            if (triggerOn) trigger(mc, player);
        });
    }

    /** True only for your own world that is not opened to LAN. */
    private static boolean isPrivateSingleplayer(Minecraft mc) {
        return mc.hasSingleplayerServer()
                && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished();
    }

    /** Hostile mobs only. */
    private static boolean isTarget(LocalPlayer player, Entity entity) {
        return entity instanceof Enemy
                && entity instanceof LivingEntity living
                && living.isAlive()
                && !living.isInvisible()
                && player.hasLineOfSight(living);
    }

    private static void aim(Minecraft mc, LocalPlayer player) {
        double range = player.entityInteractionRange() + AIM_EXTRA_RANGE;
        Vec3 eye = player.getEyePosition();
        float bestAngle = AIM_FOV;
        float bestYaw = 0f;
        float bestPitch = 0f;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!isTarget(player, entity) || player.distanceTo(entity) > range) continue;

            // Aim at roughly chest height
            double dx = entity.getX() - eye.x;
            double dy = entity.getY() + entity.getBbHeight() * 0.65 - eye.y;
            double dz = entity.getZ() - eye.z;

            float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            float yawDiff = Mth.wrapDegrees(yaw - player.getYRot());
            float pitchDiff = pitch - player.getXRot();
            float angle = (float) Math.sqrt(yawDiff * yawDiff + pitchDiff * pitchDiff);

            if (angle < bestAngle) {
                bestAngle = angle;
                bestYaw = yawDiff;
                bestPitch = pitchDiff;
            }
        }

        if (bestAngle < AIM_FOV) {
                       player.setYRot(player.getYRot() + Math.clamp(bestYaw, -AIM_SPEED, AIM_SPEED));
            player.setXRot(Math.clamp(
                    player.getXRot() + Math.clamp(bestPitch, -AIM_SPEED, AIM_SPEED), -90f, 90f));
        }
    }

    private static void trigger(Minecraft mc, LocalPlayer player) {
        if (player.isUsingItem()) return; // eating, blocking, drawing a bow
        if (player.getAttackStrengthScale(0f) < MIN_COOLDOWN) return;
        if (mc.hitResult instanceof EntityHitResult hit && isTarget(player, hit.getEntity())) {
            // Same as pressing your attack key once
            KeyMapping.click(KeyMappingHelper.getBoundKeyOf(mc.options.keyAttack));
        }
    }

    private static void say(Minecraft mc, String text) {
        if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(text));
    }
}
