package com.kyfstore.ClientChatPlus.mixin;

import com.kyfstore.ClientChatPlus.chat.ChatHistoryManager;
import com.kyfstore.ClientChatPlus.chat.CustomChatRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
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
                this.minecraft.setScreenAndShow(null);
            }
        } else {
            String current = this.input.getValue();
            String spacer = (!current.isEmpty() && !current.endsWith(" ")) ? " " : "";
            this.input.insertText(spacer + text);
        }
    }

    @Unique
    private void clientchatplus$updateEmojiAutocomplete() {
        if (this.input == null || !com.kyfstore.ClientChatPlus.config.ChatConfig.get().emojiAutocomplete) {
            CustomChatRenderer.clearEmojiAutocomplete();
            return;
        }
        String val = this.input.getValue();
        int cursor = Math.min(this.input.getCursorPosition(), val.length());
        String beforeCursor = val.substring(0, cursor);
        int colonIdx = beforeCursor.lastIndexOf(':');
        if (colonIdx >= 0 && (colonIdx == 0 || Character.isWhitespace(beforeCursor.charAt(colonIdx - 1)))) {
            String token = beforeCursor.substring(colonIdx + 1);
            if (token.length() >= 2 && token.matches("[a-zA-Z0-9_+-]+")) {
                java.util.List<com.kyfstore.ClientChatPlus.chat.TwemojiManager.EmojiSuggestion> matches =
                        com.kyfstore.ClientChatPlus.chat.TwemojiManager.searchShortcodes(token);
                if (!matches.isEmpty()) {
                    final int replaceStart = colonIdx;
                    final int replaceEnd = cursor;
                    CustomChatRenderer.setEmojiAutocomplete(matches, chosenShortcode -> {
                        if (this.input == null) return;
                        String cur = this.input.getValue();
                        int safeStart = Math.min(replaceStart, cur.length());
                        int safeEnd = Math.min(replaceEnd, cur.length());
                        String updated = cur.substring(0, safeStart) + chosenShortcode + " " + cur.substring(safeEnd);
                        this.input.setValue(updated);
                        this.input.moveCursorTo(safeStart + chosenShortcode.length() + 1, false);
                        CustomChatRenderer.clearEmojiAutocomplete();
                    });
                    return;
                }
            }
        }
        CustomChatRenderer.clearEmojiAutocomplete();
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        CustomChatRenderer.setChatInputHandler(this::clientchatplus$handleInsertOrSend);
        CustomChatRenderer.clearEmojiAutocomplete();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (CustomChatRenderer.handleMouseClick(this, event.x(), event.y(), event.button())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void onMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        ChatHistoryManager.getInstance().scroll((int) (scrollY * 18));
        cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        ChatHistoryManager manager = ChatHistoryManager.getInstance();
        int key = event.key();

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

        if (key == InputConstants.KEY_F && event.hasControlDown()) {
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

        if (CustomChatRenderer.isEmojiAutocompleteOpen()) {
            if (key == InputConstants.KEY_ESCAPE) {
                CustomChatRenderer.clearEmojiAutocomplete();
                cir.setReturnValue(true);
                return;
            } else if (key == InputConstants.KEY_UP) {
                CustomChatRenderer.moveEmojiSelection(-1);
                cir.setReturnValue(true);
                return;
            } else if (key == InputConstants.KEY_DOWN) {
                CustomChatRenderer.moveEmojiSelection(1);
                cir.setReturnValue(true);
                return;
            } else if (key == InputConstants.KEY_TAB || key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                CustomChatRenderer.acceptSelectedEmoji();
                cir.setReturnValue(true);
                return;
            }
        }

        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && this.input != null) {
            if (event.hasShiftDown()) {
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
                    this.minecraft.setScreenAndShow(null);
                }
                cir.setReturnValue(true);
            }
        }
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (CustomChatRenderer.isGifPickerOpen()) {
            char c = (char) event.codepoint();
            if (c >= 32) {
                CustomChatRenderer.appendGifSearchChar(c);
            }
            return true;
        }
        ChatHistoryManager manager = ChatHistoryManager.getInstance();
        if (manager.isSearchActive()) {
            char c = (char) event.codepoint();
            if (c >= 32) {
                manager.appendSearchChar(c);
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Inject(method = "keyPressed", at = @At("TAIL"))
    private void onKeyPressedTail(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        clientchatplus$updateEmojiAutocomplete();
    }

    @Inject(method = "charTyped", at = @At("TAIL"))
    private void onCharTypedTail(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        clientchatplus$updateEmojiAutocomplete();
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void onRemoved(CallbackInfo ci) {
        CustomChatRenderer.setChatInputHandler(null);
        CustomChatRenderer.closeLightbox();
        CustomChatRenderer.closeGifPicker();
        ChatHistoryManager.getInstance().resetScroll();
    }
}