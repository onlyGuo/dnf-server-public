export type PvfScope =
  | 'all'
  | 'equipment'
  | 'weapon'
  | 'title'
  | 'armor'
  | 'accessory'
  | 'avatar'
  | 'creature'
  | 'stackable'
  | 'waste'
  | 'enchant'
  | 'package'
  | 'recipe';

export type PvfTagGroup =
  | 'basic'
  | 'icon'
  | 'anim'
  | 'combat'
  | 'element'
  | 'status'
  | 'consumable'
  | 'avatar'
  | 'package'
  | 'advanced';

export interface PvfParamSpec {
  label: string;
  type: 2 | 4 | 7; // 2=int, 4=float, 7=string
  defaultVal: any;
  options?: { label: string; value: any }[];
}

export interface PvfTagMeta {
  tag: string;
  zhName: string;
  desc: string;
  group: PvfTagGroup;
  scopes: PvfScope[];
  hasCloser?: boolean;
  params: PvfParamSpec[];
}

export const GROUP_LABELS: Record<PvfTagGroup, string> = {
  basic: '基础信息',
  icon: '图标外观',
  anim: '动画脚本',
  combat: '攻防属性',
  element: '属性强/抗',
  status: '异常抗性',
  consumable: '消耗品/增益',
  avatar: '时装/宠物',
  package: '礼包/自选/附魔',
  advanced: '套装/技能/条件',
};

export const RARITY_OPTIONS = [
  { label: '0 - 普通 (白)', value: 0 },
  { label: '1 - 高级 (蓝)', value: 1 },
  { label: '2 - 稀有 (紫)', value: 2 },
  { label: '3 - 神器 (粉)', value: 3 },
  { label: '4 - 史诗 (橙)', value: 4 },
  { label: '5 - 勇者 (暗橙)', value: 5 },
  { label: '6 - 传说 (红)', value: 6 },
];

export const ATTACH_TYPE_OPTIONS = [
  { label: '自由交易 [free]', value: '[free]' },
  { label: '不可交易 [trade]', value: '[trade]' },
  { label: '封装交易 [sealing]', value: '[sealing]' },
  { label: '交易后绑定 [trade delete]', value: '[trade delete]' },
  { label: '账号绑定 [account]', value: '[account]' },
  { label: '交易次数限制 [trade limit]', value: '[trade limit]' },
];

export const USABLE_JOB_OPTIONS = [
  { label: '全职业 [all]', value: '[all]' },
  { label: '鬼剑士 [swordman]', value: '[swordman]' },
  { label: '格斗家(女) [fighter]', value: '[fighter]' },
  { label: '格斗家(男) [at fighter]', value: '[at fighter]' },
  { label: '神枪手(男) [gunner]', value: '[gunner]' },
  { label: '神枪手(女) [at gunner]', value: '[at gunner]' },
  { label: '魔法师(女) [mage]', value: '[mage]' },
  { label: '魔法师(男) [at mage]', value: '[at mage]' },
  { label: '圣职者 [priest]', value: '[priest]' },
  { label: '暗夜使者 [thief]', value: '[thief]' },
  { label: '黑暗武士 [demonic swordman]', value: '[demonic swordman]' },
  { label: '缔造者 [creator mage]', value: '[creator mage]' },
];

export const EQUIPMENT_TYPE_OPTIONS = [
  { label: '武器 [weapon]', value: '[weapon]', slot: 19 },
  { label: '称号 [title name]', value: '[title name]', slot: 11 },
  { label: '上衣 [coat]', value: '[coat]', slot: 14 },
  { label: '下装 [pants]', value: '[pants]', slot: 15 },
  { label: '护肩 [shoulder]', value: '[shoulder]', slot: 13 },
  { label: '腰带 [waist]', value: '[waist]', slot: 16 },
  { label: '鞋子 [shoes]', value: '[shoes]', slot: 17 },
  { label: '项链 [amulet]', value: '[amulet]', slot: 20 },
  { label: '手镯 [wrist]', value: '[wrist]', slot: 21 },
  { label: '戒指 [ring]', value: '[ring]', slot: 22 },
  { label: '辅助装备 [support]', value: '[support]', slot: 23 },
  { label: '魔法石 [magic stone]', value: '[magic stone]', slot: 24 },
  { label: '宠物 [creature]', value: '[creature]', slot: 25 },
  { label: '时装-帽子 [hat avatar]', value: '[hat avatar]', slot: 1 },
  { label: '时装-头发 [hair avatar]', value: '[hair avatar]', slot: 2 },
  { label: '时装-脸部 [face avatar]', value: '[face avatar]', slot: 3 },
  { label: '时装-胸部 [breast avatar]', value: '[breast avatar]', slot: 4 },
  { label: '时装-上衣 [coat avatar]', value: '[coat avatar]', slot: 5 },
  { label: '时装-皮肤 [skin avatar]', value: '[skin avatar]', slot: 6 },
  { label: '时装-腰部 [waist avatar]', value: '[waist avatar]', slot: 7 },
  { label: '时装-下装 [pants avatar]', value: '[pants avatar]', slot: 8 },
  { label: '时装-鞋 [shoes avatar]', value: '[shoes avatar]', slot: 9 },
];

