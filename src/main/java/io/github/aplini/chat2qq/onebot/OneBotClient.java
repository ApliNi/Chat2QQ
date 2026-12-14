package io.github.aplini.chat2qq.onebot;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.aplini.chat2qq.Chat2QQ;
import io.github.aplini.chat2qq.onebot.event.OneBotGroupMessageEvent;
import io.github.aplini.chat2qq.onebot.event.OneBotMemberJoinEvent;
import io.github.aplini.chat2qq.onebot.event.OneBotMemberLeaveEvent;
import io.github.aplini.chat2qq.utils.FaceText;
import org.bukkit.Bukkit;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OneBot 12 正向 WebSocket 客户端
 */
public class OneBotClient extends WebSocketClient {

    public static volatile OneBotClient INSTANCE;
    private static volatile boolean reconnectEnabled = true;

    private final Gson gson = new Gson();
    private final ConcurrentHashMap<String, CompletableFuture<JsonObject>> pendingRequests = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> groupNameCache = new ConcurrentHashMap<>();

    private Chat2QQ plugin;
    private String token;
    private int retrySeconds;
    private volatile boolean shouldReconnect = true;

    private OneBotClient(Chat2QQ plugin, URI uri, String token, int retrySeconds) {
        super(uri, createHeaders(token));
        this.plugin = plugin;
        this.token = token;
        this.retrySeconds = Math.max(1, retrySeconds);
        this.shouldReconnect = true;
    }

    private static Map<String, String> createHeaders(String token) {
        Map<String, String> headers = new HashMap<>();
        if (token != null && !token.isEmpty()) {
            headers.put("Authorization", "Bearer " + token);
        }
        return headers;
    }

    /**
     * 创建客户端并连接 OneBot 12 实现端
     * @param plugin       插件实例
     * @param host         WebSocket 地址，如 ws://127.0.0.1:3003
     * @param token        Authorization token (可为空)
     * @param retrySeconds 断线重连等待秒数
     */
    public static void start(Chat2QQ plugin, String host, String token, int retrySeconds) {
        reconnectEnabled = true;

        URI uri;
        try {
            uri = new URI(host);
        } catch (URISyntaxException e) {
            plugin.getLogger().severe("[Chat2QQ] OneBot WebSocket 地址格式错误: " + host);
            return;
        }

        plugin.getLogger().info("[Chat2QQ] OneBot 客户端正在连接 " + host + " ...");
        connectNewClient(plugin, uri, token, retrySeconds);
    }

    private static void connectNewClient(Chat2QQ plugin, URI uri, String token, int retrySeconds) {
        if (!reconnectEnabled || !plugin.isEnabled()) {
            return;
        }
        OneBotClient client = new OneBotClient(plugin, uri, token, retrySeconds);
        INSTANCE = client;
        client.connect();
    }

    @Override
    public void onOpen(ServerHandshake handshake) {
        plugin.getLogger().info("[Chat2QQ] OneBot 客户端已连接 (" + getURI() + ")");
        preloadGroupNames();
        querySelfInfo();
    }

