package com.wpanda.herdeiroflamel;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import moze_intel.projecte.api.ItemInfo;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import moze_intel.projecte.api.proxy.IEMCProxy;
import moze_intel.projecte.gameObjs.container.TransmutationContainer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;

@Mod(HerdeiroFlamel.MOD_ID)
public class HerdeiroFlamel {
    public static final String MOD_ID = "herdeiro_flamel";
    private static final Logger LOG = LogUtils.getLogger();

    // Conversão rápida: quanto do EMC você recebe (100 = tudo, 90 = perde 10%).
    private static final int PERCENTUAL_EMC = 100;

    // Percepção Gananciosa: contras.
    private static final int FOME_MINIMA = 7;
    private static final float EXAUSTAO_POR_CICLO = 0.05f;

    private static final ResourceLocation PODER_PERCEPCAO =
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "percepcao_gananciosa");
    private static final Set<UUID> ATIVOS = new HashSet<>();
    private static Method hasPower;
    private static boolean tentouReflexao;

    public HerdeiroFlamel(IEventBus modBus) {
        modBus.addListener(HerdeiroFlamel::registrarPayloads);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::registerCommands);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::aoTick);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::aoEntrar);
        NeoForge.EVENT_BUS.addListener(HerdeiroFlamel::aoSair);
                TrocaEquivalente.registrar();
                Vantagens.registrar();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            PercepcaoCliente.registrar();
        }
    }

    private static void registrarPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(PercepcaoPayload.TYPE, PercepcaoPayload.CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> PercepcaoEstado.ativo = payload.ativo()));
    }

    // ---------- Percepção Gananciosa (servidor) ----------

    private static void aoTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.tickCount % 10 != 0) {
            return;
        }
        boolean ativo = segurandoAmetista(sp)
            && sp.getFoodData().getFoodLevel() >= FOME_MINIMA
            && temPoder(sp, PODER_PERCEPCAO);
        if (ativo) {
            sp.causeFoodExhaustion(EXAUSTAO_POR_CICLO);
        }
        boolean antes = ATIVOS.contains(sp.getUUID());
        if (ativo != antes) {
            if (ativo) {
                ATIVOS.add(sp.getUUID());
            } else {
                ATIVOS.remove(sp.getUUID());
            }
            PacketDistributor.sendToPlayer(sp, new PercepcaoPayload(ativo));
        }
    }

    private static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            ATIVOS.remove(sp.getUUID());
            PacketDistributor.sendToPlayer(sp, new PercepcaoPayload(false));
        }
    }

    private static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        ATIVOS.remove(event.getEntity().getUUID());
    }

    private static boolean segurandoAmetista(ServerPlayer p) {
        return p.getMainHandItem().is(Items.AMETHYST_SHARD) || p.getOffhandItem().is(Items.AMETHYST_SHARD);
    }

    // Pergunta ao NeoOrigins se o jogador tem o poder (por reflexão, sem depender dele na compilação).
    private static boolean temPoder(ServerPlayer p, ResourceLocation poder) {
        try {
            if (hasPower == null) {
                if (tentouReflexao) {
                    return false;
                }
                tentouReflexao = true;
                Class<?> api = Class.forName("com.cyberday1.neoorigins.api.NeoOriginsAPI");
                for (Method m : api.getMethods()) {
                    if (m.getName().equals("hasPower") && m.getParameterCount() == 2) {
                        hasPower = m;
                        break;
                    }
                }
                if (hasPower == null) {
                    LOG.warn("[herdeiro_flamel] NeoOriginsAPI.hasPower não encontrado.");
                    return false;
                }
            }
            return (boolean) hasPower.invoke(null, p, poder);
        } catch (Throwable t) {
            if (hasPower != null) {
                LOG.warn("[herdeiro_flamel] Falha ao consultar o NeoOrigins: {}", t.toString());
                hasPower = null;
            }
            return false;
        }
    }

    // ---------- Comandos (Mesa Portátil e Conversão rápida) ----------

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
        if (player.isShiftKeyDown()) {
            return converter(ctx);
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
