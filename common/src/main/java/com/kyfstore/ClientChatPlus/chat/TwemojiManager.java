package com.kyfstore.ClientChatPlus.chat;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class TwemojiManager {
    private static final String TWEMOJI_CDN =
            "https://cdn.jsdelivr.net/gh/jdecked/twemoji@17.0.1/assets/72x72/";
    private static final Map<String, String> SHORTCODE_TO_HEX = new LinkedHashMap<>();

    public static final Pattern EMOJI_TOKEN_PATTERN = Pattern.compile(
            "<(a?):([a-zA-Z0-9_]{1,32}):(\\d{15,22})>|:([a-zA-Z0-9_+-]{1,32}):"
    );

    public record EmojiSuggestion(String shortcode, String textureUrl) {}

    static {
        register("fire", "1f525");
        register("+1", "1f44d");
        register("thumbsup", "1f44d");
        register("-1", "1f44e");
        register("thumbsdown", "1f44e");
        register("v", "270c");
        register("skull", "1f480");
        register("sob", "1f62d");
        register("joy", "1f602");
        register("rofl", "1f923");
        register("heart", "2764");
        register("broken_heart", "1f494");
        register("sparkling_heart", "1f496");
        register("100", "1f4af");
        register("eyes", "1f440");
        register("sparkles", "2728");
        register("tada", "1f389");
        register("wave", "1f44b");
        register("pray", "1f64f");
        register("clown", "1f921");
        register("crown", "1f451");
        register("rocket", "1f680");
        register("white_check_mark", "2705");
        register("x", "274c");
        register("warning", "26a0");
        register("thinking", "1f914");
        register("sunglasses", "1f60e");
        register("scream", "1f631");
        register("flushed", "1f633");
        register("saluting_face", "1fae1");
        register("melting_face", "1fae0");
        register("moyai", "1f5ff");
        register("ok_hand", "1f44c");
        register("muscle", "1f4aa");
        register("clap", "1f44f");
        register("partying_face", "1f973");
        register("pleading_face", "1f97a");
        register("zany_face", "1f92a");
        register("innocent", "1f607");
        register("smiling_imp", "1f608");
        register("smile", "1f604");
        register("grin", "1f601");
        register("wink", "1f609");
        register("blush", "1f60a");
        register("heart_eyes", "1f60d");
        register("kissing_heart", "1f618");
        register("neutral_face", "1f610");
        register("expressionless", "1f611");
        register("unamused", "1f612");
        register("sweat_smile", "1f605");
        register("pensive", "1f614");
        register("confused", "1f615");
        register("disappointed", "1f61e");
        register("angry", "1f620");
        register("rage", "1f621");
        register("cry", "1f622");
        register("sweat", "1f613");
        register("tired_face", "1f62b");
        register("yawning_face", "1f971");
        register("sleeping", "1f634");
        register("dizzy_face", "1f635");
        register("exploding_head", "1f92f");
        register("cowboy", "1f920");
        register("nerd", "1f913");
        register("monocle", "1f9d0");
        register("face_with_raised_eyebrow", "1f928");
        register("shushing_face", "1f92b");
        register("lying_face", "1f925");
        register("grimacing", "1f62c");
        register("relieved", "1f60c");
        register("smirk", "1f60f");
        register("drooling_face", "1f924");
        register("nauseated_face", "1f922");
        register("vomiting_face", "1f92e");
        register("sneezing_face", "1f927");
        register("hot_face", "1f975");
        register("cold_face", "1f976");
        register("woozy_face", "1f974");
        register("ghost", "1f47b");
        register("alien", "1f47d");
        register("robot", "1f916");
        register("poop", "1f4a9");
        register("cat", "1f431");
        register("dog", "1f436");
        register("frog", "1f438");
        register("penguin", "1f427");
        register("dragon", "1f409");
        register("pizza", "1f355");
        register("hamburger", "1f354");
        register("fries", "1f35f");
        register("taco", "1f32e");
        register("coffee", "2615");
        register("beer", "1f37a");
        register("cake", "1f370");
        register("cookie", "1f36a");
        register("apple", "1f34e");
        register("banana", "1f34c");
        register("watermelon", "1f349");
        register("strawberry", "1f353");
        register("cherries", "1f352");
        register("peach", "1f351");
        register("eggplant", "1f346");
        register("avocado", "1f951");
        register("bread", "1f35e");
        register("cheese", "1f9c0");
        register("soccer", "26bd");
        register("basketball", "1f3c0");
        register("video_game", "1f3ae");
        register("trophy", "1f3c6");
        register("first_place", "1f947");
        register("second_place", "1f948");
        register("third_place", "1f949");
        register("guitar", "1f3b8");
        register("musical_note", "1f3b5");
        register("headphones", "1f3a7");
        register("camera", "1f4f7");
        register("computer", "1f4bb");
        register("iphone", "1f4f1");
        register("bulb", "1f4a1");
        register("moneybag", "1f4b0");
        register("gem", "1f48e");
        register("key", "1f511");
        register("lock", "1f512");
        register("unlock", "1f513");
        register("bell", "1f514");
        register("loudspeaker", "1f4e2");
        register("hourglass", "231b");
        register("alarm_clock", "23f0");
        register("stopwatch", "23f1");
        register("calendar", "1f4c5");
        register("pushpin", "1f4cc");
        register("paperclip", "1f4ce");
        register("scissors", "2702");
        register("pencil2", "270f");
        register("book", "1f4d6");
        register("books", "1f4da");
        register("envelope", "2709");
        register("package", "1f4e6");
        register("wastebasket", "1f5d1");
        register("shield", "1f6e1");
        register("crossed_swords", "2694");
        register("bow_and_arrow", "1f3f9");
        register("magic_wand", "1fa84");
        register("crystal_ball", "1f52e");
        register("boom", "1f4a5");
        register("zap", "26a1");
        register("snowflake", "2744");
        register("sunny", "2600");
        register("cloud", "2601");
        register("umbrella", "2614");
        register("rainbow", "1f308");
        register("ocean", "1f30a");
        register("earth_americas", "1f30e");
        register("star", "2b50");
        register("star2", "1f31f");
        register("dizzy", "1f4ab");
        register("crescent_moon", "1f319");
        register("red_circle", "1f534");
        register("orange_circle", "1f7e0");
        register("yellow_circle", "1f7e1");
        register("green_circle", "1f7e2");
        register("blue_circle", "1f535");
        register("purple_circle", "1f7e3");
        register("black_circle", "26ab");
        register("white_circle", "26aa");
    }

    private static void register(String shortcode, String hex) {
        SHORTCODE_TO_HEX.put(shortcode.toLowerCase(Locale.ROOT), hex.toLowerCase(Locale.ROOT));
    }

    public static String getUrlForShortcode(String shortcode) {
        if (shortcode == null) return null;
        String clean = shortcode.toLowerCase(Locale.ROOT);
        if (clean.startsWith(":") && clean.endsWith(":") && clean.length() > 2) {
            clean = clean.substring(1, clean.length() - 1);
        }
        String hex = SHORTCODE_TO_HEX.get(clean);
        return hex != null ? TWEMOJI_CDN + hex + ".png" : null;
    }

    public static String getUrlForCodepoint(int codepoint) {
        if (codepoint < 0x2000) return null;
        if (codepoint == 0xFE0F || codepoint == 0x200D) return null;
        if ((codepoint >= 0x1F300 && codepoint <= 0x1FAFF)
                || (codepoint >= 0x2600 && codepoint <= 0x27BF)
                || (codepoint >= 0x2300 && codepoint <= 0x23FF)) {
            return TWEMOJI_CDN + Integer.toHexString(codepoint).toLowerCase(Locale.ROOT) + ".png";
        }
        return null;
    }

    public static String getDiscordCustomEmojiUrl(String id, boolean animated) {
        return "https://cdn.discordapp.com/emojis/" + id
                + (animated ? ".gif" : ".png") + "?size=64";
    }

    public static ResourceLocation getOrFetchEmojiTexture(String url) {
        if (url == null || url.isEmpty()) return null;
        MediaCacheManager.CachedImage img = MediaCacheManager.get().getOrFetchImage(url);
        if (img.ready && !img.failed) {
            return img.getCurrentTextureId();
        }
        return null;
    }

    public static List<EmojiSuggestion> searchShortcodes(String prefix) {
        if (prefix == null || prefix.isEmpty()) return List.of();
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<EmojiSuggestion> startsWith = new ArrayList<>();
        List<EmojiSuggestion> contains = new ArrayList<>();
        for (Map.Entry<String, String> entry : SHORTCODE_TO_HEX.entrySet()) {
            String key = entry.getKey();
            String url = TWEMOJI_CDN + entry.getValue() + ".png";
            if (key.startsWith(lower)) {
                startsWith.add(new EmojiSuggestion(":" + key + ":", url));
            } else if (key.contains(lower)) {
                contains.add(new EmojiSuggestion(":" + key + ":", url));
            }
        }
        List<EmojiSuggestion> combined = new ArrayList<>(startsWith);
        for (EmojiSuggestion s : contains) {
            if (combined.size() >= 8) break;
            combined.add(s);
        }
        return combined.size() > 8 ? combined.subList(0, 8) : combined;
    }
}