    @Override
    public void onMessage(String message) {
        JsonObject json;
        try {
            json = gson.fromJson(message, JsonObject.class);
        } catch (Exception e) {
            plugin.getLogger().warning("[Chat2QQ] OneBot 消息解析失败: " + e.getMessage());
            return;
        }
        if (json == null) return;

        // ---- 1) 动作响应 (带 echo) ----
        if (json.has("echo") && !json.get("echo").isJsonNull()) {
            handleActionResponse(json);
            return;
        }

        // ---- 2) 事件推送 ----
        switch (getString(json, "type", "")) {
            case "message":
                handleMessage(json);
                break;
            case "notice":
                handleNotice(json);
                break;
            case "meta":
                handleMetaEvent(json);
                break;
            default:
                // 忽略 request 等未知类型
        }
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        // 旧实例也要补全在途请求, 避免 reload 时悬挂
        for (CompletableFuture<JsonObject> future : pendingRequests.values()) {
            future.completeExceptionally(new java.io.IOException("OneBot 连接已关闭"));
        }
        pendingRequests.clear();

        // 失效旧实例的回调不再重连
        if (this != INSTANCE) return;

        plugin.getLogger().warning("[Chat2QQ] OneBot 连接已关闭 (code=" + code + ", reason=" + reason + ", remote=" + remote + ")");

        // 自动重连（未调用 closeClient() 时）。连接失败时 remote 可能为 false，也需要重试。
        if (reconnectEnabled && shouldReconnect) {
            plugin.getLogger().info("[Chat2QQ] " + retrySeconds + " 秒后尝试重连...");
            URI reconnectUri = getURI();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                try {
                    connectNewClient(plugin, reconnectUri, token, retrySeconds);
                } catch (Exception e) {
                    plugin.getLogger().severe("[Chat2QQ] 重连失败: " + e.getMessage());
                }
            }, retrySeconds * 20L);
        }
    }

    @Override
    public void onError(Exception ex) {
        if (this != INSTANCE) return;
        plugin.getLogger().warning("[Chat2QQ] OneBot WebSocket 错误: " + ex.getMessage());
    }

    /**
     * 主动关闭连接（禁止重连）
     */
    public void closeClient() {
        reconnectEnabled = false;
        shouldReconnect = false;
        if (isOpen()) {
            close(1000, "Plugin disable");
        }
    }

    /**
     * 检查是否已连接
     */
    public boolean isConnected() {
        return isOpen();
    }

    // ==================== 动作调用 ====================

    /**
     * 发送群消息 (send_message)
     * @param groupId 群号或 group_openid
     * @param message 文本消息
     * @return CompletableFuture，完成时为服务器返回的完整 JSON
     */
    public CompletableFuture<String> sendGroupMessage(String groupId, String message) {
        JsonObject params = new JsonObject();
        params.addProperty("detail_type", "group");
        params.addProperty("group_id", groupId);

        JsonArray messageArray = new JsonArray();
        JsonObject textSegment = new JsonObject();
        textSegment.addProperty("type", "text");
        JsonObject textData = new JsonObject();
        textData.addProperty("text", message);
        textSegment.add("data", textData);
        messageArray.add(textSegment);
        params.add("message", messageArray);

        return sendAction("send_message", params).thenApply(JsonObject::toString);
    }

    private CompletableFuture<JsonObject> sendAction(String action, JsonObject params) {
        CompletableFuture<JsonObject> future = new CompletableFuture<>();

        if (this != INSTANCE || !isOpen()) {
            plugin.getLogger().warning("[Chat2QQ] OneBot 客户端未连接，无法调用 " + action);
            future.completeExceptionally(new IllegalStateException("OneBot 客户端未连接"));
            return future;
        }

        String echo = UUID.randomUUID().toString();
        JsonObject request = new JsonObject();
        request.addProperty("action", action);
        request.add("params", params != null ? params : new JsonObject());
        request.addProperty("echo", echo);

        pendingRequests.put(echo, future);
        send(request.toString());

        return future;
    }

    /** 解析动作响应: status/retcode/data/message/echo */
    private void handleActionResponse(JsonObject json) {
        String echo = getString(json, "echo", "");
        CompletableFuture<JsonObject> future = pendingRequests.remove(echo);
        if (future == null) {
            return;
        }

        int retcode = json.has("retcode") && !json.get("retcode").isJsonNull() ? json.get("retcode").getAsInt() : 0;
        if (retcode == 0 && !"failed".equals(getString(json, "status", ""))) {
            future.complete(json);
            return;
        }

        String reason = getString(json, "message", "");
        future.completeExceptionally(new RuntimeException(
                "OneBot 动作失败 (" + retcode + "): " + (reason.isEmpty() ? "未知错误" : reason)));
    }

    private void preloadGroupNames() {
        sendAction("get_group_list", new JsonObject()).thenAccept(response -> {
            JsonArray data = getDataArray(response);
            if (data == null) {
                return;
            }
            for (JsonElement element : data) {
                if (!element.isJsonObject()) {
                    continue;
                }
                cacheGroupName(element.getAsJsonObject());
            }
            plugin.getLogger().info("[Chat2QQ] OneBot 群名称缓存完成, 已缓存 " + groupNameCache.size() + " 个群");
        }).exceptionally(ex -> {
            plugin.getLogger().warning("[Chat2QQ] OneBot 获取群列表失败: " + ex.getMessage());
            return null;
        });
    }

    private void querySelfInfo() {
        sendAction("get_self_info", new JsonObject()).thenAccept(response -> {
            JsonObject data = getDataObject(response);
            if (data == null) {
                return;
            }
            plugin.getLogger().info("[Chat2QQ] 已连接机器人 " + getString(data, "user_name", "?")
                    + " (" + getString(data, "user_id", "?") + ")");
        }).exceptionally(ex -> {
            plugin.getLogger().warning("[Chat2QQ] OneBot 获取自身信息失败: " + ex.getMessage());
            return null;
        });
    }

    /** 群名: 事件扩展字段优先, 其次缓存, 最后 get_group_info */
    private CompletableFuture<String> resolveGroupName(String groupId, String eventGroupName) {
        if (eventGroupName != null && !eventGroupName.isEmpty()) {
            groupNameCache.put(groupId, eventGroupName);
            return CompletableFuture.completedFuture(eventGroupName);
        }
        return getGroupName(groupId);
    }

    private CompletableFuture<String> getGroupName(String groupId) {
        String cached = groupNameCache.get(groupId);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }

        JsonObject params = new JsonObject();
        params.addProperty("group_id", groupId);
        return sendAction("get_group_info", params).thenApply(response -> {
            JsonObject data = getDataObject(response);
            if (data == null) {
                throw new IllegalStateException("get_group_info 响应缺少 data");
            }
            String groupName = cacheGroupName(data);
            if (groupName == null || groupName.isEmpty()) {
                throw new IllegalStateException("get_group_info 响应缺少 group_name");
            }
            return groupName;
        });
    }

    // ==================== 事件分发 ====================

    /** message/group */
    private void handleMessage(JsonObject json) {
        if (!"group".equals(getString(json, "detail_type", ""))) {
            return; // 只处理群消息
        }

        String botID = getString(json.getAsJsonObject("self"), "user_id", "");
        String groupID = getString(json, "group_id", "");
        String userID = getString(json, "user_id", "");

        String nickname = getString(json, "qq.nickname", "");
        String card = getString(json, "qq.card", "");
        int permission = toPermission(getString(json, "qq.role", "member"));
        boolean quoted = "true".equalsIgnoreCase(getString(json, "qq.quoted", ""));
        String quoteMessage = FaceText.replaceTags(getString(json, "qq.quote_content", ""), plugin);

        String message = json.has("message") && json.get("message").isJsonArray()
                ? messageSegmentsToText(json.getAsJsonArray("message"))
                : getString(json, "alt_message", "");

        resolveGroupName(groupID, getString(json, "qq.group_name", "")).exceptionally(ex -> {
            plugin.getLogger().warning("[Chat2QQ] 获取群 " + groupID + " 名称失败, 已使用空群名继续处理该群消息: " + ex.getMessage());
            return "";
        }).thenAccept(groupName -> callEvent(new OneBotGroupMessageEvent(
                botID, groupID, userID,
                nickname, card, permission,
                message, groupName, quoted, quoteMessage
        )));
    }

    /** notice/* */
    private void handleNotice(JsonObject json) {
        String detailType = getString(json, "detail_type", "");
        String botID = getString(json.getAsJsonObject("self"), "user_id", "");
        String groupID = getString(json, "group_id", "");
        String userID = getString(json, "user_id", "");

        switch (detailType) {
            case "group_member_increase":
                callEvent(new OneBotMemberJoinEvent(botID, groupID, userID));
                break;
            case "group_member_decrease":
                callEvent(new OneBotMemberLeaveEvent(botID, groupID, userID));
                break;
            default:
                // 忽略其他 notice
        }
    }

    /** meta/connect 打印实现信息, 其余元事件忽略 */
    private void handleMetaEvent(JsonObject json) {
        if (!"connect".equals(getString(json, "detail_type", ""))) {
            return;
        }
        JsonObject version = json.getAsJsonObject("version");
        plugin.getLogger().info("[Chat2QQ] OneBot 实现: " + getString(version, "impl", "?")
                + " " + getString(version, "version", "?")
                + " (协议 " + getString(version, "onebot_version", "?") + ")");
    }

    /** 在 Bukkit 主线程调用事件 */
    private void callEvent(org.bukkit.event.Event event) {
        if (plugin == null || !plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getPluginManager().callEvent(event));
    }

    // ==================== 工具方法 ====================

    /** 将 OneBot 12 消息段数组渲染为纯文本 */
    private String messageSegmentsToText(JsonArray segments) {
        StringBuilder sb = new StringBuilder();
        for (JsonElement element : segments) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject segment = element.getAsJsonObject();
            String type = getString(segment, "type", "");
            JsonObject data = segment.getAsJsonObject("data");

            switch (type) {
                case "text":
                    sb.append(getString(data, "text", ""));
                    break;
                case "mention": {
                    String name = getString(data, "name", "");
                    sb.append("@").append(name.isEmpty() ? "成员" : name);
                    break;
                }
                case "image":
                    sb.append("[图片]");
                    break;
                case "face":
                    sb.append(FaceText.render(getString(data, "name", ""), plugin));
                    break;
                default:
                    sb.append("[").append(type).append("]");
                    break;
            }
        }
        return sb.toString();
    }

    /** qq.role -> permission: member=0, admin=1, owner=2 */
    private static int toPermission(String role) {
        if ("owner".equals(role)) return 2;
        if ("admin".equals(role)) return 1;
        return 0;
    }

    private String cacheGroupName(JsonObject groupInfo) {
        if (groupInfo == null) {
            return null;
        }
        String groupId = getString(groupInfo, "group_id", "");
        String groupName = getString(groupInfo, "group_name", null);
        if (groupId.isEmpty() || groupName == null) {
            return null;
        }
        groupNameCache.put(groupId, groupName);
        return groupName;
    }

    private static JsonObject getDataObject(JsonObject response) {
        if (response == null || !response.has("data") || response.get("data").isJsonNull() || !response.get("data").isJsonObject()) {
            return null;
        }
        return response.getAsJsonObject("data");
    }

    private static JsonArray getDataArray(JsonObject response) {
        if (response == null || !response.has("data") || response.get("data").isJsonNull() || !response.get("data").isJsonArray()) {
            return null;
        }
        return response.getAsJsonArray("data");
    }

    private static String getString(JsonObject json, String key, String defaultValue) {
        if (json == null || !json.has(key) || json.get(key).isJsonNull()) {
            return defaultValue;
        }
        JsonElement element = json.get(key);
        return element.isJsonPrimitive() ? element.getAsString() : defaultValue;
    }
}
