package com.wpanda.herdeiroflamel;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record PercepcaoPayload(boolean ativo) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<PercepcaoPayload> TYPE =
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HerdeiroFlamel.MOD_ID, "percepcao"));
    public static final StreamCodec<ByteBuf, PercepcaoPayload> CODEC =
        ByteBufCodecs.BOOL.map(PercepcaoPayload::new, PercepcaoPayload::ativo);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
