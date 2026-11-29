package com.kyfstore.ClientChatPlus.chat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;

public final class ScreenClickInvoker {
    private ScreenClickInvoker() {
    }

    public static void invoke(Screen screen, ClickEvent event) {
        if (screen != null && event != null) {
            screen.handleComponentClicked(Style.EMPTY.withClickEvent(event));
        }
    }
}