export const STACKABLE_TYPE_OPTIONS = [
  { label: '消耗品 [waste]', value: '[waste]', slot: 0 },
  { label: '无限消耗品 [unlimited waste]', value: '[unlimited waste]', slot: 0 },
  { label: '城镇与地下城无限道具 [unlimited town and dungeon]', value: '[unlimited town and dungeon]', slot: 0 },
  { label: '副职业城镇药剂 [expert town potion]', value: '[expert town potion]', slot: 0 },
  { label: '全局效果道具 [global effect]', value: '[global effect]', slot: 0 },
  { label: '材料 [material]', value: '[material]', slot: 1 },
  { label: '副职业材料 [material expert job]', value: '[material expert job]', slot: 1 },
  { label: '设计图 [recipe]', value: '[recipe]', slot: 2 },
  { label: '任务道具 [quest]', value: '[quest]', slot: 3 },
  { label: '投掷品 [throw]', value: '[throw]', slot: 4 },
  { label: '附魔宝珠/卡片 [enchant waste]', value: '[enchant waste]', slot: 5 },
  { label: '徽章 [avatar emblem]', value: '[avatar emblem]', slot: 5 },
  { label: '宠物饲料 [creature feed]', value: '[creature feed]', slot: 6 },
  { label: '饲料 [feed]', value: '[feed]', slot: 6 },
  { label: '宠物蛋 [creature]', value: '[creature]', slot: 6 },
  { label: '商城礼包 [cera package]', value: '[cera package]', slot: 7 },
  { label: '可用礼包 [usable cera package]', value: '[usable cera package]', slot: 7 },
  { label: '自选礼盒 [booster selection]', value: '[booster selection]', slot: 7 },
  { label: '礼盒/袖珍罐 [booster]', value: '[booster]', slot: 7 },
  { label: '随机礼盒 [booster random]', value: '[booster random]', slot: 7 },
  { label: '商城礼盒 [cera booster]', value: '[cera booster]', slot: 7 },
  { label: '传承罐 [legacy]', value: '[legacy]', slot: 7 },
  { label: '多级可升级传承 [multi upgradable legacy]', value: '[multi upgradable legacy]', slot: 7 },
  { label: '多级传承加成 [multi upgradable legacy bonus cera]', value: '[multi upgradable legacy bonus cera]', slot: 7 },
  { label: '契约 [contract]', value: '[contract]', slot: 8 },
  { label: '染色剂 [dye]', value: '[dye]', slot: 9 },
  { label: '变装道具 [disguise]', value: '[disguise]', slot: 0 },
  { label: '随机变装 [disguise random]', value: '[disguise random]', slot: 0 },
  { label: '其他道具 [etc]', value: '[etc]', slot: 1 },
  { label: '无限其他道具 [unlimited etc]', value: '[unlimited etc]', slot: 1 },
];

export const MOVE_WAV_OPTIONS = [
  { label: '药水音效 POTION_TOUCH', value: 'POTION_TOUCH' },
  { label: '药瓶音效 BOTTLE_TOUCH', value: 'BOTTLE_TOUCH' },
  { label: '烧瓶音效 FLASK_TOUCH', value: 'FLASK_TOUCH' },
  { label: '布甲音效 CLOTH_TOUCH', value: 'CLOTH_TOUCH' },
  { label: '金属/铁器音效 IRON_TOUCH', value: 'IRON_TOUCH' },
  { label: '金属/重甲音效 IRON_ARMOR_TOUCH', value: 'IRON_ARMOR_TOUCH' },
  { label: '太刀音效 KATANA_TOUCH', value: 'KATANA_TOUCH' },
  { label: '手枪音效 GUN_TOUCH', value: 'GUN_TOUCH' },
  { label: '法杖音效 STAFF_TOUCH', value: 'STAFF_TOUCH' },
  { label: '魔杖音效 ROD_TOUCH', value: 'ROD_TOUCH' },
  { label: '十字架音效 CROSS_TOUCH', value: 'CROSS_TOUCH' },
  { label: '称号音效 NAME_TOUCH', value: 'NAME_TOUCH' },
  { label: '项链音效 NECKLACE_TOUCH', value: 'NECKLACE_TOUCH' },
  { label: '手镯音效 BRACELET_TOUCH', value: 'BRACELET_TOUCH' },
  { label: '戒指音效 RING_TOUCH', value: 'RING_TOUCH' },
  { label: '宝石音效 JEWEL_TOUCH', value: 'JEWEL_TOUCH' },
  { label: '卷轴音效 PAPER_TOUCH', value: 'PAPER_TOUCH' },
  { label: '书籍音效 BOOK_TOUCH', value: 'BOOK_TOUCH' },
  { label: '食物音效 FOOD_TOUCH', value: 'FOOD_TOUCH' },
  { label: '骨头音效 BONE_TOUCH', value: 'BONE_TOUCH' },
  { label: '碎片/杂物音效 SCRAP_TOUCH', value: 'SCRAP_TOUCH' },
  { label: '木箱/躯干音效 TRUNK_TOUCH', value: 'TRUNK_TOUCH' },
  { label: '金币掉落音效 UI_MONEY_DROP', value: 'UI_MONEY_DROP' },
];

export const USE_WAV_OPTIONS = [
  { label: '能力提升 ABILITY_UP_ITEM', value: 'ABILITY_UP_ITEM' },
  { label: 'SP 提升 SP_UP_ITEM', value: 'SP_UP_ITEM' },
  { label: '经验提升 EXPERIENCE_UP_ITEM', value: 'EXPERIENCE_UP_ITEM' },
];

export const ACTIVE_STATUS_OPTIONS = [
  { label: '自身所有异常 all', value: 'all' },
  { label: '任意随机异常 any', value: 'any' },
  { label: '中毒 poison', value: 'poison' },
  { label: '出血 bleeding', value: 'bleeding' },
  { label: '灼伤 burn', value: 'burn' },
  { label: '眩晕 stun', value: 'stun' },
  { label: '睡眠 sleep', value: 'sleep' },
  { label: '失明 blind', value: 'blind' },
  { label: '冰冻 freeze', value: 'freeze' },
  { label: '感电 lightning', value: 'lightning' },
  { label: '诅咒 curse', value: 'curse' },
  { label: '石化 stone', value: 'stone' },
  { label: '混乱 confuse', value: 'confuse' },
];

