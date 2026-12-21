package com.wpanda.herdeiroflamel;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.math.BigInteger;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;

public final class TrocaEquivalente {
    private static final Logger LOG = LogUtils.getLogger();

    // ---- Ajustes ----
    private static final int EMC_POR_MANA = 100;
    private static final int PERDA_AMBIENTE_PERCENT = 20;
    private static final int MANA_MAX_POR_CICLO = 5;
    private static final int CICLO_TICKS = 20;

    private static final ResourceLocation PODER =
        ResourceLocation.fromNamespaceAndPath(HerdeiroFlamel.MOD_ID, "troca_equivalente");

    private static Method hasPower;
    private static boolean tentouPoder;

    private static Method getPlayerMahou;
    private static Method getStoredMana;
    private static Method setStoredMana;
    private static Method getMaxMana;
    private static Method hasMagic;
    private static Method updateClientMahou;
    private static boolean mahouPronto;
    private static boolean mahouFalhou;
    private static boolean avisouErro;

    private TrocaEquivalente() {
    }

    public static void registrar() {
        LOG.info("[herdeiro_flamel] Troca Equivalente registrada.");
        NeoForge.EVENT_BUS.addListener(TrocaEquivalente::aoTick);
        NeoForge.EVENT_BUS.addListener(TrocaEquivalente::aoRegistrarComandos);
    }

    private static void aoRegistrarComandos(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("herdeiro_flamel")
                .then(Commands.literal("diagnostico").executes(ctx -> diagnostico(ctx.getSource()))));
    }

    private static void aoTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.tickCount % CICLO_TICKS != 0) {
            return;
        }
        if (!temPoder(sp) || !iniciarMahou()) {
            return;
        }
        try {
            Object mahou = getPlayerMahou.invoke(null, sp);
            if (mahou == null || !(boolean) hasMagic.invoke(mahou)) {
                return;
            }
            int atual = ((Number) getStoredMana.invoke(mahou)).intValue();
            int max = ((Number) getMaxMana.invoke(mahou)).intValue();
            int falta = max - atual;
            if (falta <= 0) {
                return;
            }
            IKnowledgeProvider conhecimento = sp.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY);
            if (conhecimento == null) {
                return;
            }
            BigInteger custoPorMana =
                BigInteger.valueOf((long) EMC_POR_MANA * (100 + PERDA_AMBIENTE_PERCENT) / 100);
            BigInteger emc = conhecimento.getEmc();
            long possiveis = emc.divide(custoPorMana)
                .min(BigInteger.valueOf(Integer.MAX_VALUE)).longValue();
            int converter = (int) Math.min(Math.min(falta, MANA_MAX_POR_CICLO), possiveis);
            if (converter <= 0) {
                return;
            }
            conhecimento.setEmc(emc.subtract(custoPorMana.multiply(BigInteger.valueOf(converter))));
            setStoredMana.invoke(mahou, atual + converter);
            conhecimento.syncEmc(sp);
            updateClientMahou.invoke(null, sp, mahou);
        } catch (Throwable t) {
            if (!avisouErro) {
                avisouErro = true;
                LOG.warn("[herdeiro_flamel] Troca Equivalente falhou: {}", t.toString());
            }
        }
    }

    // ---- /herdeiro_flamel diagnostico ----
    private static int diagnostico(CommandSourceStack src) {
        ServerPlayer sp = src.getPlayer();
        if (sp == null) {
            return 0;
        }
        boolean poder = temPoder(sp);
        if (hasPower == null) {
            msg(sp, "1) API do NeoOrigins: NÃO encontrada (veja o log)");
        } else {
            msg(sp, "1) Poder Troca Equivalente: " + (poder ? "SIM" : "NÃO (origem errada ou jar antigo)"));
        }
        boolean mahouOk = iniciarMahou();
        msg(sp, "2) Mahou Tsukai ligado: " + (mahouOk ? "SIM" : "NÃO (veja o log)"));
        if (mahouOk) {
            try {
                Object mahou = getPlayerMahou.invoke(null, sp);
                msg(sp, "3) Tem magia: " + (mahou != null && (boolean) hasMagic.invoke(mahou)));
                if (mahou != null) {
                    msg(sp, "4) Mana: " + getStoredMana.invoke(mahou) + " / " + getMaxMana.invoke(mahou));
                }
            } catch (Throwable t) {
                msg(sp, "3) Erro lendo a mana: " + t);
            }
        }
        IKnowledgeProvider kp = sp.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY);
        msg(sp, "5) EMC: " + (kp == null ? "sem acesso" : kp.getEmc().toString()));
        return 1;
    }

    private static void msg(ServerPlayer sp, String texto) {
        sp.sendSystemMessage(Component.literal(texto));
    }

    // ---- Ligação com o Mahou Tsukai (reflexão) ----
    private static boolean iniciarMahou() {
        if (mahouPronto) {
            return true;
        }
        if (mahouFalhou) {
            return false;
        }
        try {
            Class<?> utils = Class.forName("stepsword.mahoutsukai.util.Utils");
            Class<?> imahou = Class.forName("stepsword.mahoutsukai.dataattachments.mahou.IMahou");
            Class<?> manager = Class.forName("stepsword.mahoutsukai.mana.PlayerManaManager");
            getPlayerMahou = utils.getMethod("getPlayerMahou", Player.class);
            getStoredMana = imahou.getMethod("getStoredMana");
            setStoredMana = imahou.getMethod("setStoredMana", int.class);
            getMaxMana = imahou.getMethod("getMaxMana");
            hasMagic = imahou.getMethod("hasMagic");
            updateClientMahou = manager.getMethod("updateClientMahou", ServerPlayer.class, imahou);
            mahouPronto = true;
            return true;
        } catch (Throwable t) {
            mahouFalhou = true;
            LOG.warn("[herdeiro_flamel] Mahou Tsukai não encontrado ou diferente: {}", t.toString());
            return false;
        }
    }

    // ---- Ligação com o NeoOrigins (reflexão) ----
    private static boolean temPoder(ServerPlayer p) {
        try {
            if (hasPower == null) {
                if (tentouPoder) {
                    return false;
                }
                tentouPoder = true;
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
            return (boolean) hasPower.invoke(null, p, PODER);
        } catch (Throwable t) {
            if (!tentouPoder || hasPower == null) {
                LOG.warn("[herdeiro_flamel] Falha ao consultar o NeoOrigins: {}", t.toString());
            }
            return false;
        }
    }
}
