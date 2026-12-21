package com.wpanda.herdeiroflamel;

import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(HerdeiroFlamel.MOD_ID)
public class HerdeiroFlamel {
    public static final String MOD_ID = "herdeiro_flamel";

    public HerdeiroFlamel() {
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::registerCommands);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("herdeiro_flamel")
                .then(Commands.literal("mesa").executes(HerdeiroFlamel::abrirMesa))
        );
    }

    private static int abrirMesa(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            return 0;
        }
        Optional<Item> tablet = BuiltInRegistries.ITEM.getOptional(
            ResourceLocation.fromNamespaceAndPath("projecte", "transmutation_tablet"));
        if (tablet.isEmpty()) {
            player.sendSystemMessage(Component.literal("ProjectE não encontrado."));
            return 0;
        }
        ItemStack anterior = player.getMainHandItem();
        ItemStack mesa = new ItemStack(tablet.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, mesa);
        mesa.use(player.level(), player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, anterior);
        return 1;
    }
}
