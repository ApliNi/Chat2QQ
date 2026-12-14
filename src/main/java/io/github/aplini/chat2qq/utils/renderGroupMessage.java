package io.github.aplini.chat2qq.utils;

import io.github.aplini.chat2qq.onebot.event.OneBotGroupMessageEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.plugin.Plugin;

import static io.github.aplini.chat2qq.utils.Util.cleanupName;
import static io.github.aplini.chat2qq.utils.Util.pretreatment;

public class renderGroupMessage {

    // 渲染 message
    public static String _renderMessage(Plugin plugin, String message) {
        // 预处理模块
        message = pretreatment(plugin, "aplini.pretreatment", message);

        // 预设的格式调整功能. 是否删除 %message% 消息 中的格式化字符
        if(plugin.getConfig().getBoolean("aplini.other-format-presets.render-message_format-code",false)){
            message = message.replaceAll("§[a-z0-9]", "");
        }

        // 预设的格式调整功能. 删除 %message% 前后的空格和换行
        if(plugin.getConfig().getBoolean("aplini.other-format-presets.message-trim",true)){
            message = message.trim();
        }

        return message;
    }



    // 回复消息
    // 官方事件提供被引用内容, 不提供被引用者
    public static String getReplyVar(Plugin plugin, OneBotGroupMessageEvent e) {
        if(e.isQuoted()){
            return plugin.getConfig().getString("aplini.reply-message.var", "[引用] ");
        }
        return "";
    }


    // 可读的消息
    public static String [] renderMessage1(Plugin plugin, OneBotGroupMessageEvent e) {

        String [] message = new String [4];
        message[0] = ""; // 消息类型
        message[1] = e.getMessage(); // 源消息
        message[2] = ""; // 经过格式化后, 内容可见的消息
        message[3] = ""; // 可能不包含可见消息的显示消息, 用于控制台以及配合JSON消息

        // no = 不发送

        // 群聊天前缀 (聊天需要带有指定前缀才能发送到服务器)
        if(plugin.getConfig().getBoolean("general.requite-special-word-prefix.enabled",false)){
            boolean allowPrefix = false;
            // - "#"
            for(String prefix : plugin.getConfig().getStringList("general.requite-special-word-prefix.prefix")){
                if(message[1].startsWith(prefix)){
                    allowPrefix = true;
                    // 移除消息中的前缀
                    message[1] = message[1].substring(prefix.length());
                    break;
                }
            }
            if(! allowPrefix){
                message[0] = "no";
                return message;
            }
        }

        // 优先使用群名片, 官方事件保证字段存在
        String name = e.getSenderNameCard();
        if(name.isEmpty()){
            name = e.getSenderName();
        }
        // 预设的格式调整功能. 是否删除 %nick% 群名片 中的格式化字符
        if(plugin.getConfig().getBoolean("aplini.other-format-presets.render-nick_format-code",true)){
            name = name.replaceAll("§[a-z0-9]", "");
        }


        // 经过格式化后, 内容可见的消息
        message[2] = message[1];


        // 预处理
        message[2] = _renderMessage(plugin, message[2]);
        if(message[2].isEmpty()){
            message[0] = "no";
            return message;
        }


        // 可能不包含可见消息的显示消息
        message[3] = message[2];


        // 预设的格式调整功能. 更好的多行消息
        if(plugin.getConfig().getBoolean("aplini.other-format-presets.multiline-message.enabled",true) && message[3].contains("\n")){
            String _l0 = plugin.getConfig().getString("aplini.other-format-presets.multiline-message.line-0", "line-0");
            String _l1 = plugin.getConfig().getString("aplini.other-format-presets.multiline-message.line-prefix", "line-prefix");
            message[3] = _l0 + "\n" + _l1 + message[3].replace("\n", "\n" + _l1);
        }

        // 预设的格式调整功能. 聊天消息过长时转换为悬浮文本
        if(message[2].length() > plugin.getConfig().getInt("aplini.other-format-presets.long-message.condition-length", 210) ||
                message[2].contains("\n") &&
                        message[2].length() - message[2].replace("\n","").length() >
                                plugin.getConfig().getInt("aplini.other-format-presets.long-message.condition-line_num", 6)){
            message[0] = "lm";
            message[3] = plugin.getConfig().getString("aplini.other-format-presets.long-message.message");

            // 删除消息中多余的换行, 用于解决 "预设的格式调整功能. 更好的多行消息" 造成的消息开头多一个空行
            message[2] = message[2].trim();
        }


        // 消息模板路径
        String message2_config_path = plugin.getConfig().getString("general.special."+ e.getGroupID(),
                plugin.getConfig().getString("general.in-game-chat-format", "message"));

        String message3 = message[3];
        message[3] = message2_config_path
                .replace("%groupname%",e.getGroupName())
                .replace("%nick%",name)
                .replace("%regex_nick%", cleanupName(plugin, name)) // aplini.cleanup-name
                .replace("%_reply_%", getReplyVar(plugin, e))
                .replace("%message%", message3);

        return message;
    }

    // JSON消息
    public static Component renderMessage2(Plugin plugin, String [] message, OneBotGroupMessageEvent e) {

        // 转换为JSON文本
        Component formatText = LegacyComponentSerializer.legacySection().deserialize(message[3]);

        // 预设的格式调整功能. 聊天消息过长时转换为悬浮文本
        if(message[0].equals("lm")){
            // 设置悬浮文本
            formatText = formatText.hoverEvent(HoverEvent.showText(
                    LegacyComponentSerializer.legacySection().deserialize(message[2])
            ));
        }

        // 引用回复的悬浮内容
        if(e.isQuoted() && e.getQuoteMessage() != null && !e.getQuoteMessage().isEmpty()){
            String replyMessage = plugin.getConfig().getString("aplini.reply-message.message", "§7%message%")
                    .replace("%_/n_%", "\n")
                    .replace("%message%", _renderMessage(plugin, e.getQuoteMessage()))
                    .replace("%main_message%", message[2]);
            formatText = formatText.hoverEvent(HoverEvent.showText(
                    LegacyComponentSerializer.legacySection().deserialize(replyMessage)
            ));
        }

        return formatText;
    }
}
