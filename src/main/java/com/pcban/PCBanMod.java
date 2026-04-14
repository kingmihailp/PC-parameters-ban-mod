package com.pcban;

import com.mojang.logging.LogUtils;
import com.pcban.commands.PCBanCommand;
import com.pcban.events.LoginHandler;
import com.pcban.network.PCBanNetwork;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(PCBanMod.MOD_ID)
public class PCBanMod {

    public static final String MOD_ID = "pcbanmod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public PCBanMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(this::commonSetup);

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new LoginHandler());
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        PCBanNetwork.register();
        LOGGER.info("[PCBan] Network channels registered.");
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        PCBanCommand.register(event.getDispatcher());
        LOGGER.info("[PCBan] Commands registered.");
    }
}