export const STAT_CHANGE_KEY_OPTIONS = [
  { label: '力量 (physical attack)', value: 'physical attack' },
  { label: '智力 (magical attack)', value: 'magical attack' },
  { label: '体力 (physical defense)', value: 'physical defense' },
  { label: '精神 (magical defense)', value: 'magical defense' },
  { label: '物理攻击力 (equipment physical attack)', value: 'equipment physical attack' },
  { label: '物理攻击力加成% (physical attack bonus)', value: 'physical attack bonus' },
  { label: '魔法攻击力 (equipment magical attack)', value: 'equipment magical attack' },
  { label: '独立攻击力 (separate attack)', value: 'separate attack' },
  { label: '物理防御力 (physical equipment defense)', value: 'physical equipment defense' },
  { label: '装备物理防御 (equipment physical defense)', value: 'equipment physical defense' },
  { label: '装备魔法防御 (equipment magical defense)', value: 'equipment magical defense' },
  { label: 'HP 上限 (HP MAX)', value: 'HP MAX' },
  { label: 'MP 上限 (MP MAX)', value: 'MP MAX' },
  { label: 'HP 回复速度 (HP regen speed)', value: 'HP regen speed' },
  { label: 'MP 回复速度 (MP regen speed)', value: 'MP regen speed' },
  { label: '攻击速度 (attack speed)', value: 'attack speed' },
  { label: '施放速度 (cast speed)', value: 'cast speed' },
  { label: '移动速度 (move speed)', value: 'move speed' },
  { label: '城镇移速倍率 (room list move speed rate)', value: 'room list move speed rate' },
  { label: '物理暴击 (physical critical hit)', value: 'physical critical hit' },
  { label: '物理暴击率 (physical critical hit rate)', value: 'physical critical hit rate' },
  { label: '魔法暴击 (magical critical hit)', value: 'magical critical hit' },
  { label: '魔法暴击率 (magical critical hit rate)', value: 'magical critical hit rate' },
  { label: '命中率 (stuck，负数为增加)', value: 'stuck' },
  { label: '回避率 (stuck resistance)', value: 'stuck resistance' },
  { label: '硬直 (hit recovery)', value: 'hit recovery' },
  { label: '跳跃力 (jump power)', value: 'jump power' },
  { label: '负重上限 (inventory limit)', value: 'inventory limit' },
  { label: '技能冷却 (skill cool time)', value: 'skill cool time' },
  { label: '火属性强化 (fire attack)', value: 'fire attack' },
  { label: '冰属性强化 (water attack)', value: 'water attack' },
  { label: '光属性强化 (light attack)', value: 'light attack' },
  { label: '暗属性强化 (dark attack)', value: 'dark attack' },
  { label: '全属性强化 (all elemental attack)', value: 'all elemental attack' },
  { label: '火属性抗性 (fire resistance)', value: 'fire resistance' },
  { label: '冰属性抗性 (water resistance)', value: 'water resistance' },
  { label: '光属性抗性 (light resistance)', value: 'light resistance' },
  { label: '暗属性抗性 (dark resistance)', value: 'dark resistance' },
  { label: '全属性抗性 (all elemental resistance)', value: 'all elemental resistance' },
  { label: '所有异常抗性 (all activestatus resistance)', value: 'all activestatus resistance' },
  { label: '失明抗性 (blind resistance)', value: 'blind resistance' },
  { label: '感电抗性 (lightning resistance)', value: 'lightning resistance' },
  { label: '灼伤抗性 (burn resistance)', value: 'burn resistance' },
  { label: '冰冻抗性 (freeze resistance)', value: 'freeze resistance' },
  { label: '束缚抗性 (hold resistance)', value: 'hold resistance' },
  { label: '睡眠抗性 (sleep resistance)', value: 'sleep resistance' },
  { label: '出血抗性 (bleeding resistance)', value: 'bleeding resistance' },
  { label: '混乱抗性 (confuse resistance)', value: 'confuse resistance' },
  { label: '诅咒抗性 (curse resistance)', value: 'curse resistance' },
  { label: '石化抗性 (stone resistance)', value: 'stone resistance' },
  { label: '水下呼吸时间 (no breath time change)', value: 'no breath time change' },
];

export const ARMOR_SUB_TYPE_OPTIONS = [
  { label: '0 - 布甲 (cl)', value: 0, prefix: 'cl' },
  { label: '1 - 皮甲 (lt)', value: 1, prefix: 'lt' },
  { label: '2 - 轻甲 (la)', value: 2, prefix: 'la' },
  { label: '3 - 重甲 (ha)', value: 3, prefix: 'ha' },
  { label: '4 - 板甲 (mt)', value: 4, prefix: 'mt' },
];

export interface WeaponTypeSpec {
  key: string;
  label: string;
  job: string;
  subType: number;
  group: string;
}

export const WEAPON_TYPE_OPTIONS: WeaponTypeSpec[] = [
  { key: '[swordman]:0:ssword', label: '鬼剑士 - 短剑 (ssword)', job: '[swordman]', subType: 0, group: 'ssword' },
  { key: '[swordman]:1:katana', label: '鬼剑士 - 太刀 (katana)', job: '[swordman]', subType: 1, group: 'katana' },
  { key: '[swordman]:2:club', label: '鬼剑士 - 钝器 (club)', job: '[swordman]', subType: 2, group: 'club' },
  { key: '[swordman]:3:lswd', label: '鬼剑士 - 巨剑 (lswd)', job: '[swordman]', subType: 3, group: 'lswd' },
  { key: '[swordman]:5:beamswd', label: '鬼剑士 - 光剑 (beamswd)', job: '[swordman]', subType: 5, group: 'beamswd' },
  { key: '[fighter]:0:knuckle', label: '格斗家 - 手套 (knuckle)', job: '[fighter]', subType: 0, group: 'knuckle' },
  { key: '[fighter]:1:gauntlet', label: '格斗家 - 臂铠 (gauntlet)', job: '[fighter]', subType: 1, group: 'gauntlet' },
  { key: '[fighter]:2:claw', label: '格斗家 - 爪 (claw)', job: '[fighter]', subType: 2, group: 'claw' },
  { key: '[fighter]:3:bglove', label: '格斗家 - 拳套 (bglove)', job: '[fighter]', subType: 3, group: 'bglove' },
  { key: '[fighter]:5:tonfa', label: '格斗家 - 东方棍 (tonfa)', job: '[fighter]', subType: 5, group: 'tonfa' },
  { key: '[gunner]:0:revolver', label: '神枪手 - 左轮 (revolver)', job: '[gunner]', subType: 0, group: 'revolver' },
  { key: '[gunner]:1:automatic', label: '神枪手 - 自动手枪 (automatic)', job: '[gunner]', subType: 1, group: 'automatic' },
  { key: '[gunner]:2:musket', label: '神枪手 - 步枪 (musket)', job: '[gunner]', subType: 2, group: 'musket' },
  { key: '[gunner]:3:hcannon', label: '神枪手 - 手炮 (hcannon)', job: '[gunner]', subType: 3, group: 'hcannon' },
  { key: '[gunner]:4:bowgun', label: '神枪手 - 手弩 (bowgun)', job: '[gunner]', subType: 4, group: 'bowgun' },
  { key: '[mage]:0:spear', label: '魔法师 - 矛 (spear)', job: '[mage]', subType: 0, group: 'spear' },
  { key: '[mage]:1:pole', label: '魔法师 - 棍 (pole)', job: '[mage]', subType: 1, group: 'pole' },
  { key: '[mage]:2:rod', label: '魔法师 - 魔杖 (rod)', job: '[mage]', subType: 2, group: 'rod' },
  { key: '[mage]:3:staff', label: '魔法师 - 法杖 (staff)', job: '[mage]', subType: 3, group: 'staff' },
  { key: '[mage]:4:broom', label: '魔法师 - 扫把 (broom)', job: '[mage]', subType: 4, group: 'broom' },
  { key: '[priest]:0:cross', label: '圣职者 - 十字架 (cross)', job: '[priest]', subType: 0, group: 'cross' },
  { key: '[priest]:1:rosary', label: '圣职者 - 念珠 (rosary)', job: '[priest]', subType: 1, group: 'rosary' },
  { key: '[priest]:2:totem', label: '圣职者 - 图腾 (totem)', job: '[priest]', subType: 2, group: 'totem' },
  { key: '[priest]:3:scythe', label: '圣职者 - 镰刀 (scythe)', job: '[priest]', subType: 3, group: 'scythe' },
  { key: '[priest]:4:axe', label: '圣职者 - 战斧 (axe)', job: '[priest]', subType: 4, group: 'axe' },
  { key: '[thief]:0:dagger', label: '暗夜使者 - 匕首 (dagger)', job: '[thief]', subType: 0, group: 'dagger' },
  { key: '[thief]:1:twinswd', label: '暗夜使者 - 双剑 (twinswd)', job: '[thief]', subType: 1, group: 'twinswd' },
  { key: '[thief]:3:wand', label: '暗夜使者 - 手杖 (wand)', job: '[thief]', subType: 3, group: 'wand' },
];

