package com.wpanda.herdeiroflamel;

import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@Mod(HerdeiroFlamel.MOD_ID)
public class HerdeiroFlamel {
    public static final String MOD_ID = "herdeiro_flamel";
    private static final String KEY_TEMP = "herdeiro_flamel_temp";
    private static final String KEY_PREV = "herdeiro_flamel_prev";

    public HerdeiroFlamel() {
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::registerCommands);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::aoFecharContainer);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::aoEntrar);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::aoSair);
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

        // Se sobrou algo de uma abertura anterior, restaura antes.
        restaurar(player);

        ItemStack anterior = player.getMainHandItem().copy();
        player.getPersistentData().put(KEY_PREV, anterior.saveOptional(player.registryAccess()));

        ItemStack mesa = new ItemStack(tablet.get());
        CompoundTag marca = new CompoundTag();
        marca.putBoolean(KEY_TEMP, true);
        mesa.set(DataComponents.CUSTOM_DATA, CustomData.of(marca));

        player.setItemInHand(InteractionHand.MAIN_HAND, mesa);
        mesa.use(player.level(), player, InteractionHand.MAIN_HAND);

        // Se a tela não abriu, devolve o item na hora.
        if (player.containerMenu == player.inventoryMenu) {
            restaurar(player);
            return 0;
        }
        return 1;
    }

    private static boolean ehTemporaria(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(KEY_TEMP);
    }

    private static void restaurar(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(KEY_PREV)) {
            return;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (ehTemporaria(inv.getItem(i))) {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        ItemStack anterior = ItemStack.parseOptional(player.registryAccess(), data.getCompound(KEY_PREV));
        data.remove(KEY_PREV);
        if (!anterior.isEmpty()) {
            if (player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, anterior);
            } else if (!player.getInventory().add(anterior)) {
                player.drop(anterior, false);
            }
        }
    }

    private static void aoFecharContainer(PlayerContainerEvent.Close event) {
        Player p = event.getEntity();
        if (p instanceof ServerPlayer sp) {
            restaurar(sp);
        }
    }

    private static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            restaurar(sp);
        }
    }

    private static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            restaurar(sp);
        }
    }
}
