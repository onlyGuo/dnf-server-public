package com.aiyi.game.dnfserver.entity.task;


/**
 * 任务类型
 * @author xiatian
 */
public enum TaskType {
    custom("[custom quest]", "普通操作任务", true),
    condition("[condition under clear]", "过图任务", true),
    npc("[meet npc]", "寻人任务", true),
    seeking("[seeking]", "收集任务", false),
    pvpRank("[pvp rank]", "竞技场任务", true),
    huntEnemy("[hunt enemy]", "击杀任务", true),
    clearMap("[clear map]", "过图任务", true),
    amplifyItem("[amplify item]", "强化任务", true),
    hunt("[hunt monster]", "击杀任务", true),
    disjointItem("[disjoint item]", "分解装备任务", true),
    seekAndMeetNpc("[seek n meet npc]", "收集寻人任务", false),
    mobile("[mobile]", "手机联动任务", true),
    clearQuest("[clear quest]", "前置任务完成", true),
    useItem("[use item]", "使用道具任务", true),
    getScore("[get score]", "评分统计任务", true),
    getItem("[get item]", "获取物品任务", true),
    equippedItem("[equipped item]", "穿戴装备任务", true),
    uiClick("[ui click]", "界面操作任务", true),
    checkTime("[check time]", "在线时长任务", true),
    assaultCount("[assault count]", "突袭计数任务", true),
    sendChatting("[send chatting]", "聊天发送任务", true),
    useFortuneCoin("[use fortune coin]", "幸运硬币任务", true),
    other("[other]", "其他任务", true);


    /**
     * 任务类型
     */
    private final String type;

    /**
     * 描述
     */
    private final String desc;

    /**
     * 是否可直接完成
     */
    private final boolean catFinish;



    TaskType(String type, String desc, boolean catFinish) {
        this.type = type;
        this.desc = desc;
        this.catFinish = catFinish;
    }



    public static TaskType forType(String type){
        if (type != null) {
            for (TaskType t : TaskType.values()){
                if (t.type.equals(type)){
                    return t;
                }
            }
        }
        return other;
    }

    public String getType() {
        return type;
    }

    public String getDesc() {
        return desc;
    }

    public boolean isCatFinish() {
        return catFinish;
    }
}
