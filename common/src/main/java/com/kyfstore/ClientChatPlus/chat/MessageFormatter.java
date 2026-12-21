package com.kyfstore.ClientChatPlus.chat;

import com.kyfstore.ClientChatPlus.config.ChatConfig;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.commonmark.Extension;
import org.commonmark.ext.gfm.strikethrough.Strikethrough;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.node.*;
import org.commonmark.parser.Parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MessageFormatter {
    private static final List<Extension> EXTENSIONS = List.of(StrikethroughExtension.create());
    private static final Parser MARKDOWN_PARSER = Parser.builder().extensions(EXTENSIONS).build();
    private static final MiniMessage MINI_MESSAGE = MiniMessage.builder()
            .strict(false)
            .tags(TagResolver.standard())
            .build();
    private static final Pattern UNDERLINE_PRE_PATTERN = Pattern.compile("(?<!\\\\)__(.+?)(?<!\\\\)__");
    private static final Pattern SENDER_PREFIX_PATTERN = Pattern.compile("^(<[^>]+>\\s+|(?:\\[[^\\]]+\\]\\s*)+<[^>]+>\\s+|\\[[^\\]]+\\]\\s*[^:»>]+(?:>>|:|»)\\s+|[^:<>\\n]{1,32}(?:>>|:|»)\\s+)");
    private static final Pattern INLINE_HEADING_PATTERN = Pattern.compile("(?:^|(?<=\\s))(### |## |# |-# )");
    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s<>\"\\)\\]]+)");
    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```([a-zA-Z0-9_-]*)\\s*\\n?([\\s\\S]*?)```");
    private static final Pattern SINGLE_TICK_BLOCK_PATTERN = Pattern.compile("(?<!`)`([\\s\\S]+?)`(?!`)");
    private static final Set<String> KNOWN_LANGS = Set.of(
            "java", "python", "py", "js", "javascript", "ts", "typescript", "json", "yml", "yaml",
            "html", "css", "xml", "sql", "sh", "bash", "lua", "rust", "rs", "go", "c", "cpp", "cs", "kt", "kotlin", "toml", "md", "text"
    );

    private static final Pattern MINIMESSAGE_TAG_PATTERN = Pattern.compile("<(/?[a-zA-Z0-9_#:.-]+(?::[^<>]*)?)>");

    public static void extractMediaAndFormat(RichChatMessage msg) {
        ChatConfig cfg = ChatConfig.get();
        msg.inlineImageUrls.clear();
        msg.attachmentUrls.clear();
        if (!msg.hasMergedCodeBlocks) {
            msg.codeBlocks.clear();
        }

        if (msg.originalComponent.getContents() instanceof TranslatableContents tc) {
            if (!tc.getKey().startsWith("chat.type.")) {
                msg.formattedLines = List.of(new ChatFormattedLine(msg.originalComponent, 1.0f, false));
                return;
            }
        }

        msg.senderName = extractSenderName(msg.rawText);
        msg.isMention = cfg.highlightMentions && checkMention(msg.rawText, msg.senderName);

        java.util.LinkedHashSet<String> detectedUrls = new java.util.LinkedHashSet<>();
        Matcher m = URL_PATTERN.matcher(msg.rawText);
        while (m.find()) {
            detectedUrls.add(m.group(1));
        }
        collectClickEventUrls(msg.originalComponent, detectedUrls);

        for (String url : detectedUrls) {
            if (cfg.renderImages && MediaCacheManager.isImageUrl(url)) {
                if (cfg.inlineImages) {
                    if (!msg.inlineImageUrls.contains(url)) {
                        msg.inlineImageUrls.add(url);
                        MediaCacheManager.get().getOrFetchImage(url);
                    }
                } else {
                    MediaCacheManager.get().getOrFetchImage(url);
                }
            } else if (cfg.renderDiscordAttachments && MediaCacheManager.isFileAttachmentUrl(url)) {
                if (!msg.attachmentUrls.contains(url)) {
                    msg.attachmentUrls.add(url);
                    MediaCacheManager.get().getOrFetchAttachment(url);
                }
            } else if (cfg.renderImages || cfg.renderDiscordAttachments) {
                MediaCacheManager.get().probeUrlIfUnknown(url);
            }
        }

        List<int[]> promotedRanges = new ArrayList<>();
        if (cfg.enableMarkdown) {
            if (msg.rawText.contains("```")) {
                Matcher cbMatcher = CODE_BLOCK_PATTERN.matcher(msg.rawText);
                while (cbMatcher.find()) {
                    String lang = cbMatcher.group(1);
                    String code = cbMatcher.group(2);
                    if (code.endsWith("\n")) {
                        code = code.substring(0, code.length() - 1);
                    }
                    msg.codeBlocks.add(new ChatCodeBlock(lang, code));
                    promotedRanges.add(new int[]{cbMatcher.start(), cbMatcher.end()});
                }
            }

            if (promotedRanges.isEmpty() && msg.rawText.contains("`")) {
                String bodyAfterPrefix = msg.rawText;
                int bodyOffset = 0;
                Matcher prefixMatcher = SENDER_PREFIX_PATTERN.matcher(msg.rawText);
                if (prefixMatcher.find()) {
                    bodyOffset = prefixMatcher.end();
                    bodyAfterPrefix = msg.rawText.substring(bodyOffset);
                }
                String trimmedBody = bodyAfterPrefix.trim();
                Matcher singleMatcher = SINGLE_TICK_BLOCK_PATTERN.matcher(bodyAfterPrefix);
                while (singleMatcher.find()) {
                    String inner = singleMatcher.group(1);
                    boolean isFullBody = singleMatcher.group(0).trim().equals(trimmedBody);
                    boolean isMultiLine = inner.contains("\n");
                    if (isFullBody || isMultiLine) {
                        String lang = "";
                        String code = inner;
                        int firstNl = inner.indexOf('\n');
                        if (firstNl > 0) {
                            String firstLine = inner.substring(0, firstNl).trim().toLowerCase();
                            if (KNOWN_LANGS.contains(firstLine)) {
                                lang = firstLine;
                                code = inner.substring(firstNl + 1);
                            }
                        } else {
                            int firstSpace = inner.indexOf(' ');
                            if (firstSpace > 0) {
                                String firstWord = inner.substring(0, firstSpace).trim().toLowerCase();
                                if (KNOWN_LANGS.contains(firstWord)) {
                                    lang = firstWord;
                                    code = inner.substring(firstSpace + 1);
                                }
                            }
                        }
                        if (code.endsWith("\n")) {
                            code = code.substring(0, code.length() - 1);
                        }
                        if (lang.isEmpty()) {
                            lang = detectLanguage(code);
                        }
                        msg.codeBlocks.add(new ChatCodeBlock(lang, code.strip()));
                        promotedRanges.add(new int[]{bodyOffset + singleMatcher.start(), bodyOffset + singleMatcher.end()});
                    }
                }
            }

            if (promotedRanges.isEmpty() && detectedUrls.isEmpty()) {
                String bodyAfterPrefix = msg.rawText;
                int bodyOffset = 0;
                Matcher prefixMatcher = SENDER_PREFIX_PATTERN.matcher(msg.rawText);
                if (prefixMatcher.find()) {
                    bodyOffset = prefixMatcher.end();
                    bodyAfterPrefix = msg.rawText.substring(bodyOffset);
                }
                String unescaped = bodyAfterPrefix.replace("\\n", "\n").trim();
                String detected = detectLanguage(unescaped);
                if (!detected.equals("text") && (unescaped.contains("{") || unescaped.contains("\n") || unescaped.endsWith(";"))) {
                    msg.codeBlocks.add(new ChatCodeBlock(detected, unescaped));
                    promotedRanges.add(new int[]{bodyOffset, msg.rawText.length()});
                }
            }
        }

        if (msg.hasMergedCodeBlocks && promotedRanges.isEmpty()) {
            int tickIdx = msg.rawText.indexOf('`');
            if (tickIdx >= 0) {
                promotedRanges.add(new int[]{tickIdx, msg.rawText.length()});
            }
        }

        msg.formattedLines = parse(msg.originalComponent, promotedRanges);
    }

    private static void collectClickEventUrls(Component root, java.util.Set<String> outUrls) {
        root.visit((style, string) -> {
            ClickEvent clickEvent = style.getClickEvent();
            if (clickEvent != null && clickEvent.getAction() == ClickEvent.Action.OPEN_URL) {
                String url = clickEvent.getValue();
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    outUrls.add(url);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
    }

    static String detectLanguage(String code) {
        String trimmed = code.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return "json";
        if (trimmed.contains("class ") || trimmed.contains("interface ") || trimmed.contains("System.out.") || trimmed.contains("void "))
            return "java";
        if (trimmed.contains("def ") || (trimmed.contains("import ") && trimmed.contains(":"))) return "python";
        if (trimmed.contains("function ") || trimmed.contains("const ") || trimmed.contains("console.log")) return "js";
        return "text";
    }

    public static String extractSenderName(String rawText) {
        Matcher m = SENDER_PREFIX_PATTERN.matcher(rawText);
        if (!m.find()) return "";
        String prefix = m.group(1).trim();
        if (prefix.startsWith("<") && prefix.endsWith(">")) {
            return prefix.substring(1, prefix.length() - 1).trim();
        }
        int closeBracket = prefix.lastIndexOf(']');
        String afterBracket = closeBracket >= 0 ? prefix.substring(closeBracket + 1).trim() : prefix;
        afterBracket = afterBracket.replaceFirst("(?:>>|:|»)$", "").trim();
        int lastSpace = afterBracket.lastIndexOf(' ');
        return lastSpace >= 0 ? afterBracket.substring(lastSpace + 1).trim() : afterBracket;
    }

    private static boolean checkMention(String rawText, String sender) {
        String selfName = "";
        if (Minecraft.getInstance().getUser() != null) {
            selfName = Minecraft.getInstance().getUser().getName();
        }
        String body = rawText;
        Matcher prefixMatcher = SENDER_PREFIX_PATTERN.matcher(rawText);
        if (prefixMatcher.find()) {
            body = rawText.substring(prefixMatcher.end());
        }
        String lowerBody = body.toLowerCase();
        if (lowerBody.contains("@everyone") || lowerBody.contains("@here")) {
            return true;
        }
        if (!selfName.isEmpty()) {
            Pattern p = Pattern.compile("(?i)(?:^|[^a-z0-9_])@" + Pattern.quote(selfName) + "(?:$|[^a-z0-9_])");
            return p.matcher(body).find();
        }
        return false;
    }

    public static List<ChatFormattedLine> parse(Component rawComponent) {
        return parse(rawComponent, List.of());
    }

    private static List<ChatFormattedLine> parse(Component rawComponent, List<int[]> skipRanges) {
        ChatConfig cfg = ChatConfig.get();
        List<ChatFormattedLine> result = new ArrayList<>();

        if (rawComponent.getContents() instanceof TranslatableContents tc) {
            if (!tc.getKey().startsWith("chat.type.")) {
                result.add(new ChatFormattedLine(rawComponent, 1.0f, false));
                return result;
            }
        }

        Component componentWithoutCodeBlocks = !skipRanges.isEmpty() ? stripRangesFromComponent(rawComponent, skipRanges) : rawComponent;
        List<StyledLine> physicalLines = splitComponentByNewlines(componentWithoutCodeBlocks);

        for (StyledLine line : physicalLines) {
            String plain = line.getPlainText();
            if (plain.isBlank() && physicalLines.size() > 1) {
                continue;
            }

            int contentStart = 0;
            Matcher prefixMatcher = SENDER_PREFIX_PATTERN.matcher(plain);
            if (prefixMatcher.find()) {
                contentStart = prefixMatcher.end();
            }

            String bodyPlain = plain.substring(contentStart);
            boolean isBullet = false;
            boolean isQuote = false;
            int stripPrefix = 0;

            if (cfg.enableMarkdown) {
                if (bodyPlain.startsWith("- ")) {
                    isBullet = true;
                    stripPrefix = 2;
                } else if (bodyPlain.startsWith("> ")) {
                    isQuote = true;
                    stripPrefix = 2;
                } else if (bodyPlain.equals(">")) {
                    isQuote = true;
                    stripPrefix = 1;
                }
            }

            List<ChatFormattedLine.ScaledSpan> spans = new ArrayList<>();

            if (contentStart > 0) {
                MutableComponent prefixComp = Component.empty();
                StyledLine prefixLine = line.slice(0, contentStart);
                for (StyledRun run : prefixLine.runs) {
                    prefixComp.append(Component.literal(run.text).withStyle(run.style));
                }
                spans.add(new ChatFormattedLine.ScaledSpan(prefixComp, 1.0f));
            }

            int bodyStartIdx = contentStart + stripPrefix;
            String remainingBody = plain.substring(bodyStartIdx);
            if (cfg.enableMarkdown) {
                Matcher headingMatcher = INLINE_HEADING_PATTERN.matcher(remainingBody);
                if (headingMatcher.find()) {
                    int markerStart = headingMatcher.start();
                    int markerEnd = headingMatcher.end();
                    String marker = headingMatcher.group(1);
                    if (markerStart > 0) {
                        StyledLine normalBefore = line.slice(bodyStartIdx, bodyStartIdx + markerStart);
                        spans.add(new ChatFormattedLine.ScaledSpan(formatStyledLine(normalBefore, isQuote, cfg), 1.0f));
                    }
                    float headingScale = switch (marker) {
                        case "### " -> 1.15f;
                        case "## " -> 1.3f;
                        case "# " -> 1.5f;
                        case "-# " -> 0.75f;
                        default -> 1.0f;
                    };
                    boolean isMuted = marker.equals("-# ") || isQuote;
                    int headingContentStart = bodyStartIdx + markerEnd;
                    String afterHeadingText = plain.substring(headingContentStart);
                    int resetIdx = afterHeadingText.indexOf("\\r");
                    int resetLen = 2;
                    if (resetIdx < 0) {
                        resetIdx = afterHeadingText.indexOf('\r');
                        resetLen = 1;
                    }
                    if (resetIdx >= 0) {
                        int headingEnd = headingContentStart + resetIdx;
                        if (headingEnd > headingContentStart && plain.charAt(headingEnd - 1) == ' ') {
                            headingEnd--;
                        }
                        StyledLine headingPart = line.slice(headingContentStart, headingEnd);
                        spans.add(new ChatFormattedLine.ScaledSpan(formatStyledLine(headingPart, isMuted, cfg), headingScale));

                        int afterResetStart = headingContentStart + resetIdx + resetLen;
                        if (afterResetStart < plain.length() && plain.charAt(afterResetStart) == ' ') {
                            afterResetStart++;
                        }
                        if (afterResetStart < plain.length()) {
                            StyledLine resetPart = line.slice(afterResetStart, plain.length());
                            spans.add(new ChatFormattedLine.ScaledSpan(formatStyledLine(resetPart, isQuote, cfg), 1.0f));
                        }
                    } else {
                        StyledLine headingPart = line.slice(headingContentStart, plain.length());
                        spans.add(new ChatFormattedLine.ScaledSpan(formatStyledLine(headingPart, isMuted, cfg), headingScale));
                    }
                } else {
                    StyledLine bodyLine = line.slice(bodyStartIdx, plain.length());
                    spans.add(new ChatFormattedLine.ScaledSpan(formatStyledLine(bodyLine, isQuote, cfg), 1.0f));
                }
            } else {
                StyledLine bodyLine = line.slice(bodyStartIdx, plain.length());
                spans.add(new ChatFormattedLine.ScaledSpan(formatStyledLine(bodyLine, isQuote, cfg), 1.0f));
            }
            List<ChatFormattedLine.ScaledSpan> finalSpans = cfg.renderTwemojis ? expandEmojisInSpans(spans, contentStart > 0) : spans;
            boolean hasAnyText = false;
            for (ChatFormattedLine.ScaledSpan s : finalSpans) {
                if (s.emojiUrl() != null || !s.content().getString().isEmpty()) {
                    hasAnyText = true;
                    break;
                }
            }
            if (hasAnyText || result.isEmpty()) {
                result.add(new ChatFormattedLine(finalSpans, isBullet, isQuote, contentStart > 0));
            }
        }
        if (result.isEmpty()) {
            result.add(new ChatFormattedLine(Component.empty(), 1.0f, false));
        }
        return result;
    }

    private static List<ChatFormattedLine.ScaledSpan> expandEmojisInSpans(List<ChatFormattedLine.ScaledSpan> spans, boolean hasPrefix) {
        List<ChatFormattedLine.ScaledSpan> out = new ArrayList<>();
        for (int i = 0; i < spans.size(); i++) {
            ChatFormattedLine.ScaledSpan span = spans.get(i);
            if (span.emojiUrl() != null || (i == 0 && hasPrefix)) {
                out.add(span);
                continue;
            }
            List<StyledLine> splitLines = splitComponentByNewlines(span.content());
            if (splitLines.isEmpty()) {
                out.add(span);
                continue;
            }
            StyledLine sl = splitLines.getFirst();
            MutableComponent textAccum = Component.empty();
            for (StyledRun run : sl.runs) {
                String txt = run.text;
                int pos = 0;
                Matcher m = TwemojiManager.EMOJI_TOKEN_PATTERN.matcher(txt);
                while (m.find()) {
                    if (m.start() > pos) {
                        appendUnicodeAndText(out, textAccum, txt.substring(pos, m.start()), run.style, span.scale());
                    }
                    String customId = m.group(3);
                    String shortcode = m.group(4);
                    String emojiUrl = null;
                    String tooltip = m.group(0);
                    if (customId != null) {
                        boolean animated = "a".equals(m.group(1));
                        emojiUrl = TwemojiManager.getDiscordCustomEmojiUrl(customId, animated);
                        tooltip = ":" + m.group(2) + ":";
                    } else if (shortcode != null) {
                        emojiUrl = TwemojiManager.getUrlForShortcode(shortcode);
                        tooltip = ":" + shortcode + ":";
                    }
                    if (emojiUrl != null) {
                        if (!textAccum.getString().isEmpty()) {
                            out.add(new ChatFormattedLine.ScaledSpan(textAccum, span.scale()));
                            textAccum = Component.empty();
                        }
                        MediaCacheManager.get().getOrFetchImage(emojiUrl);
                        out.add(new ChatFormattedLine.ScaledSpan(Component.empty(), span.scale(), emojiUrl, tooltip));
                    } else {
                        textAccum.append(Component.literal(m.group(0)).withStyle(run.style));
                    }
                    pos = m.end();
                }
                if (pos < txt.length()) {
                    appendUnicodeAndText(out, textAccum, txt.substring(pos), run.style, span.scale());
                }
            }
            if (!textAccum.getString().isEmpty()) {
                out.add(new ChatFormattedLine.ScaledSpan(textAccum, span.scale()));
            }
        }
        return out;
    }

    private static void appendUnicodeAndText(List<ChatFormattedLine.ScaledSpan> out, MutableComponent textAccum, String segment, Style style, float scale) {
        int i = 0;
        int textStart = 0;
        while (i < segment.length()) {
            int cp = segment.codePointAt(i);
            int charCount = Character.charCount(cp);
            String uniUrl = TwemojiManager.getUrlForCodepoint(cp);
            if (uniUrl != null) {
                if (i > textStart) {
                    textAccum.append(Component.literal(segment.substring(textStart, i)).withStyle(style));
                }
                if (!textAccum.getString().isEmpty()) {
                    out.add(new ChatFormattedLine.ScaledSpan(textAccum.copy(), scale));
                    textAccum.getSiblings().clear();
                }
                MediaCacheManager.get().getOrFetchImage(uniUrl);
                out.add(new ChatFormattedLine.ScaledSpan(Component.empty(), scale, uniUrl, segment.substring(i, i + charCount)));
                i += charCount;
                if (i < segment.length() && segment.codePointAt(i) == 0xFE0F) {
                    i++;
                }
                textStart = i;
            } else {
                i += charCount;
            }
        }
        if (textStart < segment.length()) {
            textAccum.append(Component.literal(segment.substring(textStart)).withStyle(style));
        }
    }

    private static Component formatStyledLine(StyledLine slice, boolean isSubtext, ChatConfig cfg) {
        MutableComponent formatted = Component.empty();
        for (StyledRun run : slice.runs) {
            Style baseStyle = run.style;
            if (isSubtext && baseStyle.getColor() == null) {
                baseStyle = baseStyle.withColor(ChatFormatting.GRAY);
            }
            formatted.append(formatSegment(run.text, baseStyle, cfg));
        }
        return formatted;
    }

    private static Component stripRangesFromComponent(Component root, List<int[]> skipRanges) {
        MutableComponent rebuilt = Component.empty();
        List<StyledLine> lines = splitComponentByNewlines(root);
        List<StyledRun> allRuns = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                allRuns.add(new StyledRun("\n", Style.EMPTY));
            }
            allRuns.addAll(lines.get(i).runs);
        }
        int pos = 0;
        for (StyledRun run : allRuns) {
            int rStart = pos;
            int rEnd = pos + run.text.length();
            pos = rEnd;
            int cursor = rStart;
            for (int[] range : skipRanges) {
                if (range[1] <= cursor) continue;
                if (range[0] >= rEnd) break;
                if (range[0] > cursor) {
                    rebuilt.append(Component.literal(run.text.substring(cursor - rStart, range[0] - rStart)).withStyle(run.style));
                }
                cursor = Math.min(rEnd, range[1]);
            }
            if (cursor < rEnd) {
                rebuilt.append(Component.literal(run.text.substring(cursor - rStart, rEnd - rStart)).withStyle(run.style));
            }
        }
        return rebuilt;
    }

    private static Component formatSegment(String text, Style baseStyle, ChatConfig cfg) {
        if (text.isEmpty()) return Component.empty();
        boolean hasMiniMessage = cfg.enableMiniMessage && text.contains("<") && text.contains(">");
        if (cfg.enableMarkdown && hasMiniMessage) {
            List<String> savedTags = new ArrayList<>();
            Matcher tagMatcher = MINIMESSAGE_TAG_PATTERN.matcher(text);
            StringBuilder masked = new StringBuilder();
            while (tagMatcher.find()) {
                int idx = savedTags.size();
                savedTags.add(tagMatcher.group(0));
                tagMatcher.appendReplacement(masked, "\uE010" + idx + "\uE011");
            }
            tagMatcher.appendTail(masked);
            Component md = parseMarkdownText(masked.toString(), baseStyle);
            return applyMiniMessageToComponent(md, savedTags, baseStyle);
        }
        if (cfg.enableMarkdown) {
            return parseMarkdownText(text, baseStyle);
        }
        if (hasMiniMessage) {
            try {
                net.kyori.adventure.text.Component advComp = MINI_MESSAGE.deserialize(convertLegacyCodesForMiniMessage(text));
                return convertAdventureToMinecraft(advComp, baseStyle);
            } catch (Throwable ignored) {
            }
        }
        MutableComponent out = Component.empty();
        appendAutoLinkedText(out, text, baseStyle);
        return out;
    }

    private static Component applyMiniMessageToComponent(Component mdRoot, List<String> savedTags, Style baseStyle) {
        List<StyledLine> lines = splitComponentByNewlines(mdRoot);
        if (lines.isEmpty()) return mdRoot;
        StringBuilder mmBuilder = new StringBuilder();
        for (StyledRun run : lines.getFirst().runs) {
            String chunk = run.text;
            for (int i = 0; i < savedTags.size(); i++) {
                chunk = chunk.replace("\uE010" + i + "\uE011", savedTags.get(i));
            }
            chunk = convertLegacyCodesForMiniMessage(chunk);
            boolean isInlineCode = "clientchatplus:inline_code".equals(run.style.getInsertion());
            if (isInlineCode) {
                mmBuilder.append("<insert:'clientchatplus:inline_code'>").append(chunk).append("</insert>");
                continue;
            }
            if (run.style.isBold()) mmBuilder.append("<b>");
            if (run.style.isItalic()) mmBuilder.append("<i>");
            if (run.style.isUnderlined()) mmBuilder.append("<u>");
            if (run.style.isStrikethrough()) mmBuilder.append("<st>");
            mmBuilder.append(chunk);
            if (run.style.isStrikethrough()) mmBuilder.append("</st>");
            if (run.style.isUnderlined()) mmBuilder.append("</u>");
            if (run.style.isItalic()) mmBuilder.append("</i>");
            if (run.style.isBold()) mmBuilder.append("</b>");
        }
        try {
            net.kyori.adventure.text.Component advComp = MINI_MESSAGE.deserialize(mmBuilder.toString());
            return convertAdventureToMinecraft(advComp, baseStyle);
        } catch (Throwable ignored) {
            MutableComponent fallback = Component.empty();
            for (StyledRun run : lines.getFirst().runs) {
                String chunk = run.text;
                for (int i = 0; i < savedTags.size(); i++) {
                    chunk = chunk.replace("\uE010" + i + "\uE011", savedTags.get(i));
                }
                fallback.append(Component.literal(chunk).withStyle(run.style));
            }
            return fallback;
        }
    }

    private static String convertLegacyCodesForMiniMessage(String input) {
        if (input.indexOf('§') < 0) return input;
        StringBuilder out = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '§' && i + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(i + 1));
                String tag = switch (code) {
                    case '0' -> "<black>";
                    case '1' -> "<dark_blue>";
                    case '2' -> "<dark_green>";
                    case '3' -> "<dark_aqua>";
                    case '4' -> "<dark_red>";
                    case '5' -> "<dark_purple>";
                    case '6' -> "<gold>";
                    case '7' -> "<gray>";
                    case '8' -> "<dark_gray>";
                    case '9' -> "<blue>";
                    case 'a' -> "<green>";
                    case 'b' -> "<aqua>";
                    case 'c' -> "<red>";
                    case 'd' -> "<light_purple>";
                    case 'e' -> "<yellow>";
                    case 'f' -> "<white>";
                    case 'k' -> "<obf>";
                    case 'l' -> "<b>";
                    case 'm' -> "<st>";
                    case 'n' -> "<u>";
                    case 'o' -> "<i>";
                    case 'r' -> "<reset>";
                    default -> null;
                };
                if (tag != null) {
                    out.append(tag);
                    i++;
                    continue;
                }
            }
            if (c != '§') {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static Component convertAdventureToMinecraft(net.kyori.adventure.text.Component adv, Style parentStyle) {
        Style currentStyle = parentStyle;
        TextColor color = adv.color();
        if (color != null) {
            currentStyle = currentStyle.withColor(color.value());
        }
        if (adv.insertion() != null) {
            currentStyle = currentStyle.withInsertion(adv.insertion());
        }
        if (adv.hasDecoration(TextDecoration.BOLD)) currentStyle = currentStyle.withBold(true);
        if (adv.hasDecoration(TextDecoration.ITALIC)) currentStyle = currentStyle.withItalic(true);
        if (adv.hasDecoration(TextDecoration.UNDERLINED)) currentStyle = currentStyle.withUnderlined(true);
        if (adv.hasDecoration(TextDecoration.STRIKETHROUGH)) currentStyle = currentStyle.withStrikethrough(true);
        if (adv.hasDecoration(TextDecoration.OBFUSCATED)) currentStyle = currentStyle.withObfuscated(true);
        MutableComponent out = Component.empty();
        if (adv instanceof net.kyori.adventure.text.TextComponent textComp) {
            String content = textComp.content();
            if (!content.isEmpty()) {
                appendAutoLinkedText(out, content, currentStyle);
            }
        }
        for (net.kyori.adventure.text.Component child : adv.children()) {
            out.append(convertAdventureToMinecraft(child, currentStyle));
        }
        return out;
    }

    private static Component parseMarkdownText(String text, Style baseStyle) {
        int leadSpaces = 0;
        while (leadSpaces < text.length() && text.charAt(leadSpaces) == ' ') {
            leadSpaces++;
        }
        if (leadSpaces == text.length()) {
            return Component.literal(text).withStyle(baseStyle);
        }
        int trailSpaces = 0;
        while (trailSpaces < text.length() - leadSpaces && text.charAt(text.length() - 1 - trailSpaces) == ' ') {
            trailSpaces++;
        }
        String coreText = text.substring(leadSpaces, text.length() - trailSpaces);
        String preprocessed = UNDERLINE_PRE_PATTERN.matcher(coreText).replaceAll("\uE000$1\uE001");
        preprocessed = preprocessed.replace("<", "\\<");
        Node document = MARKDOWN_PARSER.parse(preprocessed);
        MutableComponent result = Component.empty();
        if (leadSpaces > 0) {
            result.append(Component.literal(" ".repeat(leadSpaces)).withStyle(baseStyle));
        }
        ChatConfig cfg = ChatConfig.get();
        document.accept(new AbstractVisitor() {
            Style current = baseStyle;

            @Override
            public void visit(Text textNode) {
                appendWithUnderlineTokens(result, textNode.getLiteral(), current);
            }

            @Override
            public void visit(StrongEmphasis strong) {
                Style prev = current;
                current = current.withBold(true);
                visitChildren(strong);
                current = prev;
            }

            @Override
            public void visit(Emphasis emphasis) {
                Style prev = current;
                current = current.withItalic(true);
                visitChildren(emphasis);
                current = prev;
            }

            @Override
            public void visit(Image image) {
                String url = image.getDestination();
                if (!cfg.renderImages || cfg.inlineImages) {
                    return;
                }
                Style linkStyle = current.withColor(0x58A6FF).withUnderlined(true);
                try {
                    linkStyle = linkStyle
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(url)));
                } catch (Exception ignored) {
                }
                result.append(Component.literal("image").withStyle(linkStyle));
            }

            @Override
            public void visit(Link link) {
                String url = link.getDestination();
                if (MediaCacheManager.isImageUrl(url)) {
                    if (!cfg.renderImages || cfg.inlineImages) {
                        return;
                    }
                    Style linkStyle = current.withColor(0x58A6FF).withUnderlined(true);
                    try {
                        linkStyle = linkStyle
                                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(url)));

                    } catch (Exception ignored) {
                    }
                    result.append(Component.literal("image").withStyle(linkStyle));
                    return;
                }
                if (cfg.renderDiscordAttachments && MediaCacheManager.isFileAttachmentUrl(url)) {
                    return;
                }
                Style prev = current;
                Style linkStyle = current
                        .withColor(0x58A6FF)
                        .withUnderlined(true);
                try {
                    linkStyle = linkStyle
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(url)));

                } catch (Exception ignored) {
                }
                current = linkStyle;
                visitChildren(link);
                current = prev;
            }

            @Override
            public void visit(Code code) {
                Style codeStyle = current.withColor(0xE6EDF3).withInsertion("clientchatplus:inline_code");
                result.append(Component.literal(" " + code.getLiteral() + " ").withStyle(codeStyle));
            }

            @Override
            public void visit(CustomNode customNode) {
                if (customNode instanceof Strikethrough) {
                    Style prev = current;
                    current = current.withStrikethrough(true);
                    visitChildren(customNode);
                    current = prev;
                } else {
                    visitChildren(customNode);
                }
            }

            @Override
            public void visit(SoftLineBreak softLineBreak) {
                result.append(Component.literal(" ").withStyle(current));
            }
        });

        if (trailSpaces > 0) {
            result.append(Component.literal(" ".repeat(trailSpaces)).withStyle(baseStyle));
        }
        return result;
    }

    private static void appendWithUnderlineTokens(MutableComponent target, String text, Style style) {
        int idx = 0;
        while (idx < text.length()) {
            int start = text.indexOf('\uE000', idx);
            if (start == -1) {
                appendAutoLinkedText(target, text.substring(idx), style);
                break;
            }
            if (start > idx) {
                appendAutoLinkedText(target, text.substring(idx, start), style);
            }
            int end = text.indexOf('\uE001', start + 1);
            if (end == -1) {
                appendAutoLinkedText(target, text.substring(start + 1), style);
                break;
            }
            String underlinedText = text.substring(start + 1, end);
            appendAutoLinkedText(target, underlinedText, style.withUnderlined(true));
            idx = end + 1;
        }
    }

    private static void appendAutoLinkedText(MutableComponent target, String text, Style style) {
        if (text.isEmpty()) return;
        ChatConfig cfg = ChatConfig.get();
        Matcher matcher = URL_PATTERN.matcher(text);
        int lastEnd = 0;
        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                target.append(Component.literal(text.substring(lastEnd, matcher.start())).withStyle(style));
            }
            String url = matcher.group(1);
            if (MediaCacheManager.isImageUrl(url)) {
                if (!cfg.renderImages || cfg.inlineImages) {
                    lastEnd = matcher.end();
                    continue;
                }
                Style linkStyle = style.withColor(0x58A6FF).withUnderlined(true);
                try {
                    linkStyle = linkStyle
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(url)));

                } catch (Exception ignored) {
                }
                target.append(Component.literal("image").withStyle(linkStyle));
                lastEnd = matcher.end();
                continue;
            }
            if (cfg.renderDiscordAttachments && MediaCacheManager.isFileAttachmentUrl(url)) {
                lastEnd = matcher.end();
                continue;
            }
            Style linkStyle = style.withColor(0x58A6FF).withUnderlined(true);
            try {
                linkStyle = linkStyle
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(url)));

            } catch (Exception ignored) {
            }
            target.append(Component.literal(url).withStyle(linkStyle));
            lastEnd = matcher.end();
        }
        if (lastEnd < text.length()) {
            target.append(Component.literal(text.substring(lastEnd)).withStyle(style));
        }
    }

    private static List<StyledLine> splitComponentByNewlines(Component root) {
        List<StyledLine> lines = new ArrayList<>();
        StyledLine[] current = new StyledLine[]{new StyledLine()};
        Style[] carryLegacyStyle = new Style[]{null};
        root.visit((style, string) -> {
            Style effectiveStyle = carryLegacyStyle[0] != null && style.getColor() == null
                    ? carryLegacyStyle[0].applyTo(style)
                    : style;
            if (style.getColor() != null) {
                carryLegacyStyle[0] = null;
            }
            String[] parts = string.split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    lines.add(current[0]);
                    current[0] = new StyledLine();
                }
                if (!parts[i].isEmpty()) {
                    if (parts[i].indexOf('§') >= 0 || carryLegacyStyle[0] != null) {
                        carryLegacyStyle[0] = appendLegacyFormattedRuns(current[0].runs, parts[i], effectiveStyle, style);
                    } else {
                        current[0].runs.add(new StyledRun(parts[i], effectiveStyle));
                    }
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        lines.add(current[0]);
        return lines;
    }

    private static Style appendLegacyFormattedRuns(List<StyledRun> runs, String text, Style activeStyle, Style resetStyle) {
        if (text.indexOf('§') < 0) {
            runs.add(new StyledRun(text, activeStyle));
            return activeStyle;
        }
        Style current = activeStyle;
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char next = Character.toLowerCase(text.charAt(i + 1));
                if (next == 'x' && i + 13 < text.length()) {
                    StringBuilder hex = new StringBuilder(6);
                    boolean validHex = true;
                    for (int h = 0; h < 6; h++) {
                        if (text.charAt(i + 2 + h * 2) != '§') {
                            validHex = false;
                            break;
                        }
                        char hc = text.charAt(i + 3 + h * 2);
                        if (Character.digit(hc, 16) < 0) {
                            validHex = false;
                            break;
                        }
                        hex.append(hc);
                    }
                    if (validHex) {
                        if (!buf.isEmpty()) {
                            runs.add(new StyledRun(buf.toString(), current));
                            buf.setLength(0);
                        }
                        int rgb = Integer.parseInt(hex.toString(), 16);
                        current = current.withColor(rgb).withBold(false).withItalic(false).withUnderlined(false).withStrikethrough(false).withObfuscated(false);
                        i += 13;
                        continue;
                    }
                }
                ChatFormatting fmt = ChatFormatting.getByCode(next);
                if (fmt != null) {
                    if (!buf.isEmpty()) {
                        runs.add(new StyledRun(buf.toString(), current));
                        buf.setLength(0);
                    }
                    if (fmt == ChatFormatting.RESET) {
                        current = resetStyle;
                    } else if (fmt.ordinal() <= ChatFormatting.WHITE.ordinal()) {
                        current = current.withColor(fmt).withBold(false).withItalic(false).withUnderlined(false).withStrikethrough(false).withObfuscated(false);
                    } else {
                        current = current.applyLegacyFormat(fmt);
                    }
                    i++;
                    continue;
                }
            }
            buf.append(c);
        }
        if (!buf.isEmpty()) {
            runs.add(new StyledRun(buf.toString(), current));
        }
        return current;
    }

    private record StyledRun(String text, Style style) {
    }

    private static class StyledLine {
        final List<StyledRun> runs = new ArrayList<>();

        String getPlainText() {
            StringBuilder sb = new StringBuilder();
            for (StyledRun r : runs) sb.append(r.text);
            return sb.toString();
        }

        StyledLine slice(int start, int end) {
            StyledLine out = new StyledLine();
            int pos = 0;
            for (StyledRun run : runs) {
                int runStart = pos;
                int runEnd = pos + run.text.length();
                pos = runEnd;
                int sliceStart = Math.max(start, runStart);
                int sliceEnd = Math.min(end, runEnd);
                if (sliceStart < sliceEnd) {
                    out.runs.add(new StyledRun(run.text.substring(sliceStart - runStart, sliceEnd - runStart), run.style));
                }
            }
            return out;
        }
    }
}