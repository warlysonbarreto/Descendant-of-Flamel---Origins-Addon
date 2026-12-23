package com.wpanda.herdeiroflamel;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class Vantagens {
    private static final int DURACAO_POCAO_PERCENT = 150;
    private static final int FOME_DO_LEITE = 4;
    private static final Set<Item> LISTA = Set.of(
        Items.GOLDEN_APPLE,
        Items.ENCHANTED_GOLDEN_APPLE,
        Items.GOLDEN_CARROT,
        Items.SUSPICIOUS_STEW,
        Items.ROTTEN_FLESH,
        Items.CHICKEN,
        Items.POISONOUS_POTATO,
        Items.SPIDER_EYE,
        Items.PUFFERFISH,
        Items.HONEY_BOTTLE,
        Items.MILK_BUCKET,
        Items.CHORUS_FRUIT);

    // Comidas de outros mods.
    private static final Set<String> LISTA_MODS = Set.of(
        "morerelics:epoch_apple",
        "artifacts:everlasting_beef",
        "artifacts:eternal_steak",
        "iceandfire:fire_dragon_flesh",
        "iceandfire:ice_dragon_flesh",
        "iceandfire:lightning_dragon_flesh");

    private static final Comidas PERMITIDAS = new Comidas();

    private static final class Comidas {
        boolean contains(Item item) {
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(item).toString();
            if (LISTA.contains(item) || LISTA_MODS.contains(id)) {
                return true;
            }
            var comida = new ItemStack(item).getFoodProperties(null);
            return comida != null && !comida.effects().isEmpty();
        }
    }
    
    private static final Map<UUID, Uso> USANDO = new HashMap<>();
    private static Method hasPower;

    // O que o jogador está consumindo e como estava a fome.
    private record Uso(Item item, int nivel, float saturacao) {
    }

    private Vantagens() {
    }

    public static void registrar() {
        NeoForge.EVENT_BUS.addListener(Vantagens::imunidades);
        NeoForge.EVENT_BUS.addListener(Vantagens::enquantoUsa);
        NeoForge.EVENT_BUS.addListener(Vantagens::aoTerminar);
        NeoForge.EVENT_BUS.addListener(Vantagens::bloquearBolo);
        NeoForge.EVENT_BUS.addListener(Vantagens::resistirFogo);
        NeoForge.EVENT_BUS.addListener(Vantagens::bloquearComida);
        NeoForge.EVENT_BUS.addListener(Vantagens::limparEfeitos);
        NeoForge.EVENT_BUS.addListener(Vantagens::semTeleporte);
    }

    private static void imunidades(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || event.getEffectInstance() == null) {
            return;
        }
        MobEffectInstance e = event.getEffectInstance();
        boolean estomago = (e.is(MobEffects.POISON) || e.is(MobEffects.CONFUSION))
            && temPoder(sp, "estomago_alquimista");
        boolean wither = e.is(MobEffects.WITHER) && temPoder(sp, "imune_wither");

        // Efeitos ruins vindos das comidas da linhagem não pegam.
        Uso uso = USANDO.get(sp.getUUID());
        boolean daComida = uso != null && sp.isUsingItem() && PERMITIDAS.contains(uso.item())
            && e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL
            && temPoder(sp, "paladar_alquimico");

        if (estomago || wither || daComida) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    private static void enquantoUsa(LivingEntityUseItemEvent.Tick event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            USANDO.put(sp.getUUID(), new Uso(event.getItem().getItem(),
                sp.getFoodData().getFoodLevel(), sp.getFoodData().getSaturationLevel()));
        }
    }

    private static void aoTerminar(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        ItemStack item = event.getItem();
        Uso antes = USANDO.remove(sp.getUUID());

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

        if (!temPoder(sp, "paladar_alquimico")) {
            return;
        }
        var comida = item.getFoodProperties(sp);
        if (item.is(Items.MILK_BUCKET)) {
            sp.getFoodData().eat(FOME_DO_LEITE * 3 / 2, 0.3f);
        } else if (comida != null && PERMITIDAS.contains(item.getItem())) {
            // Bônus de 50% por cima do que a comida já deu.
            int extra = Math.round(comida.nutrition() * 0.5f);
            if (extra > 0) {
                float modificador = comida.saturation() * 0.5f / (extra * 2.0f);
                sp.getFoodData().eat(extra, modificador);
            }
        } else if (comida != null && antes != null) {
            sp.getFoodData().setFoodLevel(antes.nivel());
            sp.getFoodData().setSaturation(antes.saturacao());
        }
    }
    
    private static void bloquearBolo(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        Block bloco = event.getLevel().getBlockState(event.getPos()).getBlock();
        if ((bloco instanceof CakeBlock || bloco instanceof CandleCakeBlock)
                && temPoder(sp, "paladar_alquimico")) {
            event.setCanceled(true);
        }
    }
    
    private static void resistirFogo(
            net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                && temPoder(sp, "resistencia_ao_fogo")) {
            event.setAmount(event.getAmount() * 0.65f); // 35% menos dano
        }
    }

    private static void bloquearComida(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && event.getItem().getFoodProperties(sp) != null
                && !PERMITIDAS.contains(event.getItem().getItem())
                && temPoder(sp, "paladar_alquimico")) {
            event.setCanceled(true);
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "Sua linhagem não digere isso."), true);
        }
    }

    private static void limparEfeitos(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)
                || !PERMITIDAS.contains(event.getItem().getItem())
                || !temPoder(sp, "paladar_alquimico")) {
            return;
        }
        
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM
            .getKey(event.getItem().getItem());
        if (id.getNamespace().equals("iceandfire") && id.getPath().endsWith("_dragon_flesh")) {
            sp.clearFire();
            sp.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            for (var raio : sp.level().getEntitiesOfClass(
                    net.minecraft.world.entity.LightningBolt.class,
                    sp.getBoundingBox().inflate(2.0))) {
                raio.discard();
            }
        }
        
        var comida = event.getItem().getFoodProperties(sp);
        if (comida != null) {
            for (var possivel : comida.effects()) {
                var efeito = possivel.effect().getEffect();
                if (efeito.value().getCategory() == MobEffectCategory.HARMFUL) {
                    sp.removeEffect(efeito);
                }
            }
        }
        
        var ensopado = event.getItem().get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
        if (ensopado != null) {
            for (var entrada : ensopado.effects()) {
                if (entrada.effect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    sp.removeEffect(entrada.effect());
                }
            }
        }
    }
    
    private static void semTeleporte(
            net.neoforged.neoforge.event.entity.EntityTeleportEvent.ChorusFruit event) {
        if (event.getEntityLiving() instanceof ServerPlayer sp
                && temPoder(sp, "paladar_alquimico")) {
            event.setCanceled(true);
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
