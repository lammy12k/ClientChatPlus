package com.kyfstore.ClientChatPlus.mixin;

import com.kyfstore.ClientChatPlus.chat.ChatHistoryManager;
import com.kyfstore.ClientChatPlus.chat.CustomChatRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ChatScreen.class, remap = false)
public abstract class ChatScreenMixin extends Screen {

    @Shadow
    protected EditBox input;

    @Shadow
    public abstract void handleChatInput(String message, boolean addToHistory);

    protected ChatScreenMixin(Component title) {
        super(title);
    }

    @Unique
    private void clientchatplus$handleInsertOrSend(String text, boolean autoSend) {
        if (this.input == null) return;
        if (autoSend) {
            this.handleChatInput(text, true);
            if (this.minecraft != null) {
                this.minecraft.setScreen(null);
            }
        } else {
            String current = this.input.getValue();
            String spacer = (!current.isEmpty() && !current.endsWith(" ")) ? " " : "";
            this.input.insertText(spacer + text);
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        CustomChatRenderer.setChatInputHandler(this::clientchatplus$handleInsertOrSend);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (CustomChatRenderer.handleMouseClick(this, mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void onMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        ChatHistoryManager.getInstance().scroll((int) (scrollY * 18));
        cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onKeyPressed(int key, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        ChatHistoryManager manager = ChatHistoryManager.getInstance();

        if (CustomChatRenderer.isLightboxOpen()) {
            if (key == InputConstants.KEY_ESCAPE) {
                CustomChatRenderer.closeLightbox();
                cir.setReturnValue(true);
            }
            return;
        }

        if (CustomChatRenderer.isGifPickerOpen()) {
            if (key == InputConstants.KEY_ESCAPE) {
                CustomChatRenderer.closeGifPicker();
                cir.setReturnValue(true);
            } else if (key == InputConstants.KEY_BACKSPACE) {
                CustomChatRenderer.backspaceGifSearch();
                cir.setReturnValue(true);
            } else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                CustomChatRenderer.triggerGifSearch();
                cir.setReturnValue(true);
            }
            return;
        }

        if (key == InputConstants.KEY_F && Screen.hasControlDown()) {
            manager.toggleSearch();
            cir.setReturnValue(true);
            return;
        }

        if (manager.isSearchActive()) {
            if (key == InputConstants.KEY_ESCAPE) {
                manager.setSearchActive(false);
                cir.setReturnValue(true);
            } else if (key == InputConstants.KEY_TAB && manager.getSearchMode() == ChatHistoryManager.SearchMode.USER) {
                java.util.List<String> suggestions = manager.getUserAutocompleteSuggestions();
                if (!suggestions.isEmpty()) {
                    manager.setSearchQuery(suggestions.getFirst());
                }
                cir.setReturnValue(true);
            } else if (key == InputConstants.KEY_BACKSPACE) {
                manager.backspaceSearch();
                cir.setReturnValue(true);
            } else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                manager.setSearchActive(false);
                cir.setReturnValue(true);
            }
            return;
        }

        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && this.input != null) {
            if (Screen.hasShiftDown()) {
                this.input.setMaxLength(2048);
                this.input.insertText(" ↵ ");
                cir.setReturnValue(true);
                return;
            }
            String text = this.input.getValue();
            if (text.contains("↵")) {
                String[] lines = text.split("\\s*↵\\s*");
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i].trim();
                    if (!line.isEmpty()) {
                        this.handleChatInput(line, i == 0);
                    }
                }
                if (this.minecraft != null) {
                    this.minecraft.setScreen(null);
                }
                cir.setReturnValue(true);
            }
        }
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (CustomChatRenderer.isGifPickerOpen()) {
            if (codePoint >= 32) {
                CustomChatRenderer.appendGifSearchChar(codePoint);
            }
            return true;
        }
        ChatHistoryManager manager = ChatHistoryManager.getInstance();
        if (manager.isSearchActive()) {
            if (codePoint >= 32) {
                manager.appendSearchChar(codePoint);
            }
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void onRemoved(CallbackInfo ci) {
        CustomChatRenderer.setChatInputHandler(null);
        CustomChatRenderer.closeLightbox();
        CustomChatRenderer.closeGifPicker();
        ChatHistoryManager.getInstance().resetScroll();
    }
}