package io.github.aplini.chat2qq.onebot;

import org.bukkit.Bukkit;

import java.util.concurrent.CompletableFuture;

/**
 * OneBot API 静态封装
 */
public class OneBotAPI {

    /**
     * 发送消息到指定群
     * @param groupID 群号 (字符串)
     * @param message 消息文本
     */
    public static void sendToGroup(String groupID, String message) {
        OneBotClient client = OneBotClient.INSTANCE;
        if (client == null || !client.isConnected()) {
            Bukkit.getLogger().warning("[Chat2QQ] OneBot 客户端未连接, 无法发送消息到群 " + groupID);
            return;
        }
        CompletableFuture<String> future = client.sendGroupMessage(groupID, message);
        future.exceptionally(ex -> {
            Bukkit.getLogger().warning("[Chat2QQ] 发送消息到群 " + groupID + " 失败: " + ex.getMessage());
            return null;
        });
    }
}
