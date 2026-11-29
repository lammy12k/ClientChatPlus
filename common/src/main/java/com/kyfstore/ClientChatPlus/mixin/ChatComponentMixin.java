package com.kyfstore.ClientChatPlus.mixin;

import com.kyfstore.ClientChatPlus.chat.ChatHistoryManager;
import com.kyfstore.ClientChatPlus.chat.CustomChatRenderer;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChatComponent.class, remap = false)
public abstract class ChatComponentMixin {

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void onAddMessage(Component contents, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        ChatHistoryManager.getInstance().addMessage(contents);
        ci.cancel();
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;IIIZZ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void onRender(GuiGraphics graphics, Font font, int ticks, int mouseX, int mouseY, boolean focused, boolean changeCursorOnInsertions, CallbackInfo ci) {
        CustomChatRenderer.render(graphics, mouseX, mouseY, focused);
        ci.cancel();
    }

    @Inject(method = "clearMessages", at = @At("HEAD"), cancellable = true)
    private void onClearMessages(boolean history, CallbackInfo ci) {
        ChatHistoryManager.getInstance().clear();
        if (!history) {
            ci.cancel();
        }
    }
}
