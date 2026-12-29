package ua.meekeyn.requiemunofficial.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;
import ua.meekeyn.requiemunofficial.client.compat.JadeRequiemCompat;
import ua.meekeyn.requiemunofficial.client.particle.EntityDustParticle;
import ua.meekeyn.requiemunofficial.client.particle.ObeliskSoulParticle;
import ua.meekeyn.requiemunofficial.client.particle.SimpleGhostParticle;
import ua.meekeyn.requiemunofficial.client.particle.SoulTrailParticle;
import ua.meekeyn.requiemunofficial.client.render.block.RunestoneBlockEntityRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.model.MorticianModel;
import ua.meekeyn.requiemunofficial.client.render.entity.MorticianRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.ObeliskSoulRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.PlayerShellRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.ReleasedSoulRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.CuredPiglinBruteRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.CuredPiglinRenderer;
import ua.meekeyn.requiemunofficial.client.render.entity.CuredVillagerRenderer;
import ua.meekeyn.requiemunofficial.client.screen.RiftScreen;
import ua.meekeyn.requiemunofficial.client.screen.RequiemConfigScreen;
import ua.meekeyn.requiemunofficial.common.init.ModEntities;
import ua.meekeyn.requiemunofficial.common.init.ModBlockEntities;
import ua.meekeyn.requiemunofficial.common.init.ModMenuTypes;
import ua.meekeyn.requiemunofficial.common.init.ModParticles;

public final class ClientSetup {

    private ClientSetup() {
    }

    public static void init(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, parent) -> new RequiemConfigScreen(parent));
        ua.meekeyn.requiemunofficial.common.init.ModEnchantments.clientAccess = () ->
                net.minecraft.client.Minecraft.getInstance().level == null ? null
                        : net.minecraft.client.Minecraft.getInstance().level.registryAccess();
        modEventBus.addListener(ClientSetup::onClientSetup);
        modEventBus.addListener(ClientSetup::registerScreens);
        modEventBus.addListener(ClientSetup::registerEntityRenderers);
        modEventBus.addListener(ClientSetup::registerLayerDefinitions);
        modEventBus.addListener(ClientSetup::addLayers);
        modEventBus.addListener(ClientSetup::registerParticleProviders);
        modEventBus.addListener(ModKeyMappings::register);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // Jade не повинен показувати власне одержиме тіло гравця
            JadeRequiemCompat.install();
        });

        RequiemUnofficial.LOGGER.info("Client setup initialized");
    }

    private static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(ModMenuTypes.RIFT.get(), RiftScreen::new);
    }

    private static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.MORTICIAN.get(), MorticianRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_SHELL.get(), PlayerShellRenderer::new);
        event.registerEntityRenderer(ModEntities.OBELISK_SOUL.get(), ObeliskSoulRenderer::new);
        event.registerEntityRenderer(ModEntities.RELEASED_SOUL.get(), ReleasedSoulRenderer::new);
        event.registerEntityRenderer(ModEntities.CURED_VILLAGER.get(), CuredVillagerRenderer::new);
        event.registerEntityRenderer(ModEntities.CURED_PIGLIN.get(), CuredPiglinRenderer::new);
        event.registerEntityRenderer(ModEntities.CURED_PIGLIN_BRUTE.get(), CuredPiglinBruteRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RUNESTONE.get(), RunestoneBlockEntityRenderer::new);
    }

    private static void addLayers(EntityRenderersEvent.AddLayers event) {
        // Проверка до обращения к классу слоя: он ссылается на Curios.
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            ua.meekeyn.requiemunofficial.client.compat.PossessorCuriosLayer.install(event);
        }
    }

    private static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MorticianModel.MODEL_LAYER, MorticianModel::createBodyLayer);
    }

    private static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.OBELISK_SOUL.get(), ObeliskSoulParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_TRAIL.get(), SoulTrailParticle.Provider::new);
        event.registerSpriteSet(ModParticles.GHOST.get(), SimpleGhostParticle.Provider::new);
        event.registerSpecial(ModParticles.ENTITY_DUST.get(), new EntityDustParticle.Provider());
        event.registerSpriteSet(ModParticles.ATTRITION.get(), net.minecraft.client.particle.PortalParticle.Provider::new);
        event.registerSpriteSet(ModParticles.ATTUNED.get(), ua.meekeyn.requiemunofficial.client.particle.CureParticle.Provider::new);
        event.registerSpriteSet(ModParticles.CURE.get(), ua.meekeyn.requiemunofficial.client.particle.CureParticle.Provider::new);
        event.registerSpriteSet(ModParticles.PENANCE.get(), net.minecraft.client.particle.SpellParticle.Provider::new);
    }
}
