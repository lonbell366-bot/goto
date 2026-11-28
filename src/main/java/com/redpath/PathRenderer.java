package com.redpath;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

public class PathRenderer {

    private static final float RED = 1.0F;
    private static final float GREEN = 0.08F;
    private static final float BLUE = 0.08F;
    private static final float ALPHA = 1.0F;

    public static void render(WorldRenderContext context, List<Vec3d> path, int targetX, int targetZ) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) return;

        Vec3d cameraPos = context.camera().getPos();
        float tickDelta = context.tickCounter().getTickDelta(true);
        Vec3d playerPos = client.player.getLerpedPos(tickDelta).add(0, 0.25, 0);

        matrices.push();
        matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        RenderSystem.lineWidth(3.5F);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);

        Vec3d lastPoint = playerPos;

        if (path != null && !path.isEmpty()) {
            for (Vec3d point : path) {
                addLine(buffer, matrix, lastPoint, point);
                lastPoint = point;
            }
        }

        double remX = (targetX + 0.5) - lastPoint.x;
        double remZ = (targetZ + 0.5) - lastPoint.z;
        double remDist = Math.hypot(remX, remZ);

        if (remDist > 2.5) {
            double clampedDist = Math.min(remDist, 120.0);
            double scale = clampedDist / remDist;
            Vec3d farPoint = new Vec3d(
                lastPoint.x + remX * scale,
                lastPoint.y,
                lastPoint.z + remZ * scale
            );
            addLine(buffer, matrix, lastPoint, farPoint);
        }

        double distToTarget = Math.hypot((targetX + 0.5) - playerPos.x, (targetZ + 0.5) - playerPos.z);
        if (distToTarget <= 200.0) {
            double tx = targetX + 0.5;
            double tz = targetZ + 0.5;
            double baseY = Math.max(client.world.getBottomY(), playerPos.y - 20);
            double topY = baseY + 120;
            addLine(buffer, matrix, new Vec3d(tx, baseY, tz), new Vec3d(tx, topY, tz));
        }

        BuiltBuffer built = buffer.endNullable();
        if (built != null) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.lineWidth(1.0F);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        matrices.pop();
    }

    private static void addLine(BufferBuilder buffer, Matrix4f matrix, Vec3d start, Vec3d end) {
        buffer.vertex(matrix, (float) start.x, (float) start.y, (float) start.z)
            .color(RED, GREEN, BLUE, ALPHA);
        buffer.vertex(matrix, (float) end.x, (float) end.y, (float) end.z)
            .color(RED, GREEN, BLUE, ALPHA);
    }
}
