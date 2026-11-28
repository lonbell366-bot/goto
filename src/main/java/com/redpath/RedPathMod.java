package com.redpath;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Collections;
import java.util.List;

public class RedPathMod implements ClientModInitializer {

    private static Integer targetX = null;
    private static Integer targetZ = null;
    private static RegistryKey<World> targetDimension = null;
    private static List<Vec3d> currentPath = Collections.emptyList();

    private static int tickCounter = 0;
    private static BlockPos lastCalcPos = null;

    @Override
    public void onInitializeClient() {
        registerCommands();
        registerTickHandler();
        WorldRenderEvents.LAST.register(context -> {
            if (targetX != null && targetZ != null) {
                PathRenderer.render(context, currentPath, targetX, targetZ);
            }
        });
    }

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("goto")
                .then(ClientCommandManager.literal("stop")
                    .executes(context -> {
                        clearTarget();
                        context.getSource().sendFeedback(Text.literal("§c[RedPath] §fĐã tắt chỉ đường."));
                        return 1;
                    }))
                .then(ClientCommandManager.argument("x", IntegerArgumentType.integer())
                    .then(ClientCommandManager.argument("z", IntegerArgumentType.integer())
                        .executes(context -> {
                            int x = IntegerArgumentType.getInteger(context, "x");
                            int z = IntegerArgumentType.getInteger(context, "z");

                            MinecraftClient client = MinecraftClient.getInstance();
                            if (client.world == null || client.player == null) {
                                return 0;
                            }

                            targetX = x;
                            targetZ = z;
                            targetDimension = client.world.getRegistryKey();
                            lastCalcPos = null;
                            tickCounter = 0;

                            currentPath = PathFinder.findPath(client.world, client.player.getBlockPos(), targetX, targetZ);

                            context.getSource().sendFeedback(
                                Text.literal("§c[RedPath] §fĐang chỉ đường tới §e(" + x + ", " + z + ")§f. Gõ §7/goto stop §fđể tắt.")
                            );
                            return 1;
                        }))));
        });
    }

    private void registerTickHandler() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (targetX == null || targetZ == null) return;

            if (client.world == null || client.player == null) {
                clearTarget();
                return;
            }

            if (targetDimension != null && !client.world.getRegistryKey().equals(targetDimension)) {
                clearTarget();
                return;
            }

            double dx = (targetX + 0.5) - client.player.getX();
            double dz = (targetZ + 0.5) - client.player.getZ();
            double dist = Math.hypot(dx, dz);

            if (dist < 3.0) {
                client.player.sendMessage(Text.literal("§a[RedPath] Đã đến toạ độ (" + targetX + ", " + targetZ + ")!"), true);
                clearTarget();
                return;
            }

            client.player.sendMessage(
                Text.literal("§cĐích: §f(" + targetX + ", " + targetZ + ") §7| §eCòn " + (int) Math.round(dist) + "m"),
                true
            );

            tickCounter++;
            BlockPos currentPos = client.player.getBlockPos();
            if (tickCounter >= 10 || lastCalcPos == null || lastCalcPos.getSquaredDistance(currentPos) >= 4) {
                tickCounter = 0;
                lastCalcPos = currentPos;
                currentPath = PathFinder.findPath(client.world, currentPos, targetX, targetZ);
            }
        });
    }

    public static void clearTarget() {
        targetX = null;
        targetZ = null;
        targetDimension = null;
        currentPath = Collections.emptyList();
        lastCalcPos = null;
    }
}
