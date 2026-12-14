package io.github.aplini.chat2qq.utils;

import io.github.aplini.chat2qq.onebot.OneBotAPI;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Util {
    // 发送消息到群
    public static void sendToGroup(String groupID, String message) {
        OneBotAPI.sendToGroup(groupID, message);
    }


    // 从群名片匹配出MC标准名称
    public static String cleanupName(Plugin plugin, String name) {
        if(plugin.getConfig().getBoolean("aplini.cleanup-name.enabled",false)){
            Matcher matcher = Pattern.compile(plugin.getConfig().getString("aplini.cleanup-name.regex", "([a-zA-Z0-9_]{3,16})")).matcher(name);
            if(matcher.find()){
                return matcher.group(1);
            } else {
                return plugin.getConfig().getString("aplini.cleanup-name.not-captured", "%nick%")
                        .replace("%nick%", name);
            }
        }
        return "[Chat2QQ.未启用此功能: aplini.cleanup-name.enabled]";
    }


    // 判断是否为配置中的群
    public static boolean isGroupInConfig(Plugin plugin, String funcConfigString, String groupID){
        if(plugin.getConfig().getBoolean(funcConfigString +".use-general-group-ids", true)){
            return plugin.getConfig().getStringList("general.group-ids").contains(groupID);
        }else{
            return plugin.getConfig().getStringList(funcConfigString + ".group-ids").contains(groupID);
        }
    }

    // PAPI
    public static String PAPIString(String inp){
//        return PlaceholderAPI.setPlaceholders(new _OfflinePlayer(), inp);
        return PlaceholderAPI.setPlaceholders(null, inp);
    }

    // 预处理模块 :: 消息替换
    public static String pretreatment(Plugin plugin, String configPath, String message){
        if(plugin.getConfig().getBoolean(configPath +".enabled",false)){
            for(Map<?, ?> config : plugin.getConfig().getMapList(configPath +".list")){
                // 前缀匹配
                if(config.get("prefix") != null && message.startsWith(config.get("prefix").toString())){
                    if(config.get("send") != null){
                        return "";
                    }
                    else if(config.get("to_all") != null){
                        message = config.get("to_all").toString();
                    }
                    else if(config.get("to_replace") != null){
                        message = message.replace(config.get("prefix").toString(), config.get("to_replace").toString());
                    }
                }

                // 包含
                else if(config.get("contain") != null && message.contains(config.get("contain").toString())){
                    if(config.get("send") != null){
                        return "";
                    }
                    else if(config.get("to_replace") != null){
                        message = message.replace(config.get("contain").toString(), config.get("to_replace").toString());
                    }
                    else if(config.get("to_all") != null){
                        message = config.get("to_all").toString();
                    }
                }

                // 相等
                else if(config.get("equal") != null && Objects.equals(message, config.get("equal"))){
                    if(config.get("send") != null){
                        return "";
                    }
                    else if(config.get("to_all") != null){
                        message = config.get("to_all").toString();
                    }
                }

                // 正则匹配
                else if(config.get("regular") != null && Pattern.compile(config.get("regular").toString()).matcher(message).find()){
                    if(config.get("send") != null){
                        return "";
                    }
                    else if(config.get("to_regular") != null){
                        message = message.replaceAll(config.get("regular").toString(), config.get("to_regular").toString());
                    }
                    else if(config.get("to_all") != null){
                        message = config.get("to_all").toString();
                    }
                }

                // 匹配任何
                else if(config.get("any") != null){

                }
            }
        }

        return message;
    }
}
