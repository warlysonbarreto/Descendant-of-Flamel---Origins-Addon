package com.wpanda.herdeiroflamel;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.RenderType;

public class TipoRender extends RenderType {
    private TipoRender(String nome, VertexFormat formato, VertexFormat.Mode modo, int buffer,
                       boolean afeta, boolean ordena, Runnable inicio, Runnable fim) {
        super(nome, formato, modo, buffer, afeta, ordena, inicio, fim);
    }

    public static final RenderType LINHAS = create(
        "herdeiro_flamel_linhas",
        DefaultVertexFormat.POSITION_COLOR_NORMAL,
        VertexFormat.Mode.LINES,
        1536,
        false,
        false,
        RenderType.CompositeState.builder()
            .setShaderState(RENDERTYPE_LINES_SHADER)
            .setLineState(new LineStateShard(OptionalDouble.of(1.5)))
            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setOutputState(ITEM_ENTITY_TARGET)
            .setWriteMaskState(COLOR_WRITE)
            .setCullState(NO_CULL)
            .setDepthTestState(NO_DEPTH_TEST)
            .createCompositeState(false));
}
