package com.bubie.item;

import com.bubie.Bubie;
import com.bubie.BubieConfig;
import com.bubie.entity.Outfit;
import com.bubie.entity.Wardrobe;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;

/**
 * Now and then, a Bubie someone left behind in a chest (data/bubie/loot_modifiers: which outfit, in which chests).
 * Tables of mods that are not installed simply never come up.
 */
public class AbandonedBubieLoot extends LootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Bubie.MOD_ID);
    private static final MapCodec<AbandonedBubieLoot> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).and(inst.group(
            Codec.STRING.xmap(Outfit::byId, Outfit::id).fieldOf("outfit").forGetter(m -> m.outfit),
            Codec.floatRange(0.0F, 1.0F).fieldOf("chance").forGetter(m -> m.chance),
            ResourceLocation.CODEC.listOf().fieldOf("tables").forGetter(m -> m.tables))).apply(inst, AbandonedBubieLoot::new));
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<AbandonedBubieLoot>> ABANDONED_BUBIE =
            SERIALIZERS.register("abandoned_bubie", () -> CODEC);

    private final Outfit outfit;
    /** Per chest: lower where a structure has many of them. */
    private final float chance;
    private final List<ResourceLocation> tables;

    public AbandonedBubieLoot(LootItemCondition[] conditions, Outfit outfit, float chance, List<ResourceLocation> tables) {
        super(conditions);
        this.outfit = outfit;
        this.chance = chance;
        this.tables = tables;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (tables.contains(context.getQueriedLootTableId())
                && context.getRandom().nextFloat() < chance * BubieConfig.ABANDONED_BUBIE_RATE.get() / 100.0F
                // no second one for who already has its outfit
                && !(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Player player && Wardrobe.found(player, outfit))) {
            loot.add(BubieItem.abandoned(outfit, context.getRandom()));
        }
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return ABANDONED_BUBIE.get();
    }
}
