package com.kyfstore.ClientChatPlus.chat;

import com.kyfstore.ClientChatPlus.config.ChatConfig;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

public class CustomChatRenderer {
    private static Style hoveredStyle = null;
    private static final List<ClickZone> activeClickZones = new ArrayList<>();
    private static ChatCodeBlock lastCopiedBlock = null;
    private static long lastCopiedAtNanos = 0L;
    private static UUID lastCopiedMessageId = null;
    private static long lastCopiedMessageAtNanos = 0L;
    private static String lightboxImageUrl = null;
    private static MediaCacheManager.CachedAttachment lightboxVideoAttachment = null;

    public static boolean isLightboxOpen() {
        return lightboxImageUrl != null || lightboxVideoAttachment != null;
    }

    public static void closeLightbox() {
        lightboxImageUrl = null;
        lightboxVideoAttachment = null;
    }

    private static boolean uploadingFile = false;
    private static boolean gifPickerOpen = false;
    private static MediaUploadAndGifService.GifProvider gifProvider = MediaUploadAndGifService.GifProvider.TENOR;
    private static String gifSearchQuery = "";
    private static boolean gifLoading = false;
    private static List<MediaUploadAndGifService.GifSearchResult> gifResults = List.of();

    public static boolean isGifPickerOpen() {
        return gifPickerOpen;
    }

    public static void closeGifPicker() {
        gifPickerOpen = false;
    }

    private static BiConsumer<String, Boolean> chatInputHandler = null;

    public static void setChatInputHandler(java.util.function.BiConsumer<String, Boolean> handler) {
        chatInputHandler = handler;
    }

    public static void sendOrInsertToChat(String text, boolean autoSend) {
        if (chatInputHandler != null) {
            chatInputHandler.accept(text, autoSend);
        }
    }

    private static List<TwemojiManager.EmojiSuggestion> emojiSuggestions = List.of();
    private static int selectedEmojiIndex = 0;
    private static java.util.function.Consumer<String> emojiApplyHandler = null;

    public static boolean isEmojiAutocompleteOpen() {
        return !emojiSuggestions.isEmpty() && emojiApplyHandler != null;
    }

    public static void setEmojiAutocomplete(List<TwemojiManager.EmojiSuggestion> suggestions, java.util.function.Consumer<String> onApply) {
        emojiSuggestions = suggestions;
        emojiApplyHandler = onApply;
        selectedEmojiIndex = 0;
    }

    public static void clearEmojiAutocomplete() {
        emojiSuggestions = List.of();
        emojiApplyHandler = null;
        selectedEmojiIndex = 0;
    }

    public static void moveEmojiSelection(int delta) {
        if (emojiSuggestions.isEmpty()) return;
        int size = emojiSuggestions.size();
        selectedEmojiIndex = (selectedEmojiIndex + delta + size) % size;
    }

    public static void acceptSelectedEmoji() {
        if (!isEmojiAutocompleteOpen()) return;
        int idx = Math.clamp(selectedEmojiIndex, 0, emojiSuggestions.size() - 1);
        emojiApplyHandler.accept(emojiSuggestions.get(idx).shortcode());
    }

    public static void appendGifSearchChar(char c) {
        if (gifSearchQuery.length() < 40) {
            gifSearchQuery += c;
            triggerGifSearch();
        }
    }

    public static void backspaceGifSearch() {
        if (!gifSearchQuery.isEmpty()) {
            gifSearchQuery = gifSearchQuery.substring(0, gifSearchQuery.length() - 1);
            triggerGifSearch();
        }
    }

    public static void triggerGifSearch() {
        gifLoading = true;
        final MediaUploadAndGifService.GifProvider activeProvider = gifProvider;
        final String activeQuery = gifSearchQuery;
        MediaUploadAndGifService.searchGifs(activeProvider, activeQuery, results -> {
            if (gifProvider == activeProvider && gifSearchQuery.equals(activeQuery)) {
                gifResults = results;
                gifLoading = false;
            }
        });
    }

    public static int getChatWidth(Minecraft mc) {
        return Mth.floor(mc.options.chatWidth().get() * 280.0 + 40.0);
    }

    public static int getChatHeight(Minecraft mc, boolean focused) {
        double optionValue = focused ? mc.options.chatHeightFocused().get() : mc.options.chatHeightUnfocused().get();
        return Mth.floor(optionValue * 160.0 + 20.0);
    }

    private static String formatDuration(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return mins + ":" + (secs < 10 ? "0" + secs : secs);
    }

