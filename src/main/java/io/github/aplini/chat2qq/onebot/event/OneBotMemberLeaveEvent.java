package io.github.aplini.chat2qq.onebot.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * OneBot 12 群成员离开事件 (notice/group_member_decrease)
 */
public class OneBotMemberLeaveEvent extends Event {
    private static final HandlerList handlers = new HandlerList();

    private final String botID;
    private final String groupID;
    private final String memberID;

    public OneBotMemberLeaveEvent(String botID, String groupID, String memberID) {
        this.botID = botID;
        this.groupID = groupID;
        this.memberID = memberID;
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

    /** 离开成员 ID */
    public String getMemberID() {
        return memberID;
    }
}