export const TRIGGER_WHEN_OPTIONS = [
  { label: '攻击时触发 [attack success]', value: 'attack success' },
  { label: '受击时触发 [hit]', value: 'hit' },
  { label: '施放技能时触发 [casting]', value: 'casting' },
  { label: '定时/每分钟触发 [time]', value: 'time' },
];

export const TRIGGER_TARGET_OPTIONS = [
  { label: '自身 [myself]', value: 'myself' },
  { label: '敌人 [enemy]', value: 'enemy' },
];

export const TRIGGER_EFFECT_OPTIONS = [
  { label: '属性增益/减益 [stat]', value: 'stat' },
  { label: '附加白字伤害% [add absolute damage]', value: 'add absolute damage' },
  { label: '黄字伤害增加% [increase damage]', value: 'increase damage' },
  { label: '暴击伤害增加% [increase critical damage]', value: 'increase critical damage' },
  { label: '使目标进入异常状态 [active status]', value: 'active status' },
  { label: '回复/恢复 HP 或 MP [restore]', value: 'restore' },
  { label: '重置技能冷却 [skill cooltime reset]', value: 'skill cooltime reset' },
];

export const SKILL_DATA_SCOPE_OPTIONS = [
  { label: '地下城 [dungeon type]', value: '[dungeon type]' },
  { label: '全场景 [all]', value: '[all]' },
  { label: 'PK场 [pvp]', value: '[pvp]' },
];

export const SKILL_DATA_KIND_OPTIONS = [
  { label: '冷却时间 [cooltime]', value: '[cooltime]' },
  { label: 'MP 消耗量 [mp]', value: '[mp]' },
  { label: '技能成长数值 [level]', value: '[level]' },
  { label: '技能静态数值 [static]', value: '[static]' },
  { label: '无色消耗量 [skill consume item]', value: '[skill consume item]' },
];

export const SKILL_DATA_INDEX_OPTIONS = Array.from({ length: 12 }, (_, i) => ({
  label: i === 0 ? '0 - 第 1 项数据（主效果/主伤害）' : `${i} - 第 ${i + 1} 项数据`,
  value: i,
}));

export const SKILL_DATA_UNIT_OPTIONS = [
  { label: '百分比 (%)', value: '%' },
  { label: '固定值 (+)', value: '+' },
];

export function getItemGroupOptions(kind: 'equipment' | 'stackable', subCategory: string) {
  if (kind === 'stackable') {
    return [
      { label: '消耗品 (waste)', value: 'waste' },
      { label: '材料 (material)', value: 'material' },
      { label: '药剂 (potion)', value: 'potion' },
      { label: '宝珠/附魔 (enchant)', value: 'enchant' },
      { label: '礼包 (package)', value: 'package' },
    ];
  }
  if (subCategory === '[weapon]') {
    return WEAPON_TYPE_OPTIONS.map((w) => ({ label: w.label, value: w.group }));
  }
  if (['[coat]', '[pants]', '[shoulder]', '[waist]', '[shoes]'].includes(subCategory)) {
    const part = subCategory.slice(1, -1);
    return ARMOR_SUB_TYPE_OPTIONS.map((a) => ({
      label: `${a.label} (${a.prefix} ${part})`,
      value: `${a.prefix} ${part}`,
    }));
  }
  const clean = subCategory.replace(/^\[|\]$/g, '');
  return [{ label: `${clean} (${clean})`, value: clean }];
}

