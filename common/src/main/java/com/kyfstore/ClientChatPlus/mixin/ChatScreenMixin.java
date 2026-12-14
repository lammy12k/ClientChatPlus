package com.kyfstore.ClientChatPlus.mixin;

import com.kyfstore.ClientChatPlus.chat.ChatHistoryManager;
import com.kyfstore.ClientChatPlus.chat.CustomChatRenderer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    protected ChatScreenMixin(Component title) {
        super(title);
    }

    @Unique
    private EditBox clientchatplus$getInput() {
        for (var child : this.children()) {
            if (child instanceof EditBox editBox) {
                return editBox;
            }
        }
        return null;
    }

    @Unique
    private void clientchatplus$handleInsertOrSend(String text, boolean autoSend) {
        EditBox input = this.clientchatplus$getInput();
        if (input == null) return;
        if (autoSend) {
            ((ChatScreen) (Object) this).handleChatInput(text, true);
            if (this.minecraft != null) {
                this.minecraft.setScreen(null);
            }
        } else {
            String current = input.getValue();
            String spacer = (!current.isEmpty() && !current.endsWith(" ")) ? " " : "";
            input.insertText(spacer + text);
        }
    }

    @Unique
    private void clientchatplus$updateEmojiAutocomplete() {
        EditBox input = this.clientchatplus$getInput();
        if (input == null || !com.kyfstore.ClientChatPlus.config.ChatConfig.get().emojiAutocomplete) {
            CustomChatRenderer.clearEmojiAutocomplete();
            return;
        }
        String val = input.getValue();
        int cursor = Math.min(input.getCursorPosition(), val.length());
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
                        EditBox currentInput = this.clientchatplus$getInput();
                        if (currentInput == null) return;
                        String cur = currentInput.getValue();
                        int safeStart = Math.min(replaceStart, cur.length());
                        int safeEnd = Math.min(replaceEnd, cur.length());
                        String updated = cur.substring(0, safeStart) + chosenShortcode + " " + cur.substring(safeEnd);
                        currentInput.setValue(updated);
                        currentInput.moveCursorTo(safeStart + chosenShortcode.length() + 1);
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
    private void onMouseClicked(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (CustomChatRenderer.handleMouseClick(this, mouseX, mouseY, button)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void onMouseScrolled(double mouseX, double mouseY, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        ChatHistoryManager.getInstance().scroll((int) (scrollY * 18));
        cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onKeyPressed(int key, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        ChatHistoryManager manager = ChatHistoryManager.getInstance();

        if (CustomChatRenderer.isLightboxOpen()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                CustomChatRenderer.closeLightbox();
                cir.setReturnValue(true);
            }
            return;
        }

        if (CustomChatRenderer.isGifPickerOpen()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                CustomChatRenderer.closeGifPicker();
                cir.setReturnValue(true);
            } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
                CustomChatRenderer.backspaceGifSearch();
                cir.setReturnValue(true);
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                CustomChatRenderer.triggerGifSearch();
                cir.setReturnValue(true);
            }
            return;
        }

        if (key == GLFW.GLFW_KEY_F && Screen.hasControlDown()) {
            manager.toggleSearch();
            cir.setReturnValue(true);
            return;
        }

        if (manager.isSearchActive()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                manager.setSearchActive(false);
                cir.setReturnValue(true);
            } else if (key == GLFW.GLFW_KEY_TAB && manager.getSearchMode() == ChatHistoryManager.SearchMode.USER) {
                java.util.List<String> suggestions = manager.getUserAutocompleteSuggestions();
                if (!suggestions.isEmpty()) {
                    manager.setSearchQuery(suggestions.get(0));
                }
                cir.setReturnValue(true);
            } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
                manager.backspaceSearch();
                cir.setReturnValue(true);
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                manager.setSearchActive(false);
                cir.setReturnValue(true);
            }
            return;
        }

        if (CustomChatRenderer.isEmojiAutocompleteOpen()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                CustomChatRenderer.clearEmojiAutocomplete();
                cir.setReturnValue(true);
                return;
            } else if (key == GLFW.GLFW_KEY_UP) {
                CustomChatRenderer.moveEmojiSelection(-1);
                cir.setReturnValue(true);
                return;
            } else if (key == GLFW.GLFW_KEY_DOWN) {
                CustomChatRenderer.moveEmojiSelection(1);
                cir.setReturnValue(true);
                return;
            } else if (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                CustomChatRenderer.acceptSelectedEmoji();
                cir.setReturnValue(true);
                return;
            }
        }

        EditBox input = this.clientchatplus$getInput();
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && input != null) {
            if (Screen.hasShiftDown()) {
                input.setMaxLength(2048);
                input.insertText(" ↵ ");
                cir.setReturnValue(true);
                return;
            }
            String text = input.getValue();
            if (text.contains("↵")) {
                String[] lines = text.split("\\s*↵\\s*");
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i].trim();
                    if (!line.isEmpty()) {
                        ((ChatScreen) (Object) this).handleChatInput(line, i == 0);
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

    @Inject(method = "keyPressed", at = @At("TAIL"))
    private void onKeyPressedTail(int key, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        clientchatplus$updateEmojiAutocomplete();
    }

    @Inject(method = "charTyped", at = @At("TAIL"))
    private void onCharTypedTail(char codePoint, int modifiers, CallbackInfoReturnable<Boolean> cir) {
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