    public static void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean focused) {
        Minecraft mc = Minecraft.getInstance();
        ChatHistoryManager manager = ChatHistoryManager.getInstance();
        List<RichChatMessage> messages = manager.getVisibleMessages();

        Font font = mc.font;
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        ChatConfig cfg = ChatConfig.get();
        float scale = cfg.chatScale;
        int chatWidth = Mth.floor(getChatWidth(mc) / scale);
        int chatHeight = Mth.floor(getChatHeight(mc, focused) / scale);

        int leftX = cfg.offsetX;
        int bottomY = screenHeight - cfg.offsetY;
        int topY = bottomY - chatHeight;

        if (focused) {
            hoveredStyle = null;
            activeClickZones.clear();
            if (!isLightboxOpen()) {
                renderTopToolbar(graphics, font, leftX, Math.max(2, topY - 14), Mth.ceil(chatWidth * scale), mouseX, mouseY, manager);
            }
        }

        if (messages.isEmpty()) {
            if (focused && isLightboxOpen()) {
                renderLightboxModal(graphics, font, mc, mouseX, mouseY, mc.getWindow().getGuiScaledWidth(), screenHeight);
            } else if (focused && gifPickerOpen) {
                renderGifPickerModal(graphics, font, leftX, bottomY - 2, mouseX, mouseY);
            } else if (focused && isEmojiAutocompleteOpen()) {
                renderEmojiAutocompletePopup(graphics, font, leftX, screenHeight - 18, mouseX, mouseY);
            }
            return;
        }

        float pushOffset = manager.updateAndGetPushOffset();

        int totalHistoryHeight = 0;
        for (RichChatMessage msg : messages) {
            msg.recalculateLayout(font, chatWidth);
            totalHistoryHeight += msg.totalHeight;
        }
        manager.setMaxScrollPixels(Math.max(0, totalHistoryHeight - chatHeight));
        int scrollPixels = focused ? manager.getScrollPixels() : 0;

        graphics.enableScissor(leftX - 2, topY, leftX + Mth.ceil(chatWidth * scale) + 8, bottomY + 4);

        float cursorY = bottomY + pushOffset + (scrollPixels * scale);

        for (RichChatMessage msg : messages) {
            float idleAlpha = msg.getIdleFadeAlpha(focused);
            if (idleAlpha <= 0.01f) continue;

            msg.recalculateLayout(font, chatWidth);
            float scaledHeight = msg.totalHeight * scale;
            cursorY -= scaledHeight;

            if (cursorY > bottomY) {
                continue;
            }
            if (cursorY + scaledHeight < topY) {
                break;
            }

            float progress = msg.getAppearProgress();
            float combinedAlpha = progress * idleAlpha;
            if (combinedAlpha <= 0.01f) continue;

            float slideOffsetY = (1.0f - progress) * 12.0f;
            float drawY = cursorY + slideOffsetY;

            int screenMsgLeft = leftX - 2;
            int screenMsgTop = Mth.floor(drawY - 1);
            int screenMsgRight = leftX + Mth.ceil((chatWidth + 4) * scale);
            int screenMsgBottom = Mth.floor(drawY + scaledHeight - 1);

            boolean isMsgHovered = focused
                    && mouseX >= screenMsgLeft && mouseX <= screenMsgRight
                    && mouseY >= Math.max(topY, screenMsgTop) && mouseY <= Math.min(bottomY, screenMsgBottom);

            graphics.pose().pushMatrix();
            graphics.pose().translate((float) leftX, drawY);
            graphics.pose().scale(scale, scale);

            int bgOpacity = (int) (mc.options.textBackgroundOpacity().get() * 255.0 * combinedAlpha);
            if (msg.isMention) {
                bgOpacity = Math.max(bgOpacity, (int) (115 * combinedAlpha));
            }
            if (isMsgHovered) {
                bgOpacity = Math.min(255, bgOpacity + 45);
            }
            if (bgOpacity > 3) {
                int baseRgb = msg.isMention ? 0x3A2600 : (msg.bookmarked ? 0x2B2200 : 0x000000);
                int bgColor = (bgOpacity << 24) | baseRgb;
                graphics.fill(-2, -1, chatWidth + 4, msg.totalHeight - 1, bgColor);
            }

            int textAlpha = Math.max(4, Math.clamp((int) (combinedAlpha * 255.0f), 0, 255));
            if (msg.isMention) {
                graphics.fill(-2, -1, 0, msg.totalHeight - 1, (textAlpha << 24) | 0xFFAA00);
            }
            int textColor = (textAlpha << 24) | 0xFFFFFF;

            int lineY = 1;
            for (ChatFormattedLine fLine : msg.formattedLines) {
                if (fLine.visualRows.isEmpty() && !msg.codeBlocks.isEmpty()) {
                    continue;
                }
                int indent = ((fLine.isBullet || fLine.isQuote) && !fLine.hasSenderPrefix) ? 10 : 0;
                int markerX = 2;
                if (fLine.hasSenderPrefix && !fLine.spans.isEmpty() && (fLine.isBullet || fLine.isQuote)) {
                    markerX = Mth.ceil(font.width(fLine.spans.getFirst().content()) * fLine.spans.getFirst().scale()) + 1;
                }
                if (fLine.isBullet) {
                    graphics.text(font, "•", markerX, lineY, textColor, true);
                } else if (fLine.isQuote) {
                    int quoteH = 0;
                    for (ChatFormattedLine.VisualRow r : fLine.visualRows) quoteH += r.height;
                    if (quoteH > 0) {
                        graphics.fill(markerX, lineY, markerX + 2, lineY + quoteH - 1, (textAlpha << 24) | 0x72767D);
                    }
                }

                for (ChatFormattedLine.VisualRow row : fLine.visualRows) {
                    for (ChatFormattedLine.PositionedPiece piece : row.pieces) {
                        float pieceX = indent + piece.offsetX();
                        float pieceY = lineY + (row.height - (font.lineHeight + cfg.lineSpacing) * piece.scale()) * 0.5f;

                        if (piece.emojiUrl() != null) {
                            int emojiSize = Mth.ceil(font.lineHeight * piece.scale());
                            Identifier emojiTex = TwemojiManager.getOrFetchEmojiTexture(piece.emojiUrl());
                            if (emojiTex != null) {
                                graphics.blit(GuiPipeline.TEXTURED, emojiTex, Mth.floor(pieceX), Mth.floor(pieceY), 0.0f, 0.0f, emojiSize, emojiSize, emojiSize, emojiSize);
                            } else {
                                graphics.text(font, piece.emojiTooltip() != null ? piece.emojiTooltip() : "?", Mth.floor(pieceX), Mth.floor(pieceY), textColor, true);
                            }
                            if (isMsgHovered && piece.emojiTooltip() != null) {
                                int ex1 = leftX + Mth.floor(pieceX * scale);
                                int ey1 = Mth.floor(drawY + pieceY * scale);
                                int ex2 = ex1 + Mth.ceil(emojiSize * scale);
                                int ey2 = ey1 + Mth.ceil(emojiSize * scale);
                                if (mouseX >= ex1 && mouseX <= ex2 && mouseY >= ey1 && mouseY <= ey2) {
                                    hoveredStyle = Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(Component.literal(piece.emojiTooltip())));
                                }
                            }
                            continue;
                        }

                        graphics.pose().pushMatrix();
                        graphics.pose().translate(pieceX, pieceY);
                        graphics.pose().scale(piece.scale(), piece.scale());
                        renderInlineCodePillBackgrounds(graphics, font, piece.seq(), textAlpha);
                        graphics.text(font, piece.seq(), 0, 0, textColor, true);
                        graphics.pose().popMatrix();

                        if (isMsgHovered && piece.seq() != null) {
                            float rowScreenTop = drawY + lineY * scale;
                            float rowScreenBottom = rowScreenTop + row.height * scale;
                            if (mouseY >= rowScreenTop && mouseY <= rowScreenBottom) {
                                int localX = Mth.floor(((mouseX - leftX) / scale - pieceX) / piece.scale());
                                Style s = getStyleAtX(font, piece.seq(), localX);
                                if (s != null) {
                                    hoveredStyle = s;
                                }
                            }
                        }
                    }
                    lineY += row.height;
                }
            }

            for (ChatCodeBlock block : msg.codeBlocks) {
                int boxW = chatWidth - 2;
                int boxH = block.boxHeight;
                int borderCol = (textAlpha << 24) | 0x2B2D31;
                int bodyCol = (textAlpha << 24) | 0x16181D;
                int headerCol = (textAlpha << 24) | 0x1E2128;

                graphics.fill(0, lineY, boxW, lineY + boxH, borderCol);
                graphics.fill(1, lineY + 1, boxW - 1, lineY + boxH - 1, bodyCol);
                graphics.fill(1, lineY + 1, boxW - 1, lineY + 13, headerCol);

                graphics.text(font, block.language, 5, lineY + 3, (textAlpha << 24) | 0x99AAB5, false);

                renderCopyButton(graphics, font, mc, block, boxW - 2, lineY + 2, leftX, drawY, scale, textAlpha, mouseX, mouseY, focused);

                int codeY = lineY + 16;
                for (FormattedCharSequence codeLine : block.wrappedLines) {
                    graphics.text(font, codeLine, 5, codeY, textColor, false);
                    codeY += font.lineHeight + 2;
                }

                lineY += boxH + 4;
            }

            for (String imgUrl : msg.inlineImageUrls) {
                MediaCacheManager.CachedImage img = MediaCacheManager.get().getOrFetchImage(imgUrl);
                Identifier currentTex = img.getCurrentTextureId();
                if (img.ready && currentTex != null && img.width > 0 && img.height > 0) {
                    int maxImgW = Math.min(chatWidth - 4, 220);
                    int maxImgH = 120;
                    float ratio = Math.min(1.0f, Math.min((float) maxImgW / img.width, (float) maxImgH / img.height));
                    int drawW = Math.max(1, Mth.floor(img.width * ratio));
                    int drawH = Math.max(1, Mth.floor(img.height * ratio));
                    graphics.blit(GuiPipeline.TEXTURED, currentTex, 0, lineY, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
                    if (focused && !isLightboxOpen()) {
                        int ix1 = leftX;
                        int iy1 = Mth.floor(drawY + lineY * scale);
                        int ix2 = leftX + Mth.ceil(drawW * scale);
                        int iy2 = Mth.floor(drawY + (lineY + drawH) * scale);
                        if (mouseX >= ix1 && mouseX <= ix2 && mouseY >= iy1 && mouseY <= iy2) {
                            graphics.requestCursor(CursorTypes.POINTING_HAND);
                        }
                        final String targetImgUrl = imgUrl;
                        activeClickZones.add(new ClickZone(ix1, iy1, ix2, iy2, () -> {
                            lightboxVideoAttachment = null;
                            lightboxImageUrl = targetImgUrl;
                        }));
                    }
                    lineY += drawH + 4;
                } else if (!img.failed) {
                    graphics.text(font, "§7[Loading image...]", 0, lineY, textColor, true);
                    lineY += font.lineHeight + 4;
                } else {
                    String failLabel = "§9§n[Image unavailable: " + MediaCacheManager.extractFileName(imgUrl) + "]";
                    graphics.text(font, failLabel, 0, lineY, textColor, true);
                    if (focused && !isLightboxOpen()) {
                        int fx1 = leftX;
                        int fy1 = Mth.floor(drawY + lineY * scale);
                        int fx2 = leftX + Mth.ceil(font.width(failLabel) * scale);
                        int fy2 = fy1 + Mth.ceil(font.lineHeight * scale);
                        if (mouseX >= fx1 && mouseX <= fx2 && mouseY >= fy1 && mouseY <= fy2) {
                            graphics.requestCursor(CursorTypes.POINTING_HAND);
                        }
                        final String openUrl = imgUrl;
                        activeClickZones.add(new ClickZone(fx1, fy1, fx2, fy2, () -> {
                            try {
                                ScreenClickInvoker.invoke(mc.gui.screen(), new ClickEvent.OpenUrl(URI.create(openUrl)));
                            } catch (Exception ignored) {
                            }
                        }));
                    }
                    lineY += font.lineHeight + 4;
                }
            }

            for (String attUrl : msg.attachmentUrls) {
                MediaCacheManager.CachedAttachment att = MediaCacheManager.get().getOrFetchAttachment(attUrl);
                if (att.videoPlayer != null && !att.videoPlayer.isBroken()) {
                    VideoPlayerHandle vp = att.videoPlayer;
                    Identifier vidTex = vp.updateAndGetTextureId();
                    int vw = vp.getWidth() > 0 ? vp.getWidth() : 176;
                    int vh = vp.getHeight() > 0 ? vp.getHeight() : 99;
                    int maxVidW = Math.min(chatWidth - 4, 220);
                    int maxVidH = 120;
                    float ratio = Math.min(1.0f, Math.min((float) maxVidW / vw, (float) maxVidH / vh));
                    int drawW = Math.max(150, Mth.floor(vw * ratio));
                    int drawH = Math.max(64, Mth.floor(vh * ratio));
                    int cardW = drawW + 4;
                    int controlsY = lineY + 13 + drawH;
                    int cardH = 13 + drawH + 17;

                    graphics.fill(0, lineY, cardW, lineY + cardH, (textAlpha << 24) | 0x2B2D31);
                    graphics.fill(1, lineY + 1, cardW - 1, lineY + cardH - 1, (textAlpha << 24) | 0x16181D);

                    String shortName = att.fileName.length() > 28 ? att.fileName.substring(0, 25) + "..." : att.fileName;
                    graphics.text(font, shortName, 5, lineY + 3, (textAlpha << 24) | 0x58A6FF, false);

                    int vidTop = lineY + 13;
                    graphics.fill(2, vidTop, 2 + drawW, vidTop + drawH, (textAlpha << 24) | 0x050507);
                    if (vidTex != null && vp.getWidth() > 0 && vp.getHeight() > 0) {
                        graphics.blit(GuiPipeline.TEXTURED, vidTex, 2, vidTop, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
                    } else {
                        String statusLabel = vp.isPaused() ? "Click ▶ to Play" : "Loading video...";
                        int labelX = 2 + Math.max(4, (drawW - font.width(statusLabel)) / 2);
                        int labelY = vidTop + Math.max(4, (drawH - font.lineHeight) / 2);
                        graphics.text(font, statusLabel, labelX, labelY, (textAlpha << 24) | 0x8899AA, false);
                    }

                    graphics.fill(2, controlsY, cardW - 2, controlsY + 15, (textAlpha << 24) | 0x1E2128);
                    String pauseIcon = vp.isPaused() ? "▶" : "⏸";
                    graphics.text(font, pauseIcon, 5, controlsY + 4, (textAlpha << 24) | 0xFFFFFF, false);

                    long curMs = vp.getTimeMs();
                    long durMs = vp.getDurationMs();
                    String timeLabel = formatDuration(curMs) + "/" + formatDuration(durMs);
                    int timeW = font.width(timeLabel);

                    int muteX = cardW - 36;
                    int volBarX1 = cardW - 25;
                    int volBarW = 20;
                    int timeX = muteX - timeW - 4;
                    int seekBarX1 = 16;
                    int seekBarX2 = Math.max(seekBarX1 + 20, timeX - 4);
                    int seekBarW = seekBarX2 - seekBarX1;

                    graphics.fill(seekBarX1, controlsY + 6, seekBarX2, controlsY + 9, (textAlpha << 24) | 0x3A3F4B);
                    float vidProgress = (durMs > 0) ? Math.clamp((float) curMs / (float) durMs, 0.0f, 1.0f) : 0.0f;
                    int fillW = Mth.floor(seekBarW * vidProgress);
                    if (fillW > 0) {
                        graphics.fill(seekBarX1, controlsY + 6, seekBarX1 + fillW, controlsY + 9, (textAlpha << 24) | 0x5865F2);
                    }
                    graphics.fill(seekBarX1 + fillW - 1, controlsY + 5, seekBarX1 + fillW + 2, controlsY + 10, (textAlpha << 24) | 0xFFFFFF);

                    graphics.text(font, timeLabel, timeX, controlsY + 4, (textAlpha << 24) | 0xB9BBBE, false);

                    String muteIcon = vp.isMuted() ? "🔇" : "🔊";
                    graphics.text(font, muteIcon, muteX, controlsY + 4, (textAlpha << 24) | 0xDCDDDE, false);

                    graphics.fill(volBarX1, controlsY + 6, volBarX1 + volBarW, controlsY + 9, (textAlpha << 24) | 0x3A3F4B);
                    int volFillW = Mth.floor(volBarW * (vp.getVolume() / 100.0f));
                    if (volFillW > 0) {
                        graphics.fill(volBarX1, controlsY + 6, volBarX1 + volFillW, controlsY + 9, (textAlpha << 24) | 0x57F287);
                    }

                    if (focused && !isLightboxOpen()) {
                        int vidTopScr = Mth.floor(drawY + vidTop * scale);
                        int vidBotScr = Mth.floor(drawY + (vidTop + drawH) * scale);
                        int vidX1 = leftX + Mth.floor(2 * scale);
                        int vidX2 = leftX + Mth.ceil((2 + drawW) * scale);
                        if (mouseX >= vidX1 && mouseX <= vidX2 && mouseY >= vidTopScr && mouseY <= vidBotScr) {
                            graphics.requestCursor(CursorTypes.POINTING_HAND);
                        }
                        final MediaCacheManager.CachedAttachment targetAtt = att;
                        activeClickZones.add(new ClickZone(vidX1, vidTopScr, vidX2, vidBotScr, () -> {
                            lightboxImageUrl = null;
                            lightboxVideoAttachment = targetAtt;
                        }));

                        int ctrlTopScr = Mth.floor(drawY + controlsY * scale);
                        int ctrlBotScr = Mth.floor(drawY + (controlsY + 15) * scale);

                        int pX1 = leftX + Mth.floor(2 * scale);
                        int pX2 = leftX + Mth.ceil(15 * scale);
                        activeClickZones.add(new ClickZone(pX1, ctrlTopScr, pX2, ctrlBotScr, vp::togglePause));

                        int sX1 = leftX + Mth.floor(seekBarX1 * scale);
                        int sX2 = leftX + Mth.ceil(seekBarX2 * scale);
                        final long totalDur = durMs;
                        final int sLeft = sX1;
                        final int sWidth = Math.max(1, sX2 - sX1);
                        activeClickZones.add(new ClickZone(sX1, ctrlTopScr, sX2, ctrlBotScr, () -> {
                            if (totalDur > 0) {
                                double pct = Math.clamp((mc.mouseHandler.getScaledXPos(Minecraft.getInstance().getWindow()) * mc.getWindow().getGuiScaledWidth() / (double) mc.getWindow().getScreenWidth() - sLeft) / (double) sWidth, 0.0, 1.0);
                                vp.seekMs((long) (totalDur * pct));
                            }
                        }));

                        int mX1 = leftX + Mth.floor(muteX * scale);
                        int mX2 = leftX + Mth.ceil((muteX + 10) * scale);
                        activeClickZones.add(new ClickZone(mX1, ctrlTopScr, mX2, ctrlBotScr, vp::toggleMute));

                        int vX1 = leftX + Mth.floor(volBarX1 * scale);
                        int vX2 = leftX + Mth.ceil((volBarX1 + volBarW) * scale);
                        final int vLeft = vX1;
                        final int vWidth = Math.max(1, vX2 - vX1);
                        activeClickZones.add(new ClickZone(vX1, ctrlTopScr, vX2, ctrlBotScr, () -> {
                            double pct = Math.clamp((mc.mouseHandler.getScaledXPos(Minecraft.getInstance().getWindow()) * mc.getWindow().getGuiScaledWidth() / (double) mc.getWindow().getScreenWidth() - vLeft) / (double) vWidth, 0.0, 1.0);
                            vp.setVolume((int) Math.round(pct * 100.0));
                        }));

                        int linkX1 = leftX + Mth.floor(4 * scale);
                        int linkY1 = Mth.floor(drawY + (lineY + 1) * scale);
                        int linkX2 = leftX + Mth.ceil(cardW * scale);
                        int linkY2 = Mth.floor(drawY + (lineY + 12) * scale);
                        activeClickZones.add(new ClickZone(linkX1, linkY1, linkX2, linkY2, () -> {
                            try {
                                ScreenClickInvoker.invoke(mc.gui.screen(), new ClickEvent.OpenUrl(URI.create(att.url)));
                            } catch (Exception ignored) {
                            }
                        }));
                    }
                    lineY += cardH + 4;
                    continue;
                }

                boolean hasPreview = att.textPreviewBlock != null;
                int cardW = hasPreview ? (chatWidth - 2) : Math.min(chatWidth - 4, Math.max(145, font.width(att.fileName) + 42));
                int innerCodeH = hasPreview ? Math.max(font.lineHeight, att.textPreviewBlock.wrappedLines.size() * (font.lineHeight + 2)) : 0;
                int cardH = hasPreview ? (24 + innerCodeH + 4) : 20;

                graphics.fill(0, lineY, cardW, lineY + cardH, (textAlpha << 24) | 0x2B2D31);
                graphics.fill(1, lineY + 1, cardW - 1, lineY + cardH - 1, (textAlpha << 24) | 0x1E2229);
                graphics.fill(0, lineY, 2, lineY + cardH, (textAlpha << 24) | 0x5865F2);

                if (att.isVideo) {
                    graphics.fill(5, lineY + 4, 16, lineY + 15, (textAlpha << 24) | 0x5865F2);
                    graphics.text(font, "▶", 8, lineY + 6, (textAlpha << 24) | 0xFFFFFF, false);
                } else {
                    drawFilePaperclipIcon(graphics, 6, lineY + 4, textAlpha);
                }
                graphics.text(font, att.fileName, 20, lineY + 2, (textAlpha << 24) | 0x58A6FF, false);
                graphics.text(font, att.sizeLabel, 20, lineY + 11, (textAlpha << 24) | 0x99AAB5, false);
                if (hasPreview) {
                    renderCopyButton(graphics, font, mc, att.textPreviewBlock, cardW - 3, lineY + 4, leftX, drawY, scale, textAlpha, mouseX, mouseY, focused);
                    graphics.fill(2, lineY + 21, cardW - 2, lineY + cardH - 2, (textAlpha << 24) | 0x14161B);
                    int codeY = lineY + 24;
                    for (FormattedCharSequence codeLine : att.textPreviewBlock.wrappedLines) {
                        graphics.text(font, codeLine, 6, codeY, textColor, false);
                        codeY += font.lineHeight + 2;
                    }
                }
                if (isMsgHovered) {
                    int screenCardX1 = leftX + Mth.floor(20 * scale);
                    int screenCardY1 = Mth.floor(drawY + (lineY + 1) * scale);
                    int screenCardX2 = leftX + Mth.ceil((20 + font.width(att.fileName)) * scale);
                    int screenCardY2 = screenCardY1 + Mth.ceil(11 * scale);
                    if (mouseX >= screenCardX1 && mouseX <= screenCardX2 && mouseY >= screenCardY1 && mouseY <= screenCardY2) {
                        graphics.requestCursor(CursorTypes.POINTING_HAND);
                    }
                    activeClickZones.add(new ClickZone(screenCardX1, screenCardY1, screenCardX2, screenCardY2, () -> {
                        try {
                            ScreenClickInvoker.invoke(mc.gui.screen(), new ClickEvent.OpenUrl(URI.create(att.url)));
                        } catch (Exception ignored) {
                        }
                    }));
                }
                lineY += cardH + 4;
            }
            graphics.pose().popMatrix();
            if (isMsgHovered) {
                renderMessageButtons(graphics, font, mc, screenMsgRight - 2, screenMsgTop + 1, mouseX, mouseY, msg, manager);
            }
        }
        graphics.disableScissor();
        if (focused && isLightboxOpen()) {
            renderLightboxModal(graphics, font, mc, mouseX, mouseY, mc.getWindow().getGuiScaledWidth(), screenHeight);
            return;
        }
        if (focused && gifPickerOpen) {
            renderGifPickerModal(graphics, font, leftX, bottomY - 2, mouseX, mouseY);
        }
        if (focused && isEmojiAutocompleteOpen() && !gifPickerOpen && !isLightboxOpen()) {
            renderEmojiAutocompletePopup(graphics, font, leftX, screenHeight - 18, mouseX, mouseY);
        }
        if (focused && manager.getUnreadNewMessages() > 0 && manager.getScrollPixels() > 0) {
            renderNewMessagesPill(graphics, font, leftX, bottomY - 14, Mth.ceil(chatWidth * scale), mouseX, mouseY, manager);
        }
        if (focused && hoveredStyle != null) {
            if (hoveredStyle.getClickEvent() != null) {
                graphics.requestCursor(CursorTypes.POINTING_HAND);
            }
            if (hoveredStyle.getClickEvent() instanceof ClickEvent.OpenUrl(URI uri)) {
                String url = uri.toString();
                boolean isImg = MediaCacheManager.isImageUrl(url);
                MediaCacheManager.CachedImage preview = null;
                if (isImg && cfg.renderImages) {
                    preview = MediaCacheManager.get().getOrFetchImage(url);
                } else if (!isImg && cfg.websiteHoverPreviews) {
                    preview = MediaCacheManager.get().getOrFetchWebsitePreview(url);
                }
                if (preview != null) {
                    renderHoverPreviewPopup(graphics, font, url, preview, mouseX, mouseY, mc.getWindow().getGuiScaledWidth(), screenHeight);
                    return;
                }
            }
            HoverEvent hover = hoveredStyle.getHoverEvent();
            if (hover instanceof HoverEvent.ShowText(Component value)) {
                graphics.setTooltipForNextFrame(font, font.split(value, 220), mouseX, mouseY);
            }
        }
    }

    private static void renderNewMessagesPill(GuiGraphicsExtractor graphics, Font font, int leftX, int y, int scaledChatWidth, int mouseX, int mouseY, ChatHistoryManager manager) {
        int count = manager.getUnreadNewMessages();
        String label = "↓ " + count + (count == 1 ? " New Message" : " New Messages");
        int w = font.width(label) + 12;
        int h = 13;
        int x = leftX + Math.max(4, (scaledChatWidth - w) / 2);
        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        int borderCol = hovered ? 0xFFFF6B6B : 0xFFDA373C;
        int bgCol = hovered ? 0xF0B8252A : 0xE68F1B1F;
        graphics.fill(x, y, x + w, y + h, borderCol);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, bgCol);
        graphics.text(font, label, x + 6, y + 3, 0xFFFFFFFF, true);
        if (hovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        activeClickZones.add(new ClickZone(x, y, x + w, y + h, manager::jumpToBottom));
    }

    private static void drawFilePaperclipIcon(GuiGraphicsExtractor graphics, int x, int y, int alpha) {
        int docCol = (alpha << 24) | 0xB9BBBE;
        int foldCol = (alpha << 24) | 0x72767D;
        int clipCol = (alpha << 24) | 0x58A6FF;
        graphics.fill(x, y, x + 7, y + 11, docCol);
        graphics.fill(x + 7, y + 2, x + 9, y + 11, docCol);
        graphics.fill(x + 7, y, x + 9, y + 2, foldCol);
        graphics.fill(x + 2, y + 3, x + 6, y + 4, foldCol);
        graphics.fill(x + 2, y + 5, x + 7, y + 6, foldCol);
        graphics.fill(x + 2, y + 7, x + 5, y + 8, foldCol);
        graphics.fill(x + 8, y + 4, x + 11, y + 12, clipCol);
        graphics.fill(x + 9, y + 5, x + 10, y + 11, (alpha << 24) | 0x1E2229);
    }

    private static void renderCopyButton(GuiGraphicsExtractor graphics, Font font, Minecraft mc, ChatCodeBlock block, int rightX, int topY, int leftX, float drawY, float scale, int textAlpha, int mouseX, int mouseY, boolean focused) {
        boolean recentlyCopied = (block == lastCopiedBlock) && (System.nanoTime() - lastCopiedAtNanos < 1_500_000_000L);
        String copyLabel = recentlyCopied ? "Copied!" : "Copy";
        int copyW = font.width(copyLabel) + 6;
        int copyX1 = rightX - copyW;
        int copyY1 = topY;
        int copyX2 = rightX;
        int copyY2 = topY + 10;
        int screenCopyX1 = leftX + Mth.floor(copyX1 * scale);
        int screenCopyY1 = Mth.floor(drawY + copyY1 * scale);
        int screenCopyX2 = leftX + Mth.ceil(copyX2 * scale);
        int screenCopyY2 = Mth.floor(drawY + copyY2 * scale);
        boolean copyHovered = focused && mouseX >= screenCopyX1 && mouseX <= screenCopyX2 && mouseY >= screenCopyY1 && mouseY <= screenCopyY2;
        graphics.fill(copyX1, copyY1, copyX2, copyY2, (textAlpha << 24) | (copyHovered ? 0x3B404A : 0x262930));
        graphics.text(font, copyLabel, copyX1 + 3, copyY1 + 1, (textAlpha << 24) | (recentlyCopied ? 0x57F287 : 0xDCDDDE), false);
        if (copyHovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        if (focused) {
            activeClickZones.add(new ClickZone(screenCopyX1, screenCopyY1, screenCopyX2, screenCopyY2, () -> {
                mc.keyboardHandler.setClipboard(block.rawCode);
                lastCopiedBlock = block;
                lastCopiedAtNanos = System.nanoTime();
            }));
        }
    }

    private static void renderHoverPreviewPopup(GuiGraphicsExtractor graphics, Font font, String url, MediaCacheManager.CachedImage img, int mouseX, int mouseY, int screenW, int screenH) {
        int boxW = 180;
        int drawW = 0;
        int drawH = 0;
        Identifier currentTex = img.getCurrentTextureId();
        boolean hasImage = img.ready && currentTex != null && img.width > 0 && img.height > 0;
        boolean hasTitle = img.siteTitle != null && !img.siteTitle.isBlank();
        boolean hasDesc = img.siteDescription != null && !img.siteDescription.isBlank();

        if (hasImage) {
            float ratio = Math.min(1.0f, Math.min(180.0f / img.width, 100.0f / img.height));
            drawW = Math.max(1, Mth.floor(img.width * ratio));
            drawH = Math.max(1, Mth.floor(img.height * ratio));
            boxW = Math.max(150, drawW + 8);
        }

        List<FormattedCharSequence> descLines = hasDesc ? font.split(Component.literal(img.siteDescription), boxW - 8) : List.of();
        if (descLines.size() > 3) {
            descLines = descLines.subList(0, 3);
        }

        int contentH = 14;
        if (hasTitle) contentH += 11;
        if (!descLines.isEmpty()) contentH += descLines.size() * (font.lineHeight + 1) + 2;
        if (hasImage) {
            contentH += drawH + 4;
        } else if (!hasTitle && !hasDesc) {
            contentH += 12;
        }

        int px = Math.min(screenW - boxW - 4, mouseX + 10);
        int py = Math.max(4, Math.min(screenH - contentH - 4, mouseY - contentH - 6));

        graphics.fill(px - 1, py - 1, px + boxW + 1, py + contentH + 1, 0xFF3A3F4B);
        graphics.fill(px, py, px + boxW, py + contentH, 0xF214161A);

        int curY = py + 4;
        String shortUrl = url.length() > 34 ? url.substring(0, 31) + "..." : url;
        graphics.text(font, shortUrl, px + 4, curY, 0xFF58A6FF, false);
        curY += 11;

        if (hasTitle) {
            String title = img.siteTitle.length() > 34 ? img.siteTitle.substring(0, 31) + "..." : img.siteTitle;
            graphics.text(font, title, px + 4, curY, 0xFFFFFFFF, true);
            curY += 11;
        }

        for (FormattedCharSequence line : descLines) {
            graphics.text(font, line, px + 4, curY, 0xFFB9BBBE, false);
            curY += font.lineHeight + 1;
        }

        if (hasImage) {
            if (!descLines.isEmpty()) curY += 2;
            graphics.blit(GuiPipeline.TEXTURED, currentTex, px + 4, curY, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
        } else if (!hasTitle && !hasDesc) {
            graphics.text(font, img.failed ? "No preview metadata" : "Loading preview...", px + 4, curY, 0xFFAAAAAA, false);
        }
    }

    private static void renderTopToolbar(GuiGraphicsExtractor graphics, Font font, int x, int y, int maxWidth, int mouseX, int mouseY, ChatHistoryManager manager) {
        int curX = x;
        int curY = y;
        int maxRight = x + Math.max(140, maxWidth);

        ChatHistoryManager.FilterTab tab = manager.getActiveTab();
        String tabLabel = switch (tab) {
            case ALL -> "All ▾";
            case BOOKMARKS -> "★ Bookmarks ▾";
            case MENTIONS -> "@ Mentions ▾";
        };
        int tabBg = switch (tab) {
            case ALL -> 0xCC2B4C7E;
            case BOOKMARKS -> 0xAA664400;
            case MENTIONS -> 0xAA7A4900;
        };
        curX += drawTooltipPillButton(graphics, font, curX, curY, tabLabel, "Switch Filter (All / Bookmarks / Mentions)", mouseX, mouseY, tabBg, () -> {
            ChatHistoryManager.FilterTab next = switch (tab) {
                case ALL -> ChatHistoryManager.FilterTab.BOOKMARKS;
                case BOOKMARKS -> ChatHistoryManager.FilterTab.MENTIONS;
                case MENTIONS -> ChatHistoryManager.FilterTab.ALL;
            };
            manager.setActiveTab(next);
        }) + 3;

        curX += drawTooltipPillButton(graphics, font, curX, curY, "📤", "Export Bookmarks", mouseX, mouseY, 0xAA111111, () -> {
            Path exported = manager.exportBookmarks();
            manager.addMessage(Component.literal("§aExported bookmarks to: " + exported.getFileName()));
        }) + 2;
        curX += drawTooltipPillButton(graphics, font, curX, curY, "📥", "Import Bookmarks", mouseX, mouseY, 0xAA111111, () -> {
            manager.importBookmarksWithFileDialog(count -> {
                manager.addMessage(Component.literal("§aImported " + count + " bookmark(s)."));
            });
        }) + 2;

        String uploadLabel = uploadingFile ? "⏳" : "📎";
        curX += drawTooltipPillButton(graphics, font, curX, curY, uploadLabel, uploadingFile ? "Uploading file..." : "Upload File", mouseX, mouseY, uploadingFile ? 0xAA2B4C7E : 0xAA111111, () -> {
            if (uploadingFile) return;
            MediaUploadAndGifService.pickAndUploadFile(
                    url -> {
                        uploadingFile = false;
                        sendOrInsertToChat(url, ChatConfig.get().autoSendUploadedUrl);
                    },
                    err -> {
                        uploadingFile = false;
                        manager.addMessage(Component.literal("§c" + err));
                    },
                    () -> uploadingFile = true
            );
        }) + 2;

        curX += drawTooltipPillButton(graphics, font, curX, curY, "GIF", "Search Tenor & Klipy GIFs", mouseX, mouseY, gifPickerOpen ? 0xCC5865F2 : 0xAA111111, () -> {
            gifPickerOpen = !gifPickerOpen;
            if (gifPickerOpen && gifResults.isEmpty() && !gifLoading) {
                triggerGifSearch();
            }
        }) + 3;

        if (manager.isSearchActive()) {
            boolean isUserMode = manager.getSearchMode() == ChatHistoryManager.SearchMode.USER;
            String modeLabel = isUserMode ? "👤 User ▾" : "🔍 Text ▾";
            int modeW = font.width(modeLabel) + 8;
            boolean blink = (System.currentTimeMillis() / 500L) % 2L == 0L;
            String placeholder = isUserMode ? "Username (Tab)..." : "Filter...";
            String queryText = manager.getSearchQuery() + (blink ? "_" : " ");
            String display = manager.getSearchQuery().isEmpty() ? placeholder : queryText;
            int inputW = Math.max(72, font.width(display) + 16);
            int totalSearchW = modeW + inputW;

            if (curX + totalSearchW > maxRight && curX > x) {
                curX = x;
                curY = Math.max(2, y - 13);
            }

            int h = 11;
            int modeBg = isUserMode ? 0xDD3B245E : 0xDD1F3A5E;
            boolean modeHover = mouseX >= curX && mouseX <= curX + modeW && mouseY >= curY && mouseY <= curY + h;
            graphics.fill(curX, curY, curX + modeW, curY + h, modeHover ? 0xEE4B3275 : modeBg);
            graphics.text(font, modeLabel, curX + 4, curY + 2, modeHover ? 0xFFFFFF55 : 0xFFE6EDF3, false);
            if (modeHover) {
                graphics.requestCursor(CursorTypes.POINTING_HAND);
                graphics.setTooltipForNextFrame(font, Component.literal("Click to switch between Text & User search"), mouseX, mouseY);
            }
            activeClickZones.add(new ClickZone(curX, curY, curX + modeW, curY + h, () -> {
                manager.setSearchMode(isUserMode ? ChatHistoryManager.SearchMode.TEXT : ChatHistoryManager.SearchMode.USER);
            }));

            int boxX = curX + modeW;
            graphics.fill(boxX, curY, boxX + inputW, curY + h, isUserMode ? 0xDD261A39 : 0xDD1A2639);
            graphics.fill(curX, curY + h - 1, boxX + inputW, curY + h, isUserMode ? 0xFFA371F7 : 0xFF58A6FF);
            graphics.text(font, display, boxX + 4, curY + 2, manager.getSearchQuery().isEmpty() ? 0xFF8899AA : 0xFFFFFFFF, false);
            activeClickZones.add(new ClickZone(boxX, curY, boxX + inputW - 12, curY + h, () -> {
            }));

            int closeX = boxX + inputW - 11;
            boolean closeHover = mouseX >= closeX && mouseX <= boxX + inputW && mouseY >= curY && mouseY <= curY + h;
            graphics.text(font, "✕", closeX + 2, curY + 2, closeHover ? 0xFFFF5555 : 0xFFAAAAAA, false);
            if (closeHover) {
                graphics.requestCursor(CursorTypes.POINTING_HAND);
            }
            activeClickZones.add(new ClickZone(closeX, curY, boxX + inputW, curY + h, () -> manager.setSearchMode(ChatHistoryManager.SearchMode.NONE)));

            if (isUserMode) {
                List<String> suggestions = manager.getUserAutocompleteSuggestions();
                if (!suggestions.isEmpty()) {
                    int dropY = curY + h + 1;
                    int dropH = suggestions.size() * 11 + 2;
                    graphics.fill(boxX, dropY, boxX + inputW, dropY + dropH, 0xF014161D);
                    graphics.fill(boxX, dropY, boxX + 1, dropY + dropH, 0xFFA371F7);
                    int itemY = dropY + 1;
                    for (String user : suggestions) {
                        boolean uHover = mouseX >= boxX && mouseX <= boxX + inputW && mouseY >= itemY && mouseY < itemY + 11;
                        if (uHover) {
                            graphics.fill(boxX + 1, itemY, boxX + inputW, itemY + 11, 0xDD2D333B);
                            graphics.requestCursor(CursorTypes.POINTING_HAND);
                        }
                        graphics.text(font, user, boxX + 5, itemY + 2, uHover ? 0xFFFFFF55 : 0xFFE6EDF3, false);
                        final String chosenUser = user;
                        activeClickZones.add(new ClickZone(boxX, itemY, boxX + inputW, itemY + 11, () -> manager.setSearchQuery(chosenUser)));
                        itemY += 11;
                    }
                }
            }
        } else {
            int searchBtnW = font.width("🔍 Search") + 8;
            if (curX + searchBtnW > maxRight && curX > x) {
                curX = x;
                curY = Math.max(2, y - 13);
            }
            drawTooltipPillButton(graphics, font, curX, curY, "🔍 Search", "Search Chat (Ctrl+F)", mouseX, mouseY, 0xAA111111, () -> manager.setSearchMode(ChatHistoryManager.SearchMode.TEXT));
        }
    }

    private static int drawTooltipPillButton(GuiGraphicsExtractor graphics, Font font, int x, int y, String label, String tooltip, int mouseX, int mouseY, int baseColor, Runnable action) {
        int w = font.width(label) + 8;
        int h = 11;
        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        graphics.fill(x, y, x + w, y + h, hovered ? 0xDD333333 : baseColor);
        graphics.text(font, label, x + 4, y + 2, hovered ? 0xFFFFFF55 : 0xFFDDDDDD, false);
        if (hovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
            if (tooltip != null && !tooltip.isEmpty()) {
                graphics.setTooltipForNextFrame(font, Component.literal(tooltip), mouseX, mouseY);
            }
        }
        activeClickZones.add(new ClickZone(x, y, x + w, y + h, action));
        return w;
    }

    private static void renderGifPickerModal(GuiGraphicsExtractor graphics, Font font, int x, int bottomY, int mouseX, int mouseY) {
        int cols = 3;
        int cellW = 72;
        int cellH = 48;
        int gap = 4;
        int pad = 6;
        int rows = 3;
        int boxW = pad * 2 + cols * cellW + (cols - 1) * gap;
        int headerH = 28;
        int boxH = headerH + pad + rows * cellH + (rows - 1) * gap + pad;
        int bx = x;
        int by = Math.max(4, bottomY - boxH);

        graphics.fill(bx - 1, by - 1, bx + boxW + 1, by + boxH + 1, 0xFF3A3F4B);
        graphics.fill(bx, by, bx + boxW, by + boxH, 0xF514161D);

        int curX = bx + pad;
        int row1Y = by + 4;
        curX += drawPillButton(graphics, font, curX, row1Y, "Tenor", mouseX, mouseY,
                gifProvider == MediaUploadAndGifService.GifProvider.TENOR ? 0xCC2B4C7E : 0xAA1E2128,
                () -> {
                    gifProvider = MediaUploadAndGifService.GifProvider.TENOR;
                    triggerGifSearch();
                }) + 3;
        curX += drawPillButton(graphics, font, curX, row1Y, "Klipy", mouseX, mouseY,
                gifProvider == MediaUploadAndGifService.GifProvider.KLIPY ? 0xCC6E3FA3 : 0xAA1E2128,
                () -> {
                    gifProvider = MediaUploadAndGifService.GifProvider.KLIPY;
                    triggerGifSearch();
                }) + 4;

        int closeX = bx + boxW - 14;
        boolean closeHover = mouseX >= closeX && mouseX <= bx + boxW - 3 && mouseY >= row1Y && mouseY <= row1Y + 11;
        graphics.text(font, "✕", closeX + 2, row1Y + 2, closeHover ? 0xFFFF5555 : 0xFFCCCCCC, false);
        if (closeHover) graphics.requestCursor(CursorTypes.POINTING_HAND);
        activeClickZones.add(new ClickZone(closeX, row1Y, bx + boxW - 3, row1Y + 11, CustomChatRenderer::closeGifPicker));

        int searchY = by + 17;
        int searchW = boxW - pad * 2;
        boolean blink = (System.currentTimeMillis() / 500L) % 2L == 0L;
        String searchDisplay = "🔍 " + (gifSearchQuery.isEmpty() ? "Type to search GIFs..." : gifSearchQuery + (blink ? "_" : " "));
        graphics.fill(bx + pad, searchY, bx + pad + searchW, searchY + 11, 0xFF1E222B);
        graphics.fill(bx + pad, searchY + 10, bx + pad + searchW, searchY + 11, 0xFF5865F2);
        graphics.text(font, searchDisplay, bx + pad + 4, searchY + 2, gifSearchQuery.isEmpty() ? 0xFF8899AA : 0xFFFFFFFF, false);

        int gridTop = by + headerH + 3;
        if (gifLoading) {
            String loadMsg = "Searching " + gifProvider.name() + "...";
            graphics.text(font, loadMsg, bx + (boxW - font.width(loadMsg)) / 2, gridTop + 56, 0xFFAAAAAA, false);
            return;
        }
        if (gifResults.isEmpty()) {
            String emptyMsg = "No GIFs found";
            graphics.text(font, emptyMsg, bx + (boxW - font.width(emptyMsg)) / 2, gridTop + 56, 0xFF888888, false);
            return;
        }

        int maxItems = Math.min(gifResults.size(), cols * rows);
        for (int i = 0; i < maxItems; i++) {
            int col = i % cols;
            int row = i / cols;
            int cx = bx + pad + col * (cellW + gap);
            int cy = gridTop + row * (cellH + gap);

            MediaUploadAndGifService.GifSearchResult item = gifResults.get(i);
            MediaCacheManager.CachedImage thumb = MediaCacheManager.get().getOrFetchImage(item.previewUrl());
            Identifier tex = thumb.getCurrentTextureId();

            boolean cellHover = mouseX >= cx && mouseX <= cx + cellW && mouseY >= cy && mouseY <= cy + cellH;
            graphics.fill(cx - 1, cy - 1, cx + cellW + 1, cy + cellH + 1, cellHover ? 0xFF5865F2 : 0xFF262A34);
            graphics.fill(cx, cy, cx + cellW, cy + cellH, 0xFF0D0F14);

            if (thumb.ready && tex != null && thumb.width > 0 && thumb.height > 0) {
                float ratio = Math.min((float) cellW / thumb.width, (float) cellH / thumb.height);
                int dw = Math.max(1, Mth.floor(thumb.width * ratio));
                int dh = Math.max(1, Mth.floor(thumb.height * ratio));
                int dx = cx + (cellW - dw) / 2;
                int dy = cy + (cellH - dh) / 2;
                graphics.blit(GuiPipeline.TEXTURED, tex, dx, dy, 0.0f, 0.0f, dw, dh, dw, dh);
            } else {
                graphics.text(font, "GIF", cx + (cellW - font.width("GIF")) / 2, cy + (cellH - font.lineHeight) / 2, 0xFF667788, false);
            }

            if (cellHover) {
                graphics.requestCursor(CursorTypes.POINTING_HAND);
            }
            final String chosenUrl = item.fullUrl();
            activeClickZones.add(new ClickZone(cx, cy, cx + cellW, cy + cellH, () -> {
                closeGifPicker();
                sendOrInsertToChat(chosenUrl, ChatConfig.get().autoSendUploadedUrl);
            }));
        }
    }

    private static void renderLightboxModal(GuiGraphicsExtractor graphics, Font font, Minecraft mc, int mouseX, int mouseY, int screenW, int screenH) {
        graphics.fill(0, 0, screenW, screenH, 0xCC0A0B0E);

        int maxModalW = Mth.floor(screenW * 0.82f);
        int maxModalH = Mth.floor(screenH * 0.78f);

        if (lightboxImageUrl != null) {
            MediaCacheManager.CachedImage img = MediaCacheManager.get().getOrFetchImage(lightboxImageUrl);
            Identifier tex = img.getCurrentTextureId();
            int iw = img.width > 0 ? img.width : 320;
            int ih = img.height > 0 ? img.height : 180;
            float ratio = Math.min(2.5f, Math.min((float) (maxModalW - 12) / iw, (float) (maxModalH - 28) / ih));
            int drawW = Math.max(120, Mth.floor(iw * ratio));
            int drawH = Math.max(80, Mth.floor(ih * ratio));
            int boxW = drawW + 8;
            int boxH = drawH + 22;
            int bx = (screenW - boxW) / 2;
            int by = (screenH - boxH) / 2;

            graphics.fill(bx - 1, by - 1, bx + boxW + 1, by + boxH + 1, 0xFF3A3F4B);
            graphics.fill(bx, by, bx + boxW, by + boxH, 0xF514161D);

            String label = MediaCacheManager.extractFileName(lightboxImageUrl);
            if (label.length() > 36) label = label.substring(0, 33) + "...";
            graphics.text(font, label, bx + 6, by + 5, 0xFF58A6FF, false);

            int closeX = bx + boxW - 14;
            boolean closeHover = mouseX >= closeX && mouseX <= bx + boxW - 2 && mouseY >= by + 2 && mouseY <= by + 15;
            graphics.text(font, "✕", closeX + 2, by + 5, closeHover ? 0xFFFF5555 : 0xFFCCCCCC, false);
            if (closeHover) graphics.requestCursor(CursorTypes.POINTING_HAND);

            if (img.ready && tex != null) {
                graphics.blit(GuiPipeline.TEXTURED, tex, bx + 4, by + 18, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
            }

            final String openUrl = lightboxImageUrl;
            activeClickZones.add(new ClickZone(0, 0, screenW, screenH, CustomChatRenderer::closeLightbox));
            activeClickZones.add(new ClickZone(bx, by, bx + boxW, by + boxH, () -> {
            }));
            activeClickZones.add(new ClickZone(closeX, by + 2, bx + boxW - 2, by + 15, CustomChatRenderer::closeLightbox));
            activeClickZones.add(new ClickZone(bx + 4, by + 3, bx + 4 + font.width(label), by + 15, () -> {
                try {
                    ScreenClickInvoker.invoke(mc.gui.screen(), new ClickEvent.OpenUrl(URI.create(openUrl)));
                } catch (Exception ignored) {
                }
            }));
            return;
        }

        if (lightboxVideoAttachment != null && lightboxVideoAttachment.videoPlayer != null) {
            VideoPlayerHandle vp = lightboxVideoAttachment.videoPlayer;
            Identifier tex = vp.updateAndGetTextureId();
            int vw = vp.getWidth() > 0 ? vp.getWidth() : 640;
            int vh = vp.getHeight() > 0 ? vp.getHeight() : 360;
            float ratio = Math.min(2.0f, Math.min((float) (maxModalW - 12) / vw, (float) (maxModalH - 36) / vh));
            int drawW = Math.max(240, Mth.floor(vw * ratio));
            int drawH = Math.max(135, Mth.floor(vh * ratio));
            int boxW = drawW + 8;
            int controlsY = 0;
            int boxH = 18 + drawH + 18;
            int bx = (screenW - boxW) / 2;
            int by = (screenH - boxH) / 2;
            controlsY = by + 18 + drawH;

            graphics.fill(bx - 1, by - 1, bx + boxW + 1, by + boxH + 1, 0xFF3A3F4B);
            graphics.fill(bx, by, bx + boxW, by + boxH, 0xF514161D);

            String title = lightboxVideoAttachment.fileName;
            if (title.length() > 40) title = title.substring(0, 37) + "...";
            graphics.text(font, title, bx + 6, by + 5, 0xFF58A6FF, false);

            int closeX = bx + boxW - 14;
            boolean closeHover = mouseX >= closeX && mouseX <= bx + boxW - 2 && mouseY >= by + 2 && mouseY <= by + 15;
            graphics.text(font, "✕", closeX + 2, by + 5, closeHover ? 0xFFFF5555 : 0xFFCCCCCC, false);
            if (closeHover) graphics.requestCursor(CursorTypes.POINTING_HAND);

            graphics.fill(bx + 4, by + 17, bx + 4 + drawW, by + 17 + drawH, 0xFF050507);
            if (tex != null && vp.getWidth() > 0 && vp.getHeight() > 0) {
                graphics.blit(GuiPipeline.TEXTURED, tex, bx + 4, by + 17, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
            }

            graphics.fill(bx + 4, controlsY, bx + boxW - 4, controlsY + 16, 0xFF1E2128);
            graphics.text(font, vp.isPaused() ? "▶" : "⏸", bx + 8, controlsY + 4, 0xFFFFFFFF, false);

            long curMs = vp.getTimeMs();
            long durMs = vp.getDurationMs();
            String timeLabel = formatDuration(curMs) + "/" + formatDuration(durMs);
            int timeW = font.width(timeLabel);
            int muteX = bx + boxW - 50;
            int volBarX1 = bx + boxW - 36;
            int volBarW = 28;
            int timeX = muteX - timeW - 6;
            int seekBarX1 = bx + 22;
            int seekBarX2 = Math.max(seekBarX1 + 30, timeX - 6);
            int seekBarW = seekBarX2 - seekBarX1;

            graphics.fill(seekBarX1, controlsY + 6, seekBarX2, controlsY + 10, 0xFF3A3F4B);
            float vidProg = (durMs > 0) ? Math.clamp((float) curMs / (float) durMs, 0.0f, 1.0f) : 0.0f;
            int fillW = Mth.floor(seekBarW * vidProg);
            if (fillW > 0) {
                graphics.fill(seekBarX1, controlsY + 6, seekBarX1 + fillW, controlsY + 10, 0xFF5865F2);
            }
            graphics.fill(seekBarX1 + fillW - 1, controlsY + 5, seekBarX1 + fillW + 2, controlsY + 11, 0xFFFFFFFF);
            graphics.text(font, timeLabel, timeX, controlsY + 4, 0xFFB9BBBE, false);
            graphics.text(font, vp.isMuted() ? "🔇" : "🔊", muteX, controlsY + 4, 0xFFDCDDDE, false);
            graphics.fill(volBarX1, controlsY + 6, volBarX1 + volBarW, controlsY + 10, 0xFF3A3F4B);
            int volFillW = Mth.floor(volBarW * (vp.getVolume() / 100.0f));
            if (volFillW > 0) {
                graphics.fill(volBarX1, controlsY + 6, volBarX1 + volFillW, controlsY + 10, 0xFF57F287);
            }
            activeClickZones.add(new ClickZone(0, 0, screenW, screenH, CustomChatRenderer::closeLightbox));
            activeClickZones.add(new ClickZone(bx, by, bx + boxW, by + boxH, () -> {
            }));
            activeClickZones.add(new ClickZone(closeX, by + 2, bx + boxW - 2, by + 15, CustomChatRenderer::closeLightbox));
            activeClickZones.add(new ClickZone(bx + 4, controlsY, bx + 20, controlsY + 16, vp::togglePause));
            final long totalDur = durMs;
            final int sLeft = seekBarX1;
            final int sWidth = Math.max(1, seekBarW);
            activeClickZones.add(new ClickZone(seekBarX1, controlsY, seekBarX2, controlsY + 16, () -> {
                if (totalDur > 0) {
                    double pct = Math.clamp((mc.mouseHandler.getScaledXPos(Minecraft.getInstance().getWindow()) * mc.getWindow().getGuiScaledWidth() / (double) mc.getWindow().getScreenWidth() - sLeft) / (double) sWidth, 0.0, 1.0);
                    vp.seekMs((long) (totalDur * pct));
                }
            }));
            activeClickZones.add(new ClickZone(muteX, controlsY, muteX + 12, controlsY + 16, vp::toggleMute));
            final int vLeft = volBarX1;
            final int vWidth = Math.max(1, volBarW);
            activeClickZones.add(new ClickZone(volBarX1, controlsY, volBarX1 + volBarW, controlsY + 16, () -> {
                double pct = Math.clamp((mc.mouseHandler.getScaledXPos(Minecraft.getInstance().getWindow()) * mc.getWindow().getGuiScaledWidth() / (double) mc.getWindow().getScreenWidth() - vLeft) / (double) vWidth, 0.0, 1.0);
                vp.setVolume((int) Math.round(pct * 100.0));
            }));
        }
    }

    private static void renderInlineCodePillBackgrounds(GuiGraphicsExtractor graphics, Font font, FormattedCharSequence seq, int textAlpha) {
        final float[] curX = {0.0f};
        final float[] pillStart = {-1.0f};
        seq.accept((index, style, codePoint) -> {
            boolean isCode = "clientchatplus:inline_code".equals(style.getInsertion());
            float charW = font.width(Component.literal(Character.toString(codePoint)).withStyle(style));
            if (isCode) {
                if (pillStart[0] < 0.0f) {
                    pillStart[0] = curX[0];
                }
            } else if (pillStart[0] >= 0.0f) {
                int x1 = Mth.floor(pillStart[0]);
                int x2 = Mth.ceil(curX[0]);
                graphics.fill(x1, -1, x2, font.lineHeight, (textAlpha << 24) | 0x2B2D31);
                graphics.fill(x1 + 1, 0, x2 - 1, font.lineHeight - 1, (textAlpha << 24) | 0x16181D);
                pillStart[0] = -1.0f;
            }
            curX[0] += charW;
            return true;
        });
        if (pillStart[0] >= 0.0f) {
            int x1 = Mth.floor(pillStart[0]);
            int x2 = Mth.ceil(curX[0]);
            graphics.fill(x1, -1, x2, font.lineHeight, (textAlpha << 24) | 0x2B2D31);
            graphics.fill(x1 + 1, 0, x2 - 1, font.lineHeight - 1, (textAlpha << 24) | 0x16181D);
        }
    }

    private static int drawPillButton(GuiGraphicsExtractor graphics, Font font, int x, int y, String label, int mouseX, int mouseY, int baseColor, Runnable action) {
        int w = font.width(label) + 8;
        int h = 11;
        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        graphics.fill(x, y, x + w, y + h, hovered ? 0xDD333333 : baseColor);
        graphics.text(font, label, x + 4, y + 2, hovered ? 0xFFFFFF55 : 0xFFDDDDDD, false);
        if (hovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        activeClickZones.add(new ClickZone(x, y, x + w, y + h, action));
        return w;
    }

    private static void renderMessageButtons(GuiGraphicsExtractor graphics, Font font, Minecraft mc, int rightEdge, int topY, int mouseX, int mouseY, RichChatMessage msg, ChatHistoryManager manager) {
        int x = rightEdge;
        x -= drawMiniIcon(graphics, font, x, topY, "✕", 0xFFFF5555, "Delete Message", mouseX, mouseY, () -> manager.deleteMessage(msg.id)) + 2;
        x -= drawMiniIcon(graphics, font, x, topY, "💾", 0xFF55FFFF, "Save to File", mouseX, mouseY, () -> {
            manager.saveSingleMessageToFile(msg);
            manager.addMessage(Component.literal("§7Saved message to clientchatplus/saved_messages.txt"));
        }) + 2;
        boolean msgCopied = msg.id.equals(lastCopiedMessageId) && (System.nanoTime() - lastCopiedMessageAtNanos < 1_500_000_000L);
        x -= drawMiniIcon(graphics, font, x, topY, msgCopied ? "✓" : "📋", msgCopied ? 0xFF57F287 : 0xFFCCCCCC, msgCopied ? "Copied!" : "Copy Message", mouseX, mouseY, () -> {
            mc.keyboardHandler.setClipboard(msg.rawText);
            lastCopiedMessageId = msg.id;
            lastCopiedMessageAtNanos = System.nanoTime();
        }) + 2;
        drawMiniIcon(graphics, font, x, topY, "★", msg.bookmarked ? 0xFFFFAA00 : 0xFFAAAAAA, msg.bookmarked ? "Unbookmark" : "Bookmark", mouseX, mouseY, () -> manager.toggleBookmark(msg));
    }

    private static int drawMiniIcon(GuiGraphicsExtractor graphics, Font font, int rightX, int y, String icon, int color, String tooltip, int mouseX, int mouseY, Runnable action) {
        int w = font.width(icon) + 4;
        int h = 10;
        int leftX = rightX - w;
        boolean hovered = mouseX >= leftX && mouseX <= rightX && mouseY >= y && mouseY <= y + h;
        graphics.fill(leftX, y, rightX, y + h, hovered ? 0xEE444444 : 0xCC181818);
        graphics.text(font, icon, leftX + 2, y + 1, color, false);
        if (hovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
            graphics.setTooltipForNextFrame(font, Component.literal(tooltip), mouseX, mouseY);
        }
        activeClickZones.add(new ClickZone(leftX, y, rightX, y + h, action));
        return w;
    }

    private static Style getStyleAtX(Font font, FormattedCharSequence seq, int targetX) {
        if (targetX < 0) return null;
        final float[] currentX = {0.0f};
        final Style[] found = {null};
        seq.accept((index, style, codePoint) -> {
            float charWidth = font.width(Component.literal(Character.toString(codePoint)).withStyle(style));
            if (targetX >= currentX[0] && targetX < currentX[0] + charWidth) {
                found[0] = style;
                return false;
            }
            currentX[0] += charWidth;
            return true;
        });
        return found[0];
    }

    public static boolean handleMouseClick(Screen screen, double mouseX, double mouseY, int button) {
        if (button != 1) return false;
        for (int i = activeClickZones.size() - 1; i >= 0; i--) {
            ClickZone zone = activeClickZones.get(i);
            if (mouseX >= zone.x1 && mouseX <= zone.x2 && mouseY >= zone.y1 && mouseY <= zone.y2) {
                zone.action.run();
                return true;
            }
        }
        if (hoveredStyle != null && hoveredStyle.getClickEvent() != null) {
            ScreenClickInvoker.invoke(screen, hoveredStyle.getClickEvent());
            return true;
        }
        return false;
    }

    private static void renderEmojiAutocompletePopup(GuiGraphicsExtractor graphics, Font font, int x, int bottomY, int mouseX, int mouseY) {
        int count = emojiSuggestions.size();
        int rowH = 13;
        int boxW = 148;
        int boxH = count * rowH + 4;
        int by = Math.max(4, bottomY - boxH);

        graphics.fill(x - 1, by - 1, x + boxW + 1, by + boxH + 1, 0xFF3A3F4B);
        graphics.fill(x, by, x + boxW, by + boxH, 0xF514161D);

        int itemY = by + 2;
        for (int i = 0; i < count; i++) {
            TwemojiManager.EmojiSuggestion item = emojiSuggestions.get(i);
            boolean hovered = mouseX >= x && mouseX <= x + boxW && mouseY >= itemY && mouseY < itemY + rowH;
            if (hovered) {
                selectedEmojiIndex = i;
                graphics.requestCursor(CursorTypes.POINTING_HAND);
            }
            boolean selected = (i == selectedEmojiIndex);
            if (selected) {
                graphics.fill(x + 1, itemY, x + boxW - 1, itemY + rowH, 0xDD2B4C7E);
            }
            Identifier tex = TwemojiManager.getOrFetchEmojiTexture(item.textureUrl());
            if (tex != null) {
                graphics.blit(GuiPipeline.TEXTURED, tex, x + 4, itemY + 2, 0.0f, 0.0f, 9, 9, 9, 9);
            }
            graphics.text(font, item.shortcode(), x + 17, itemY + 3, selected ? 0xFFFFFF55 : 0xFFE6EDF3, false);
            final String chosen = item.shortcode();
            activeClickZones.add(new ClickZone(x, itemY, x + boxW, itemY + rowH, () -> {
                if (emojiApplyHandler != null) {
                    emojiApplyHandler.accept(chosen);
                }
            }));
            itemY += rowH;
        }
    }

    private record ClickZone(int x1, int y1, int x2, int y2, Runnable action) {
    }
}