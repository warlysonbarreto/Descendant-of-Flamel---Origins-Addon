package com.wpanda.herdeiroflamel;

import com.mojang.brigadier.context.CommandContext;
import java.math.BigInteger;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import moze_intel.projecte.api.proxy.IEMCProxy;
import moze_intel.projecte.gameObjs.container.TransmutationContainer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(HerdeiroFlamel.MOD_ID)
public class HerdeiroFlamel {
    public static final String MOD_ID = "herdeiro_flamel";

    // Quanto do EMC você recebe na conversão (100 = tudo, 90 = perde 10%).
    private static final int PERCENTUAL_EMC = 100;

    public HerdeiroFlamel() {
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::registerCommands);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("herdeiro_flamel")
                .then(Commands.literal("mesa").executes(HerdeiroFlamel::abrirMesa))
                .then(Commands.literal("converter").executes(HerdeiroFlamel::converter))
        );
    }

    private static int abrirMesa(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            return 0;
        }
        player.openMenu(
            new SimpleMenuProvider(
                (id, inv, p) -> new TransmutationContainer(id, inv),
                Component.translatable("block.projecte.transmutation_table")),
            buf -> buf.writeBoolean(false));
        return 1;
    }

    private static int converter(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            return 0;
        }
        ItemStack mao = player.getMainHandItem();
        if (mao.isEmpty()) {
            aviso(player, "Segure um item para converter em EMC.");
            return 0;
        }
        if (mao.getCapability(PECapabilities.EMC_HOLDER_ITEM_CAPABILITY) != null) {
            aviso(player, "Esse item guarda EMC e não pode ser convertido.");
            return 0;
        }
        long valor = IEMCProxy.INSTANCE.getSellValue(mao);
        if (valor <= 0) {
            aviso(player, "Esse item não tem valor de EMC.");
            return 0;
        }
        IKnowledgeProvider conhecimento = player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY);
        if (conhecimento == null) {
            return 0;
        }

        BigInteger total = BigInteger.valueOf(valor)
            .multiply(BigInteger.valueOf(mao.getCount()))
            .multiply(BigInteger.valueOf(PERCENTUAL_EMC))
            .divide(BigInteger.valueOf(100));

        ItemInfo info = IEMCProxy.INSTANCE.getPersistentInfo(ItemInfo.fromStack(mao));
        boolean aprendeu = conhecimento.addKnowledge(info);
        conhecimento.setEmc(conhecimento.getEmc().add(total));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        if (aprendeu) {
            conhecimento.syncKnowledgeChange(player, info, true);
        }
        conhecimento.syncEmc(player);
        aviso(player, "+" + total + " EMC");
        return 1;
    }

    private static void aviso(ServerPlayer player, String texto) {
        player.displayClientMessage(Component.literal(texto), true);
    }
}