export const PVF_TAG_CATALOG: PvfTagMeta[] = [
  // 基础
  { tag: 'name', zhName: '物品名称', desc: '物品在游戏内显示的主名称', group: 'basic', scopes: ['all'], params: [{ label: '名称', type: 7, defaultVal: '' }] },
  { tag: 'name2', zhName: '英文/副名称', desc: '副标题或英文名称（可选）', group: 'basic', scopes: ['all'], params: [{ label: '副名称', type: 7, defaultVal: '' }] },
  { tag: 'grade', zhName: '品级', desc: '物品品级权重，影响属性浮动与图标品质', group: 'basic', scopes: ['all'], params: [{ label: '品级值', type: 2, defaultVal: 1 }] },
  { tag: 'rarity', zhName: '稀有度', desc: '0白 1蓝 2紫 3粉 4史诗 5勇者 6传说', group: 'basic', scopes: ['all'], params: [{ label: '稀有度', type: 2, defaultVal: 0, options: RARITY_OPTIONS }] },
  { tag: 'usable job', zhName: '可用职业', desc: '允许使用或穿戴该物品的职业列表（需配 [/usable job]）', group: 'basic', scopes: ['all'], hasCloser: true, params: [{ label: '职业', type: 7, defaultVal: '[all]', options: USABLE_JOB_OPTIONS }] },
  { tag: 'attach type', zhName: '交易绑定类型', desc: '自由交易/不可交易/封装/账号绑定等', group: 'basic', scopes: ['all'], params: [{ label: '绑定类型', type: 7, defaultVal: '[free]', options: ATTACH_TYPE_OPTIONS }] },
  { tag: 'minimum level', zhName: '最低使用等级', desc: '穿戴或使用所需的最低角色等级', group: 'basic', scopes: ['all'], params: [{ label: '等级', type: 2, defaultVal: 1 }] },
  { tag: 'maximum level', zhName: '最高使用等级', desc: '限制最高使用等级（0 表示不限）', group: 'basic', scopes: ['all'], params: [{ label: '等级', type: 2, defaultVal: 0 }] },
  { tag: 'equipment type', zhName: '装备部位', desc: '装备穿戴部位标签及槽位编号', group: 'basic', scopes: ['equipment'], params: [{ label: '部位标签', type: 7, defaultVal: '[weapon]', options: EQUIPMENT_TYPE_OPTIONS }, { label: '槽位号', type: 2, defaultVal: 19 }] },
  { tag: 'stackable type', zhName: '消耗品分类', desc: '消耗品/材料/礼包/宝珠等大类与槽位号', group: 'basic', scopes: ['stackable'], params: [{ label: '分类标签', type: 7, defaultVal: '[waste]', options: STACKABLE_TYPE_OPTIONS }, { label: '槽位号', type: 2, defaultVal: 0 }] },
  { tag: 'sub type', zhName: '子类型编号', desc: '武器类型或防具材质（0布 1皮 2轻 3重 4板）', group: 'basic', scopes: ['equipment'], params: [{ label: '编号', type: 2, defaultVal: 0 }] },
  { tag: 'item group name', zhName: '物品组名', desc: '同组分类名（如 katana、cl coat、wrist）', group: 'basic', scopes: ['all'], params: [{ label: '组名', type: 7, defaultVal: '' }] },
  { tag: 'weight', zhName: '重量', desc: '物品在背包中占用的重量（克）', group: 'basic', scopes: ['all'], params: [{ label: '重量', type: 2, defaultVal: 100 }] },
  { tag: 'durability', zhName: '耐久度', desc: '装备最大耐久度', group: 'basic', scopes: ['weapon', 'armor', 'accessory'], params: [{ label: '耐久度', type: 2, defaultVal: 35 }] },
  { tag: 'stack limit', zhName: '堆叠上限', desc: '单个格子最大可堆叠数量', group: 'basic', scopes: ['stackable'], params: [{ label: '上限', type: 2, defaultVal: 1000 }] },
  { tag: 'price', zhName: '商店售价', desc: 'NPC 购买价格（金币）', group: 'basic', scopes: ['all'], params: [{ label: '金币', type: 2, defaultVal: 1000 }] },
  { tag: 'value', zhName: '出售回收价', desc: '卖给 NPC 商店的回收金币', group: 'basic', scopes: ['all'], params: [{ label: '金币', type: 2, defaultVal: 100 }] },
  { tag: 'repair price', zhName: '修理基准价', desc: '装备耐久度修理费用基准', group: 'basic', scopes: ['weapon', 'armor', 'accessory'], params: [{ label: '金币', type: 2, defaultVal: 100 }] },
  { tag: 'cool time', zhName: '冷却时间(ms)', desc: '道具或装备触发冷却（毫秒）', group: 'basic', scopes: ['all'], params: [{ label: '毫秒', type: 2, defaultVal: 0 }] },
  { tag: 'cooltime group', zhName: '公共冷却组', desc: '同冷却组共享使用冷却时间', group: 'basic', scopes: ['stackable'], params: [{ label: '组ID', type: 2, defaultVal: 0 }] },
  { tag: 'possible kiri protect', zhName: '允许凯丽强化保护', desc: '1 表示可使用装备保护券', group: 'basic', scopes: ['weapon', 'armor', 'accessory'], params: [{ label: '开关(0/1)', type: 2, defaultVal: 1 }] },
  { tag: 'move wav', zhName: '移动/拾取音效', desc: '拖拽或拾取物品时播放的音效标识', group: 'basic', scopes: ['all'], params: [{ label: '音效名', type: 7, defaultVal: 'POTION_TOUCH', options: MOVE_WAV_OPTIONS }] },
  { tag: 'use wav', zhName: '使用音效', desc: '使用消耗品时播放的音效标识', group: 'basic', scopes: ['stackable'], params: [{ label: '音效名', type: 7, defaultVal: 'ABILITY_UP_ITEM', options: USE_WAV_OPTIONS }] },
  { tag: 'basic explain', zhName: '基础说明', desc: '物品卡片顶部的基础效果说明', group: 'basic', scopes: ['equipment'], params: [{ label: '说明文本', type: 7, defaultVal: '' }] },
  { tag: 'detail explain', zhName: '详细说明', desc: '装备详细效果文本', group: 'basic', scopes: ['equipment'], params: [{ label: '详细文本', type: 7, defaultVal: '' }] },
  { tag: 'explain', zhName: '道具说明', desc: '消耗品/时装等悬浮说明文字', group: 'basic', scopes: ['all'], params: [{ label: '说明文本', type: 7, defaultVal: '' }] },
  { tag: 'flavor text', zhName: '背景故事文本', desc: '物品卡片底部的灰色背景文字', group: 'basic', scopes: ['all'], params: [{ label: '背景文本', type: 7, defaultVal: '' }] },

  // 图标
  { tag: 'icon', zhName: '主图标', desc: 'ImagePacks2 中的 .img 路径及帧索引', group: 'icon', scopes: ['all'], params: [{ label: '.img 路径', type: 7, defaultVal: '' }, { label: '帧索引', type: 2, defaultVal: 0 }] },
  { tag: 'icon mark', zhName: '图标角标', desc: '物品图标左上/右下角的角标图片与帧号', group: 'icon', scopes: ['all'], params: [{ label: '.img 路径', type: 7, defaultVal: 'Item/IconMark.img' }, { label: '帧索引', type: 2, defaultVal: 0 }] },
  { tag: 'field image', zhName: '地面掉落图', desc: '物品掉落在地下城地面上的显示贴图', group: 'icon', scopes: ['all'], params: [{ label: '.img 路径', type: 7, defaultVal: '' }, { label: '帧索引', type: 2, defaultVal: 0 }] },

  // 动画
  { tag: 'animation job', zhName: '动画适用职业', desc: '武器/时装外观动画所属角色骨架职业', group: 'anim', scopes: ['weapon', 'avatar'], params: [{ label: '职业', type: 7, defaultVal: '[swordman]', options: USABLE_JOB_OPTIONS }] },
  { tag: 'variation', zhName: '外观变体编号', desc: '外观变体主/副编号（通常为 0, 0）', group: 'anim', scopes: ['weapon', 'avatar'], params: [{ label: '主编号', type: 2, defaultVal: 0 }, { label: '副编号', type: 2, defaultVal: 0 }] },
  { tag: 'layer variation', zhName: '武器/时装图层', desc: '图层编号与部件名（如 650, katana_c）', group: 'anim', scopes: ['weapon', 'avatar'], params: [{ label: '图层ID', type: 2, defaultVal: 650 }, { label: '图层名', type: 7, defaultVal: 'katana_c' }] },
  { tag: 'equipment ani script', zhName: '装备动画脚本', desc: '指向 equipment/character/*.lay 动作脚本', group: 'anim', scopes: ['weapon', 'avatar'], params: [{ label: '.lay 路径', type: 7, defaultVal: 'equipment/character/swordman.lay' }] },
  { tag: 'custom animation', zhName: '称号动态动画', desc: '指向 TitleAnimation/...ani 称号特效文件', group: 'anim', scopes: ['title'], params: [{ label: '.ani 路径', type: 7, defaultVal: '' }] },

  // 战斗属性
  { tag: 'equipment physical attack', zhName: '武器物理攻击', desc: '最小与最大物理攻击力', group: 'combat', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '最小', type: 2, defaultVal: 100 }, { label: '最大', type: 2, defaultVal: 120 }] },
  { tag: 'equipment magical attack', zhName: '武器魔法攻击', desc: '最小与最大魔法攻击力', group: 'combat', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '最小', type: 2, defaultVal: 100 }, { label: '最大', type: 2, defaultVal: 120 }] },
  { tag: 'separate attack', zhName: '独立攻击力', desc: '固定伤害技能独立攻击力（最小/最大）', group: 'combat', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '最小', type: 2, defaultVal: 80 }, { label: '最大', type: 2, defaultVal: 80 }] },
  { tag: 'equipment physical defense', zhName: '装备物理防御', desc: '防具/首饰基础物理防御力（最小/最大）', group: 'combat', scopes: ['armor', 'accessory', 'title'], params: [{ label: '最小', type: 2, defaultVal: 100 }, { label: '最大', type: 2, defaultVal: 120 }] },
  { tag: 'equipment magical defense', zhName: '装备魔法防御', desc: '防具/首饰基础魔法防御力（最小/最大）', group: 'combat', scopes: ['armor', 'accessory', 'title'], params: [{ label: '最小', type: 2, defaultVal: 100 }, { label: '最大', type: 2, defaultVal: 120 }] },
  { tag: 'physical attack', zhName: '力量', desc: '增加角色力量属性', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 20 }] },
  { tag: 'magical attack', zhName: '智力', desc: '增加角色智力属性', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 20 }] },
  { tag: 'physical defense', zhName: '体力', desc: '增加角色体力属性', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 20 }] },
  { tag: 'magical defense', zhName: '精神', desc: '增加角色精神属性', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 20 }] },
  { tag: 'HP MAX', zhName: 'HP 上限', desc: '增加最大生命值', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 200 }] },
  { tag: 'MP MAX', zhName: 'MP 上限', desc: '增加最大魔法值', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 200 }] },
  { tag: 'HP regen speed', zhName: 'HP 回复速度', desc: '每分钟自动回复 HP 数值', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 12 }] },
  { tag: 'MP regen speed', zhName: 'MP 回复速度', desc: '每分钟自动回复 MP 数值', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 12 }] },
  { tag: 'attack speed', zhName: '攻击速度', desc: '千分比（如 50 表示 +5.0% 攻速）', group: 'combat', scopes: ['equipment'], params: [{ label: '千分比', type: 2, defaultVal: 20 }] },
  { tag: 'cast speed', zhName: '施放速度', desc: '千分比（如 50 表示 +5.0% 施放）', group: 'combat', scopes: ['equipment'], params: [{ label: '千分比', type: 2, defaultVal: 20 }] },
  { tag: 'move speed', zhName: '移动速度', desc: '千分比（如 50 表示 +5.0% 移速）', group: 'combat', scopes: ['equipment'], params: [{ label: '千分比', type: 2, defaultVal: 20 }] },
  { tag: 'room list move speed rate', zhName: '城镇移动速度倍率', desc: '城镇内跑动速度倍率（浮点数，如 1.2）', group: 'combat', scopes: ['equipment'], params: [{ label: '倍率', type: 4, defaultVal: 1.1 }] },
  { tag: 'physical critical hit', zhName: '物理暴击率', desc: '百分比整数（如 5 表示 +5% 物暴）', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 3 }] },
  { tag: 'magical critical hit', zhName: '魔法暴击率', desc: '百分比整数（如 5 表示 +5% 魔暴）', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 3 }] },
  { tag: 'stuck', zhName: '命中率', desc: '千分比（负数为增加命中，如 -20 表示 +2%）', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: -10 }] },
  { tag: 'stuck resistance', zhName: '回避率', desc: '千分比（如 20 表示 +2% 回避）', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 10 }] },
  { tag: 'hit recovery', zhName: '硬直', desc: '增加受击硬直恢复', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 50 }] },
  { tag: 'jump power', zhName: '跳跃力', desc: '增加角色跳跃高度', group: 'combat', scopes: ['equipment'], params: [{ label: '数值', type: 2, defaultVal: 20 }] },
  { tag: 'inventory limit', zhName: '负重上限', desc: '增加背包最大负重（克）', group: 'combat', scopes: ['armor', 'accessory', 'title'], params: [{ label: '数值', type: 2, defaultVal: 3000 }] },
  { tag: 'anti evil', zhName: '抗魔值', desc: '异界地下城抗魔值', group: 'combat', scopes: ['weapon', 'armor', 'accessory', 'title'], params: [{ label: '抗魔值', type: 2, defaultVal: 50 }] },

  // 元素属性
  { tag: 'fire element', zhName: '火属性攻击', desc: '1 表示武器/攻击附带火属性', group: 'element', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '开关(1)', type: 2, defaultVal: 1 }] },
  { tag: 'water element', zhName: '冰属性攻击', desc: '1 表示武器/攻击附带冰属性', group: 'element', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '开关(1)', type: 2, defaultVal: 1 }] },
  { tag: 'light element', zhName: '光属性攻击', desc: '1 表示武器/攻击附带光属性', group: 'element', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '开关(1)', type: 2, defaultVal: 1 }] },
  { tag: 'dark element', zhName: '暗属性攻击', desc: '1 表示武器/攻击附带暗属性', group: 'element', scopes: ['weapon', 'title', 'accessory'], params: [{ label: '开关(1)', type: 2, defaultVal: 1 }] },
  { tag: 'fire attack', zhName: '火属性强化', desc: '增加火属性强化数值', group: 'element', scopes: ['equipment'], params: [{ label: '属强', type: 2, defaultVal: 12 }] },
  { tag: 'water attack', zhName: '冰属性强化', desc: '增加冰属性强化数值', group: 'element', scopes: ['equipment'], params: [{ label: '属强', type: 2, defaultVal: 12 }] },
  { tag: 'light attack', zhName: '光属性强化', desc: '增加光属性强化数值', group: 'element', scopes: ['equipment'], params: [{ label: '属强', type: 2, defaultVal: 12 }] },
  { tag: 'dark attack', zhName: '暗属性强化', desc: '增加暗属性强化数值', group: 'element', scopes: ['equipment'], params: [{ label: '属强', type: 2, defaultVal: 12 }] },
  { tag: 'all elemental attack', zhName: '全属性强化', desc: '同时增加火/冰/光/暗属性强化', group: 'element', scopes: ['equipment'], params: [{ label: '全属强', type: 2, defaultVal: 10 }] },
  { tag: 'fire resistance', zhName: '火属性抗性', desc: '增加火属性抗性', group: 'element', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'water resistance', zhName: '冰属性抗性', desc: '增加冰属性抗性', group: 'element', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'light resistance', zhName: '光属性抗性', desc: '增加光属性抗性', group: 'element', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'dark resistance', zhName: '暗属性抗性', desc: '增加暗属性抗性', group: 'element', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'all elemental resistance', zhName: '全属性抗性', desc: '同时增加所有元素抗性', group: 'element', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },

  // 异常抗性
  { tag: 'all activestatus resistance', zhName: '所有异常状态抗性', desc: '增加全部异常状态抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'blind resistance', zhName: '失明抗性', desc: '增加失明抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'lightning resistance', zhName: '感电抗性', desc: '增加感电抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'burn resistance', zhName: '灼伤抗性', desc: '增加灼伤抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'freeze resistance', zhName: '冰冻抗性', desc: '增加冰冻抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'hold resistance', zhName: '束缚抗性', desc: '增加束缚抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'sleep resistance', zhName: '睡眠抗性', desc: '增加睡眠抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'bleeding resistance', zhName: '出血抗性', desc: '增加出血抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'confuse resistance', zhName: '混乱抗性', desc: '增加混乱抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'curse resistance', zhName: '诅咒抗性', desc: '增加诅咒抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },
  { tag: 'stone resistance', zhName: '石化抗性', desc: '增加石化抗性', group: 'status', scopes: ['equipment'], params: [{ label: '抗性', type: 2, defaultVal: 10 }] },

  // 消耗品
  { tag: 'hp recovery', zhName: 'HP 回复效果', desc: '模式(%或+)、数值、时长(ms)、目标(myself/party)', group: 'consumable', scopes: ['waste'], params: [{ label: '模式', type: 7, defaultVal: '%' }, { label: '回复值', type: 2, defaultVal: 30 }, { label: '时长ms', type: 2, defaultVal: 1000 }, { label: '目标', type: 7, defaultVal: 'myself' }] },
  { tag: 'mp recovery', zhName: 'MP 回复效果', desc: '模式(%或+)、数值、时长(ms)、目标(myself/party)', group: 'consumable', scopes: ['waste'], params: [{ label: '模式', type: 7, defaultVal: '%' }, { label: '回复值', type: 2, defaultVal: 30 }, { label: '时长ms', type: 2, defaultVal: 1000 }, { label: '目标', type: 7, defaultVal: 'myself' }] },
  { tag: 'active status recovery', zhName: '解除异常状态', desc: '解除自身或指定异常（all / poison / bleeding 等）', group: 'consumable', scopes: ['waste'], params: [{ label: '异常类型', type: 7, defaultVal: 'all', options: ACTIVE_STATUS_OPTIONS }] },
  { tag: 'stat change', zhName: '属性增益 Buff', desc: '使用后临时改变角色属性（如 physical attack, +, 50）', group: 'consumable', scopes: ['waste'], hasCloser: true, params: [{ label: '属性名', type: 7, defaultVal: 'physical attack', options: STAT_CHANGE_KEY_OPTIONS }, { label: '运算符', type: 7, defaultVal: '+' }, { label: '数值', type: 2, defaultVal: 50 }] },
  { tag: 'stat change duration', zhName: 'Buff 持续时间(ms)', desc: 'stat change 效果持续毫秒数（如 1800000 = 30分钟）', group: 'consumable', scopes: ['waste'], params: [{ label: '毫秒', type: 2, defaultVal: 600000 }] },
  { tag: 'effect maintenance', zhName: '效果保持规则', desc: '1 表示过图/死亡后仍保留消耗品效果', group: 'consumable', scopes: ['waste'], params: [{ label: '保持(1)', type: 2, defaultVal: 1 }] },
  { tag: 'exp bonus rate', zhName: '经验倍率加成', desc: '经验药水加成比例（如 100 表示 +100% 经验）', group: 'consumable', scopes: ['waste'], params: [{ label: '加成%', type: 2, defaultVal: 100 }] },
  { tag: 'pc exp bonus rate', zhName: '网吧经验加成', desc: '网吧/特权额外经验倍率', group: 'consumable', scopes: ['waste'], params: [{ label: '加成%', type: 2, defaultVal: 0 }] },
  { tag: 'consume item', zhName: '使用后消耗', desc: '标记使用该道具后扣除 1 个数量', group: 'consumable', scopes: ['stackable'], params: [] },
  { tag: 'need material', zhName: '所需材料', desc: '合成/设计图/任务消耗的材料 ID 与数量', group: 'consumable', scopes: ['recipe', 'stackable'], params: [{ label: '物品ID', type: 2, defaultVal: 0 }, { label: '数量', type: 2, defaultVal: 1 }] },
  { tag: 'expiration date', zhName: '过期时间戳', desc: '物品绝对过期时间', group: 'consumable', scopes: ['all'], params: [{ label: '时间值', type: 2, defaultVal: 0 }] },
  { tag: 'usable period', zhName: '可用期限(天)', desc: '获得后有效天数', group: 'consumable', scopes: ['all'], params: [{ label: '天数', type: 2, defaultVal: 0 }] },
  { tag: 'npc gift disallowance', zhName: '禁止赠送 NPC', desc: '1 表示该道具禁止赠送给 NPC 提升好感度', group: 'basic', scopes: ['all'], params: [{ label: '开关(1)', type: 2, defaultVal: 1 }] },

  // 时装 / 礼包 / 附魔 / 高级
  { tag: 'enable dye', zhName: '允许时装染色', desc: '1 表示该时装部位可使用染色剂', group: 'avatar', scopes: ['avatar'], params: [{ label: '开关(1)', type: 2, defaultVal: 1 }] },
  { tag: 'part set index', zhName: '时装部位索引', desc: '时装套装部件索引编号', group: 'avatar', scopes: ['avatar'], params: [{ label: '索引', type: 2, defaultVal: 0 }] },
  { tag: 'avatar select ability', zhName: '时装自选属性', desc: '时装可选属性池（需配 [/avatar select ability]）', group: 'avatar', scopes: ['avatar'], hasCloser: true, params: [{ label: '属性标签', type: 7, defaultVal: '[SKILL_LEVEL]' }] },
  { tag: 'expert type', zhName: '副职业/附魔类型', desc: '附魔卡片/宝珠所属副职业类型编号', group: 'package', scopes: ['enchant'], params: [{ label: '类型值', type: 2, defaultVal: 1 }] },
  { tag: 'monster card id', zhName: '关联怪物卡片ID', desc: '附魔宝珠对应的怪物卡片 ID', group: 'package', scopes: ['enchant'], params: [{ label: '卡片ID', type: 2, defaultVal: 0 }] },
  { tag: 'package data', zhName: '礼包固定内容', desc: '开启礼包后获得的物品列表（需配 [/package data]）', group: 'package', scopes: ['package'], hasCloser: true, params: [{ label: '物品ID', type: 2, defaultVal: 0 }, { label: '数量', type: 2, defaultVal: 1 }] },
  { tag: 'package data selection', zhName: '礼包自选内容', desc: '礼包内供玩家自选的物品池', group: 'package', scopes: ['package'], hasCloser: true, params: [{ label: '物品ID', type: 2, defaultVal: 0 }, { label: '数量', type: 2, defaultVal: 1 }] },
  { tag: 'skill levelup', zhName: '技能等级加成', desc: '指定职业技能等级 +N（需配 [/skill levelup]）', group: 'advanced', scopes: ['equipment'], hasCloser: true, params: [{ label: '职业', type: 7, defaultVal: '[swordman]', options: USABLE_JOB_OPTIONS }, { label: '技能ID', type: 2, defaultVal: 1 }, { label: '等级+N', type: 2, defaultVal: 1 }] },
  { tag: 'skill data up', zhName: '技能效果增强', desc: '按范围/类型/槽位增强指定技能的冷却、耗蓝或伤害数值（需配 [/skill data up]）', group: 'advanced', scopes: ['equipment'], hasCloser: true, params: [{ label: '职业', type: 7, defaultVal: '[swordman]', options: USABLE_JOB_OPTIONS }, { label: '技能ID', type: 2, defaultVal: 1 }, { label: '范围', type: 7, defaultVal: '[dungeon type]' }, { label: '类型', type: 7, defaultVal: '[cooltime]' }, { label: '槽位', type: 2, defaultVal: 0 }, { label: '单位', type: 7, defaultVal: '%' }, { label: '数值', type: 2, defaultVal: -10 }] },
  { tag: 'creation rate', zhName: '生成/掉落权重', desc: '装备品级或随机生成时的权重值', group: 'basic', scopes: ['equipment'], params: [{ label: '权重', type: 2, defaultVal: 100 }] },
  { tag: 'set name', zhName: '所属套装名', desc: '装备所属套装的显示名称', group: 'advanced', scopes: ['equipment'], params: [{ label: '套装名', type: 7, defaultVal: '' }] },
  { tag: 'set item', zhName: '套装成员列表', desc: '同套装装备 ID 列表（需配 [/set item]）', group: 'advanced', scopes: ['equipment'], hasCloser: true, params: [{ label: '装备ID', type: 2, defaultVal: 0 }] },
];

