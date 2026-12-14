package io.github.aplini.chat2qq.onebot.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * OneBot 12 群消息事件 (message/group)
 */
public class OneBotGroupMessageEvent extends Event {
    private static final HandlerList handlers = new HandlerList();

    private final String botID;
    private final String groupID;
    private final String senderID;
    private final String senderName;
    private final String senderNameCard;
    private final int senderPermission;   // member=0, admin=1, owner=2
    private final String message;
    private final String groupName;
    private final boolean quoted;
    private final String quoteMessage;

    public OneBotGroupMessageEvent(
            String botID, String groupID, String senderID,
            String senderName, String senderNameCard, int senderPermission,
            String message, String groupName, boolean quoted, String quoteMessage
    ) {
        this.botID = botID;
        this.groupID = groupID;
        this.senderID = senderID;
        this.senderName = senderName;
        this.senderNameCard = senderNameCard;
        this.senderPermission = senderPermission;
        this.message = message;
        this.groupName = groupName;
        this.quoted = quoted;
        this.quoteMessage = quoteMessage;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    /** 机器人 ID (self.user_id) */
    public String getBotID() {
        return botID;
    }

    /** 群号 */
    public String getGroupID() {
        return groupID;
    }

    /** 发送者 ID (user_id) */
    public String getSenderID() {
        return senderID;
    }

    /** 发送者昵称 (qq.nickname) */
    public String getSenderName() {
        return senderName;
    }

    /** 发送者群名片 (qq.card) */
    public String getSenderNameCard() {
        return senderNameCard;
    }

    /**
     * 发送者群权限
     * @return 0=成员, 1=管理员, 2=群主
     */
    public int getSenderPermission() {
        return senderPermission;
    }

    /** 消息内容 (由消息段数组渲染, 无段数组时使用 alt_message) */
    public String getMessage() {
        return message;
    }

    /** 群名称 (来自 get_group_info, 可能为空) */
    public String getGroupName() {
        return groupName;
    }

    /** 是否为引用回复消息 (qq.quoted) */
    public boolean isQuoted() {
        return quoted;
    }

    /** 被引用的原消息内容 (qq.quote_content, 可能为空, 官方事件不提供被引用者) */
    public String getQuoteMessage() {
        return quoteMessage;
    }
}
