package com.wpanda.herdeiroflamel;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

public final class Vantagens {
    private static final int DURACAO_POCAO_PERCENT = 150; // 150 = dura 50% a mais
    private static final Map<UUID, Fome> ANTES = new HashMap<>();
    private static Method hasPower;

    private record Fome(int nivel, float saturacao) {
    }

    private Vantagens() {
    }

    public static void registrar() {
        NeoForge.EVENT_BUS.addListener(Vantagens::imunidades);
        NeoForge.EVENT_BUS.addListener(Vantagens::enquantoUsa);
        NeoForge.EVENT_BUS.addListener(Vantagens::aoTerminar);
    }

    private static void imunidades(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || event.getEffectInstance() == null) {
            return;
        }
        MobEffectInstance e = event.getEffectInstance();
        boolean estomago = (e.is(MobEffects.POISON) || e.is(MobEffects.CONFUSION))
            && temPoder(sp, "estomago_alquimista");
        boolean wither = e.is(MobEffects.WITHER) && temPoder(sp, "imune_wither");
        if (estomago || wither) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    // Guarda a fome antes de terminar de comer.
    private static void enquantoUsa(LivingEntityUseItemEvent.Tick event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            ANTES.put(sp.getUUID(), new Fome(
                sp.getFoodData().getFoodLevel(), sp.getFoodData().getSaturationLevel()));
        }
    }

    private static void aoTerminar(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack item = event.getItem();
        Fome antes = ANTES.remove(sp.getUUID());

        // Poções bebidas duram mais.
        if (item.is(Items.POTION) && temPoder(sp, "mestre_pocoes")) {
            PotionContents pocao = item.get(DataComponents.POTION_CONTENTS);
            if (pocao != null) {
                pocao.forEachEffect(e -> {
                    if (!e.getEffect().value().isInstantenous()) {
                        sp.addEffect(new MobEffectInstance(e.getEffect(),
                            e.getDuration() * DURACAO_POCAO_PERCENT / 100, e.getAmplifier(),
                            e.isAmbient(), e.isVisible(), e.showIcon()));
                    }
                });
            }
        }

        // Só comida com efeito mata a fome.
        FoodProperties comida = item.getFoodProperties(sp);
        if (comida != null && antes != null && temPoder(sp, "paladar_alquimico")) {
            boolean temEfeito = !comida.effects().isEmpty()
                || item.has(DataComponents.SUSPICIOUS_STEW_EFFECTS);
            if (!temEfeito) {
                sp.getFoodData().setFoodLevel(antes.nivel());
                sp.getFoodData().setSaturation(antes.saturacao());
            }
        }
    }

    private static boolean temPoder(ServerPlayer p, String nome) {
        try {
            if (hasPower == null) {
                Class<?> api = Class.forName("com.cyberday1.neoorigins.api.NeoOriginsAPI");
                for (Method m : api.getMethods()) {
                    if (m.getName().equals("hasPower") && m.getParameterCount() == 2) {
                        hasPower = m;
                        break;
                    }
                }
            }
            return hasPower != null && (boolean) hasPower.invoke(null, p,
                ResourceLocation.fromNamespaceAndPath(HerdeiroFlamel.MOD_ID, nome));
        } catch (Throwable t) {
            return false;
        }
    }
}
