package com.kyfstore.ClientChatPlus;

import com.kyfstore.ClientChatPlus.config.YaclConfigScreen;
import com.kyfstore.ClientChatPlus.platform.Services;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(ClientChatPlusCommon.MOD_ID)
public class ClientChatPlusForge {
    public ClientChatPlusForge() {
        Services.init(FMLPaths.GAMEDIR::get);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientChatPlusCommon.initialize();
            ModLoadingContext.get().registerExtensionPoint(
                    ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> YaclConfigScreen.create(parent))
            );
        }
    }
}