export function resolveScopes(kind: 'equipment' | 'stackable', subCategory: string): Set<PvfScope> {
  const s = new Set<PvfScope>(['all']);
  if (kind === 'equipment') {
    s.add('equipment');
    if (subCategory === '[weapon]') s.add('weapon');
    else if (subCategory === '[title name]') s.add('title');
    else if (subCategory === '[creature]') s.add('creature');
    else if (subCategory.includes('avatar')) s.add('avatar');
    else if (['[coat]', '[pants]', '[shoulder]', '[waist]', '[shoes]'].includes(subCategory)) s.add('armor');
    else s.add('accessory');
  } else {
    s.add('stackable');
    if (subCategory === '[waste]' || subCategory === '[throw]') s.add('waste');
    else if (subCategory.includes('enchant') || subCategory.includes('emblem')) s.add('enchant');
    else if (subCategory.includes('package') || subCategory.includes('booster')) s.add('package');
    else if (subCategory === '[recipe]') s.add('recipe');
  }
  return s;
}

export function findTagMeta(tagName: string): PvfTagMeta | undefined {
  const clean = (tagName || '').replace(/^\[|\]$/g, '').toLowerCase();
  return PVF_TAG_CATALOG.find((m) => m.tag.toLowerCase() === clean);
}

export function getTagsForScope(kind: 'equipment' | 'stackable', subCategory: string) {
  const active = resolveScopes(kind, subCategory);
  const recommended: PvfTagMeta[] = [];
  const others: PvfTagMeta[] = [];
  for (const m of PVF_TAG_CATALOG) {
    if (m.scopes.some((sc) => active.has(sc))) {
      recommended.push(m);
    } else {
      others.push(m);
    }
  }
  return { recommended, others };
}
