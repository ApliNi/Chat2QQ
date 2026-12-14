package io.github.aplini.chat2qq.utils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.plugin.Plugin;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * QQ 表情文本渲染, 模板来自 aplini.face
 */
public final class FaceText {
    /** <faceType=4,faceId="",ext="base64"> */
    private static final Pattern FACE_TAG = Pattern.compile("<faceType=[^,>]+,faceId=\"[^\"]*\",ext=\"([^\"]+)\">");
    private static final String DEFAULT_NAMED = "[表情:{name}]";
    private static final String DEFAULT_UNKNOWN = "[表情]";

    private FaceText() {
    }

    public static String render(String name, Plugin plugin) {
        boolean named = name != null && !name.isEmpty();
        String path = named ? "aplini.face.named" : "aplini.face.unknown";
        String template = plugin.getConfig().getString(path, named ? DEFAULT_NAMED : DEFAULT_UNKNOWN);
        if (template == null || template.isEmpty()) {
            template = named ? DEFAULT_NAMED : DEFAULT_UNKNOWN;
        }
        return named ? template.replace("{name}", name) : template;
    }

    /** 将文本中的表情标签替换为模板文本, 用于引用内容 */
    public static String replaceTags(String text, Plugin plugin) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        Matcher matcher = FACE_TAG.matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String name = decodeName(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(render(name, plugin)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String decodeName(String ext) {
        try {
            byte[] bytes = Base64.getDecoder().decode(ext);
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("text") || json.get("text").isJsonNull()) {
                return "";
            }
            String text = json.get("text").getAsString().trim();
            if (text.startsWith("[") && text.endsWith("]")) {
                text = text.substring(1, text.length() - 1).trim();
            }
            return text;
        } catch (RuntimeException e) {
            return "";
        }
    }
}
