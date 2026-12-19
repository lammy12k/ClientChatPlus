package com.kyfstore.ClientChatPlus.chat;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public class ChatFormattedLine {
    public final List<ScaledSpan> spans;
    public final boolean isBullet;
    public final boolean isQuote;
    public final boolean hasSenderPrefix;
    public final List<VisualRow> visualRows = new ArrayList<>();

    public ChatFormattedLine(Component content, float scale, boolean isBullet) {
        this(content, scale, isBullet, false, false);
    }

    public ChatFormattedLine(Component content, float scale, boolean isBullet, boolean isQuote) {
        this(content, scale, isBullet, isQuote, false);
    }

    public ChatFormattedLine(Component content, float scale, boolean isBullet, boolean isQuote, boolean hasSenderPrefix) {
        this.spans = List.of(new ScaledSpan(content, scale));
        this.isBullet = isBullet;
        this.isQuote = isQuote;
        this.hasSenderPrefix = hasSenderPrefix;
    }

    public ChatFormattedLine(List<ScaledSpan> spans, boolean isBullet) {
        this(spans, isBullet, false, false);
    }

    public ChatFormattedLine(List<ScaledSpan> spans, boolean isBullet, boolean isQuote) {
        this(spans, isBullet, isQuote, false);
    }

    public ChatFormattedLine(List<ScaledSpan> spans, boolean isBullet, boolean isQuote, boolean hasSenderPrefix) {
        this.spans = spans;
        this.isBullet = isBullet;
        this.isQuote = isQuote;
        this.hasSenderPrefix = hasSenderPrefix;
    }

    public int wrapAndMeasure(Font font, int maxChatWidth, int lineSpacing) {
        this.visualRows.clear();
        int indent = ((isBullet || isQuote) && !hasSenderPrefix) ? 10 : 0;
        int maxRowWidth = Math.max(20, maxChatWidth - indent);

        float wrapStartX = 0.0f;
        if ((isBullet || isQuote) && hasSenderPrefix && !spans.isEmpty()) {
            wrapStartX = font.width(spans.getFirst().content()) * spans.getFirst().scale() + (isBullet ? 8.0f : 7.0f);
            if (wrapStartX > maxRowWidth * 0.65f) {
                wrapStartX = 10.0f;
            }
        }

        VisualRow currentRow = new VisualRow();
        float cursorX = 0.0f;

        for (int sIdx = 0; sIdx < spans.size(); sIdx++) {
            ScaledSpan span = spans.get(sIdx);
            if (sIdx == 1 && (isBullet || isQuote) && hasSenderPrefix) {
                cursorX += (isBullet ? 8.0f : 7.0f);
            }
            if (span.emojiUrl != null) {
                float emojiSize = font.lineHeight * span.scale;
                if (cursorX + emojiSize > maxRowWidth && !currentRow.pieces.isEmpty()) {
                    this.visualRows.add(currentRow);
                    currentRow = new VisualRow();
                    cursorX = wrapStartX;
                }
                currentRow.addEmojiPiece(span.emojiUrl, span.emojiTooltip, cursorX, span.scale, font.lineHeight, lineSpacing);
                cursorX += emojiSize + 1.0f;
                continue;
            }
            if (span.content.getString().isEmpty()) continue;

            float remainingWidth = maxRowWidth - cursorX;
            if (remainingWidth < 16.0f && !currentRow.pieces.isEmpty()) {
                this.visualRows.add(currentRow);
                currentRow = new VisualRow();
                cursorX = wrapStartX;
                remainingWidth = maxRowWidth - cursorX;
            }

            int availFirstLine = Math.max(12, Mth.floor(remainingWidth / span.scale));
            List<FormattedCharSequence> firstSplit = font.split(span.content, availFirstLine);

            if (firstSplit.isEmpty()) continue;

            FormattedCharSequence firstSeq = firstSplit.getFirst();
            float firstWidth = font.width(firstSeq) * span.scale;

            if (firstWidth > remainingWidth + 1.0f && !currentRow.pieces.isEmpty()) {
                this.visualRows.add(currentRow);
                currentRow = new VisualRow();
                cursorX = wrapStartX;
                int fullAvail = Math.max(20, Mth.floor((maxRowWidth - wrapStartX) / span.scale));
                List<FormattedCharSequence> fullSplit = font.split(span.content, fullAvail);
                for (int i = 0; i < fullSplit.size(); i++) {
                    FormattedCharSequence seq = fullSplit.get(i);
                    float w = font.width(seq) * span.scale;
                    currentRow.addPiece(seq, cursorX, span.scale, font.lineHeight, lineSpacing);
                    cursorX += w;
                    if (i < fullSplit.size() - 1) {
                        this.visualRows.add(currentRow);
                        currentRow = new VisualRow();
                        cursorX = wrapStartX;
                    }
                }
                continue;
            }

            currentRow.addPiece(firstSeq, cursorX, span.scale, font.lineHeight, lineSpacing);
            cursorX += firstWidth;
            if (firstSplit.size() == 1) {
                continue;
            }

            this.visualRows.add(currentRow);
            currentRow = new VisualRow();
            cursorX = wrapStartX;

            int consumedChars = countCharSequenceCodePoints(firstSeq);
            Component remainder = sliceComponentFromCodePoint(span.content, consumedChars);
            if (!remainder.getString().isEmpty()) {
                int fullAvail = Math.max(20, Mth.floor((maxRowWidth - wrapStartX) / span.scale));
                List<FormattedCharSequence> remSplit = font.split(remainder, fullAvail);
                for (int i = 0; i < remSplit.size(); i++) {
                    FormattedCharSequence seq = remSplit.get(i);
                    float w = font.width(seq) * span.scale;
                    currentRow.addPiece(seq, cursorX, span.scale, font.lineHeight, lineSpacing);
                    cursorX += w;
                    if (i < remSplit.size() - 1) {
                        this.visualRows.add(currentRow);
                        currentRow = new VisualRow();
                        cursorX = wrapStartX;
                    }
                }
            }
        }

        if (!currentRow.pieces.isEmpty()) {
            this.visualRows.add(currentRow);
        }

        int totalHeight = 0;
        for (VisualRow row : this.visualRows) {
            totalHeight += row.height;
        }
        return totalHeight;
    }

    private static int countCharSequenceCodePoints(FormattedCharSequence seq) {
        final int[] count = {0};
        seq.accept((index, style, codePoint) -> {
            count[0]++;
            return true;
        });
        return count[0];
    }

    private static Component sliceComponentFromCodePoint(Component root, int skipCodePoints) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        final int[] remaining = {skipCodePoints};
        final boolean[] skipLeadingSpace = {true};
        root.visitWithoutResult((style, text) -> {
            int i = 0;
            while (i < text.length() && remaining[0] > 0) {
                int cp = text.codePointAt(i);
                i += Character.charCount(cp);
                remaining[0]--;
            }
            if (i < text.length()) {
                String rest = text.substring(i);
                if (skipLeadingSpace[0] && rest.startsWith(" ")) {
                    rest = rest.substring(1);
                }
                if (!rest.isEmpty()) {
                    skipLeadingSpace[0] = false;
                    out.append(Component.literal(rest).withStyle(style));
                }
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    public record ScaledSpan(Component content, float scale, String emojiUrl, String emojiTooltip) {
        public ScaledSpan(Component content, float scale) {
            this(content, scale, null, null);
        }
    }

    public record PositionedPiece(FormattedCharSequence seq, float offsetX, float scale, String emojiUrl, String emojiTooltip) {
        public PositionedPiece(FormattedCharSequence seq, float offsetX, float scale) {
            this(seq, offsetX, scale, null, null);
        }
    }

    public static class VisualRow {
        public final List<PositionedPiece> pieces = new ArrayList<>();
        public int height = 0;

        public void addPiece(FormattedCharSequence seq, float offsetX, float scale, int fontLineHeight, int lineSpacing) {
            pieces.add(new PositionedPiece(seq, offsetX, scale));
            int pieceHeight = Mth.ceil((fontLineHeight + lineSpacing) * scale);
            if (pieceHeight > this.height) {
                this.height = pieceHeight;
            }
        }

        public void addEmojiPiece(String emojiUrl, String emojiTooltip, float offsetX, float scale, int fontLineHeight, int lineSpacing) {
            pieces.add(new PositionedPiece(null, offsetX, scale, emojiUrl, emojiTooltip));
            int pieceHeight = Mth.ceil((fontLineHeight + lineSpacing) * scale);
            if (pieceHeight > this.height) {
                this.height = pieceHeight;
            }
        }
    }
}
