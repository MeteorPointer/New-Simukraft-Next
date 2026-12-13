package client.cn.nsimu.simukraft;

import client.cn.nsimu.simukraft.client.CityEntryHud;
import client.cn.nsimu.simukraft.client.ClientHUDOverlay;
import client.cn.nsimu.simukraft.client.ClientSimukraftData;
import client.cn.nsimu.simukraft.client.auth.SponsorAuthManager;
import client.cn.nsimu.simukraft.client.auth.SponsorAuthScreen;
import client.cn.nsimu.simukraft.client.auth.SponsorEdition;
import client.cn.nsimu.simukraft.client.buildbox.BuildingBoundsRenderer;
import client.cn.nsimu.simukraft.client.buildbox.BuildingCacheService;
import client.cn.nsimu.simukraft.client.buildbox.BuildingPreviewManager;
import client.cn.nsimu.simukraft.client.city.ClientCityChunkCache;
import client.cn.nsimu.simukraft.client.city.ClientCityMapTerrainCache;
import client.cn.nsimu.simukraft.client.city.map.SimuMapManager;
import client.cn.nsimu.simukraft.client.exchange.ExchangeControlBoxScreenOpener;
import client.cn.nsimu.simukraft.client.farmland.FarmlandHoverPreview;
import client.cn.nsimu.simukraft.client.freecamera.FreeCameraManager;
import client.cn.nsimu.simukraft.client.geology.GeologicalSurveyHintOverlay;
import client.cn.nsimu.simukraft.client.input.SimuKraftKeyMappings;
import client.cn.nsimu.simukraft.client.mail.MailClientState;
import client.cn.nsimu.simukraft.client.mail.MailHudRenderer;
import client.cn.nsimu.simukraft.client.path.NpcPathDebugRenderer;
import client.cn.nsimu.simukraft.client.rts.RtsConstructionPreviewRenderer;
import client.cn.nsimu.simukraft.client.rts.RtsMiniMapRenderer;
import client.cn.nsimu.simukraft.client.rts.RtsSelectionManager;
import client.cn.nsimu.simukraft.client.selection.TwoPointSelectionManager;
import client.cn.nsimu.simukraft.client.toast.ClientInfoToast;
import common.cn.nsimu.simukraft.SimuKraft;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.level.ChunkEvent;

@EventBusSubscriber(modid = SimuKraft.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().gui.hud.isHidden()) {
            return;
        }
        ClientHUDOverlay.render(event);
        MailHudRenderer.render(event);
        GeologicalSurveyHintOverlay.render(event);
        CityEntryHud.render(event.getGuiGraphics(), event.getPartialTick().getGameTimeDeltaPartialTick(true));
        RtsMiniMapRenderer.render(event.getGuiGraphics());
        RtsConstructionPreviewRenderer.renderHover(event.getGuiGraphics());
        RtsSelectionManager.renderHoldProgress(event.getGuiGraphics());
        if (Minecraft.getInstance().gui.screen() == null) {
            ClientInfoToast.render(event.getGuiGraphics());
        }
    }

    /**
     * onScreenRenderPost: 在屏幕控件绘制完成后渲染通知，防止控件遮挡。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        ClientInfoToast.render(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(ClientPlayerNetworkEvent.LoggingIn event) {
        SimuMapManager.shutdownIfPresent();
        SimuMapManager.getInstance().init();
        // LoggingIn 在 Render 线程，zip 扫描改异步预热，避免首次进世界卡画面；UI 实际读取时再同锁等完成。
        BuildingCacheService.prewarmAsync();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientInfoToast.clear();
        MailClientState.reset();
        RtsMiniMapRenderer.clear();
        BuildingPreviewManager.clearPreview();
        BuildingBoundsRenderer.clearAll();
        ClientCityChunkCache.getInstance().clearAllWorlds();
        ClientCityMapTerrainCache.getInstance().clear();
        ClientSimukraftData.resetAllClientState();
        ClientHUDOverlay.resetCache();
        GeologicalSurveyHintOverlay.clear();
        SimuMapManager.shutdownIfPresent();
        FreeCameraManager.deactivate();
        RtsSelectionManager.clear();
        TwoPointSelectionManager.clear();
        NpcPathDebugRenderer.clear();
        FarmlandHoverPreview.clear();
        CityEntryHud.reset();
    }

    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post event) {
        if (SponsorEdition.isEnabled()) {
            SponsorAuthManager.initialize();
            Minecraft minecraft = Minecraft.getInstance();
            if (!SponsorAuthManager.hasEntitlement("sponsor")
                    && (minecraft.gui.screen() != null || minecraft.level != null)
                    && !(minecraft.gui.screen() instanceof SponsorAuthScreen)) {
                minecraft.gui.setScreen(SponsorAuthScreen.required(minecraft.gui.screen()));
            } else if (SimuKraftKeyMappings.AUTH_OPEN.consumeClick() && minecraft.gui.screen() == null) {
                minecraft.gui.setScreen(new SponsorAuthScreen(null));
            }
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (SimuKraftKeyMappings.MAIL_OPEN.consumeClick()
                && minecraft.player != null && minecraft.gui.screen() == null) {
            MailClientState.open();
        }
        MailClientState.tick();
        if (SimuMapManager.isAvailable()) {
            SimuMapManager.getInstance().tick();
        }
        CityEntryHud.onClientTick();
        RtsSelectionManager.onClientTick();
        RtsMiniMapRenderer.onClientTick();
        ExchangeControlBoxScreenOpener.onClientTick();
        client.cn.nsimu.simukraft.client.caution.CautionTapePreview.onClientTick();
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        // /quit 对公开版和赞助版都开放：只置停止标志，交给 Main 的收尾流程走
        // destroy() → disconnect()，那里会等集成服务端存盘关服后再 System.exit(0)。
        event.getDispatcher().register(Commands.literal("quit").executes(context -> {
            Minecraft.getInstance().stop();
            return 1;
        }));
        if (!SponsorEdition.isEnabled()) {
            return;
        }
        event.getDispatcher().register(Commands.literal("nsuk")
                .then(Commands.literal("auth").executes(context -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(
                            new SponsorAuthScreen(Minecraft.getInstance().gui.screen())));
                    return 1;
                })));
    }

    @SubscribeEvent
    public static void onClientChunkLoad(ChunkEvent.Load event) {
        if (!SimuMapManager.isAvailable() || !event.getLevel().isClientSide()) {
            return;
        }
        SimuMapManager.getInstance().onClientChunkLoaded((net.minecraft.world.level.Level) event.getLevel(), event.getChunk());
    }

    /**
     * onClientChunkUnload: 释放该区块的已扫描标记，下次加载会重新采样。
     */
    @SubscribeEvent
    public static void onClientChunkUnload(ChunkEvent.Unload event) {
        if (!SimuMapManager.isAvailable() || !event.getLevel().isClientSide()) {
            return;
        }
        SimuMapManager.getInstance().onClientChunkUnloaded(event.getChunk().getPos());
    }
}
