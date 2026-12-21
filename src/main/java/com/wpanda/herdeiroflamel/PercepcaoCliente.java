package com.wpanda.herdeiroflamel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;

public final class PercepcaoCliente {
    private static final int RAIO = 11;
    private static List<BlockPos> minerios = new ArrayList<>();
    private static List<BlockPos> baus = new ArrayList<>();
    private static int contador = 0;

    private PercepcaoCliente() {
    }

    public static void registrar() {
        NeoForge.EVENT_BUS.addListener(PercepcaoCliente::aoTick);
        NeoForge.EVENT_BUS.addListener(PercepcaoCliente::aoRenderizar);
    }

    private static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer jogador = mc.player;
        ClientLevel mundo = mc.level;
        if (jogador == null || mundo == null || !PercepcaoEstado.ativo) {
            minerios = new ArrayList<>();
            baus = new ArrayList<>();
            return;
        }
        if (++contador % 10 != 0) {
            return;
        }
        List<BlockPos> novosMinerios = new ArrayList<>();
        List<BlockPos> novosBaus = new ArrayList<>();
        BlockPos centro = jogador.blockPosition();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -RAIO; dx <= RAIO; dx++) {
            for (int dy = -RAIO; dy <= RAIO; dy++) {
                for (int dz = -RAIO; dz <= RAIO; dz++) {
                    if (dx * dx + dy * dy + dz * dz > RAIO * RAIO) {
                        continue;
                    }
                    m.set(centro.getX() + dx, centro.getY() + dy, centro.getZ() + dz);
                    BlockState estado = mundo.getBlockState(m);
                    if (estado.isAir()) {
                        continue;
                    }
                    if (ehBau(estado)) {
                        novosBaus.add(m.immutable());
                    } else if (estado.is(Tags.Blocks.ORES)) {
                        novosMinerios.add(m.immutable());
                    }
                }
            }
        }
        minerios = novosMinerios;
        baus = novosBaus;
    }

    private static boolean ehBau(BlockState estado) {
        return estado.getBlock() instanceof ChestBlock
            || estado.getBlock() instanceof BarrelBlock
            || estado.is(Tags.Blocks.CHESTS)
            || estado.is(Tags.Blocks.BARRELS);
    }

    private static void aoRenderizar(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (!PercepcaoEstado.ativo || (minerios.isEmpty() && baus.isEmpty())) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.lineWidth(1.5f);

        BufferBuilder buffer = Tesselator.getInstance()
            .begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        for (BlockPos p : minerios) {
            cubo(pose, buffer, p, 1.0f, 0.85f, 0.30f, 0.55f);
        }
        for (BlockPos p : baus) {
            cubo(pose, buffer, p, 0.75f, 0.45f, 1.0f, 0.55f);
        }
        pose.popPose();

        MeshData malha = buffer.build();
        if (malha != null) {
            BufferUploader.drawWithShader(malha);
        }

        RenderSystem.lineWidth(1.0f);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void cubo(PoseStack pose, VertexConsumer vc, BlockPos p,
                             float r, float g, float b, float a) {
        LevelRenderer.renderLineBox(pose, vc,
            p.getX(), p.getY(), p.getZ(),
            p.getX() + 1.0, p.getY() + 1.0, p.getZ() + 1.0,
            r, g, b, a);
    }
}
