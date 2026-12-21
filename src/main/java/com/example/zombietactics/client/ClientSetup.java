package com.example.zombietactics.client;

import com.example.zombietactics.ZombieTactics;
import com.example.zombietactics.variant.ArcherZombie;
import com.example.zombietactics.variant.BomberZombie;
import com.example.zombietactics.variant.ClimberZombie;
import com.example.zombietactics.variant.ModEntities;
import com.example.zombietactics.variant.SuicideZombie;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = ZombieTactics.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static final ModelLayerLocation BELT =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ZombieTactics.MODID, "dynamite_belt"), "main");
    public static final ModelLayerLocation VEST =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ZombieTactics.MODID, "suicide_vest"), "main");

    private ClientSetup() {}

    private static final ResourceLocation ZOMBIE_SKIN =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/zombie/zombie.png");

    @SubscribeEvent
    public static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BELT, DynamiteGear::createBelt);
        event.registerLayerDefinition(VEST, DynamiteGear::createVest);
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.TACTICAL.get(), ZombieRenderer::new);
        event.registerEntityRenderer(ModEntities.ARCHER.get(), context ->
                new VariantZombieRenderer<ArcherZombie, ArcherModel>(context, ZOMBIE_SKIN,
                        new ArcherModel(context.bakeLayer(ModelLayers.ZOMBIE))));
        event.registerEntityRenderer(ModEntities.CLIMBER.get(), context ->
                new VariantZombieRenderer<ClimberZombie, ClimberModel>(context, ZOMBIE_SKIN,
                        new ClimberModel(context.bakeLayer(ModelLayers.ZOMBIE))));
        event.registerEntityRenderer(ModEntities.BOMBER.get(), context -> {
            VariantZombieRenderer<BomberZombie, BomberModel> renderer =
                    new VariantZombieRenderer<BomberZombie, BomberModel>(context, ZOMBIE_SKIN,
                            new BomberModel(context.bakeLayer(ModelLayers.ZOMBIE)));
            renderer.addLayer(new BomberGearLayer(renderer, context.bakeLayer(BELT)));
            return renderer;
        });
        event.registerEntityRenderer(ModEntities.SUICIDE.get(), context -> {
            VariantZombieRenderer<SuicideZombie, ZombieModel<SuicideZombie>> renderer =
                    new VariantZombieRenderer<SuicideZombie, ZombieModel<SuicideZombie>>(context,
                            ZOMBIE_SKIN, new ZombieModel<SuicideZombie>(context.bakeLayer(ModelLayers.ZOMBIE)));
            renderer.addLayer(new SuicideVestLayer<SuicideZombie>(renderer, context.bakeLayer(VEST)));
            return renderer;
        });
    }
}
