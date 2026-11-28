/* Fixed-format local character progression operations, executed only from the game's main loop. */
static void *(* volatile charac_manager)(void) = (void *(*)(void))(uintptr_t)0x080cc18e;
static void *(* volatile charac_user)(void *, unsigned int) = (void *(*)(void *, unsigned int))(uintptr_t)0x082948c6;
static unsigned int (* volatile charac_character)(void *) = (unsigned int (*)(void *))(uintptr_t)0x080cbc4e;
static int (* volatile charac_get_state)(void *) = (int (*)(void *))(uintptr_t)0x080da38c;
static int (* volatile charac_get_level)(void *) = (int (*)(void *))(uintptr_t)0x080da2b8;
static int (* volatile charac_set_level)(void *, int) = (int (*)(void *, int))(uintptr_t)0x0867a95c;
static void *(* volatile charac_data_manager)(void) = (void *(*)(void))(uintptr_t)0x080cc19b;
static int (* volatile charac_get_level_exp)(void *, int) = (int (*)(void *, int))(uintptr_t)0x08360442;
static void (* volatile charac_set_exp)(void *, int) = (void (*)(void *, int))(uintptr_t)0x0819a87c;
static void (* volatile charac_calc_max_level)(void *) = (void (*)(void *))(uintptr_t)0x0868ff04;
static int (* volatile charac_send_noti)(void *, int, int, int) = (int (*)(void *, int, int, int))(uintptr_t)0x0867ba5c;
static void *(* volatile charac_quest_read)(void *) = (void *(*)(void *))(uintptr_t)0x0819a8a6;
static void (* volatile charac_get_quest_info)(void *, void *) = (void (*)(void *, void *))(uintptr_t)0x086abba8;
static void (* volatile charac_packet_init)(void *) = (void (*)(void *))(uintptr_t)0x0858dd4c;
static void (* volatile charac_packet_free)(void *) = (void (*)(void *))(uintptr_t)0x0858de80;
static void (* volatile charac_packet_send)(void *, void *) = (void (*)(void *, void *))(uintptr_t)0x086485ba;
static void *(* volatile charac_pvp_result_w)(void *) = (void *(*)(void *))(uintptr_t)0x0822f16a;
static void (* volatile charac_send_pvp_record)(void *) = (void (*)(void *))(uintptr_t)0x0865cd52;
static void *(* volatile charac_find_item)(void *, int) = (void *(*)(void *, int))(uintptr_t)0x0835fa32;
static unsigned char (* volatile charac_is_stackable)(void *) = (unsigned char (*)(void *))(uintptr_t)0x080f12fa;
static int (* volatile charac_stackable_limit)(void *) = (int (*)(void *))(uintptr_t)0x0822c9fc;
static int (* volatile charac_add_item)(void *, int, int, int, int *, int) = (int (*)(void *, int, int, int, int *, int))(uintptr_t)0x0867b6d4;
static int (* volatile charac_send_item_list)(void *, int, int, int) = (int (*)(void *, int, int, int))(uintptr_t)0x0867c65a;
static void *(* volatile charac_inven_w)(void *) = (void *(*)(void *))(uintptr_t)0x080da28e;
static int (* volatile charac_gain_money)(void *, int, int, int, int) = (int (*)(void *, int, int, int, int))(uintptr_t)0x084ff29c;
static unsigned int (* volatile charac_get_cur_sec)(void *) = (unsigned int (*)(void *))(uintptr_t)0x080cbc9e;
static void (* volatile charac_process_effect_item)(void *, void *, unsigned int, unsigned int) = (void (*)(void *, void *, unsigned int, unsigned int))(uintptr_t)0x0865ec0e;
static void *(* volatile charac_effect_item_list)(void *) = (void *(*)(void *))(uintptr_t)0x08696a44;
static void (* volatile charac_clear_useless_effect)(void *, unsigned int) = (void (*)(void *, unsigned int))(uintptr_t)0x08659ef4;
static void (* volatile charac_update_effect_item_info)(void *, unsigned int) = (void (*)(void *, unsigned int))(uintptr_t)0x08658d90;
static void (* volatile charac_process_special_effect)(void *, unsigned int) = (void (*)(void *, unsigned int))(uintptr_t)0x08659b60;
static unsigned char (* volatile charac_send_effect_item_info)(void *, unsigned int) = (unsigned char (*)(void *, unsigned int))(uintptr_t)0x08659366;
static void (* volatile charac_packet_header)(void *, int, int) = (void (*)(void *, int, int))(uintptr_t)0x080cb8fc;
static void (* volatile charac_packet_short)(void *, int) = (void (*)(void *, int))(uintptr_t)0x080d9ea4;
static void (* volatile charac_packet_finalize)(void *, int) = (void (*)(void *, int))(uintptr_t)0x080cb958;
static void (* volatile charac_set_trade_punish_type)(void *, int) = (void (*)(void *, int))(uintptr_t)0x08689890;
static void (* volatile charac_del_trade_punish_type)(void *, int) = (void (*)(void *, int))(uintptr_t)0x086898c2;
static int (* volatile charac_get_trade_punish_type)(void *) = (int (*)(void *))(uintptr_t)0x0868995a;
static void (* volatile charac_set_trade_punish_over30)(void *, int) = (void (*)(void *, int))(uintptr_t)0x08689850;
static void (* volatile charac_disconn_sig)(void *, int, int, int) = (void (*)(void *, int, int, int))(uintptr_t)0x086489f4;
/* Server-side custom buffs: CStackableItem::IsExpAffect, CUserCharacInfo::SetExpAffectItemEffect/luck point accessors. */
static unsigned char (* volatile charac_is_exp_affect)(void *) = (unsigned char (*)(void *))(uintptr_t)0x08694736;
static void (* volatile charac_set_exp_affect)(void *, int, float) = (void (*)(void *, int, float))(uintptr_t)0x0863be1c;
static int (* volatile charac_get_luck)(void *) = (int (*)(void *))(uintptr_t)0x0822f828;
static void (* volatile charac_set_luck)(void *, int) = (void (*)(void *, int))(uintptr_t)0x0864670a;
static void (* volatile charac_enable_save_stat)(void *) = (void (*)(void *))(uintptr_t)0x0819a870;

#define CHARAC_PVP_POINT_OFFSET 0x08
#define CHARAC_PVP_GRADE_OFFSET 0x14
#define CHARAC_STACKABLE_HAS_STAT_DURATION_OFFSET 0x2e0
#define CHARAC_MAX_ITEM_PAIRS 32
#define CHARAC_MAX_BUFFS 50
#define CHARAC_MAX_BUFF_DURATION 2592000U
#define CHARAC_SYSTEM_TIME_ADDR 0x0941f714U
#define CHARAC_LUCK_MAX 99999U
#define CHARAC_MAX_LUCK_BUFFS 32
#define CHARAC_EXP_BONUS_MIN_PERMILLE 100U
#define CHARAC_EXP_BONUS_MAX_PERMILLE 99000U

static int charac_u32(const char **cursor, unsigned int *value) {
    const char *p = *cursor;
    unsigned long number = 0;
    if (*p < '0' || *p > '9') return 0;
    do {
        unsigned int digit = (unsigned int)(*p++ - '0');
        if (number > (4294967295UL - digit) / 10) return 0;
        number = number * 10 + digit;
    } while (*p >= '0' && *p <= '9');
    if (*p != ' ' && *p != '\n' && *p != '\0') return 0;
    *value = (unsigned int)number;
    *cursor = *p == ' ' ? p + 1 : p;
    return 1;
}

static int charac_supported(void) {
#ifdef DNF_CHARACTER_TEST
    return 1;
#else
    static int supported = -1;
    static const unsigned int functions[][3] = {
        {0x080cc18eU, 13, 0xf3bb8096U}, {0x082948c6U, 310, 0xa8449e23U},
        {0x080cbc4eU, 30, 0xe4809abaU}, {0x080da38cU, 16, 0xf1818a0aU},
        {0x080da2b8U, 24, 0x3d4fcfd1U}, {0x0867a95cU, 64, 0x3b712038U},
        {0x080cc19bU, 13, 0x69225cf1U}, {0x08360442U, 46, 0x7c0bafc6U},
        {0x0819a87cU, 42, 0xb654cfd5U}, {0x0867ba5cU, 64, 0xfaf0b482U},
        {0x0819a8a6U, 13, 0x471e1821U}, {0x086abba8U, 48, 0xb0c0084aU},
        {0x0858dd4cU, 32, 0xbd263090U}, {0x0858de80U, 32, 0xcad9c278U},
        {0x086485baU, 32, 0xa8a2738cU}, {0x0822f16aU, 25, 0x0676d585U},
        {0x0865cd52U, 64, 0xd4f4272aU}, {0x0835fa32U, 32, 0x96be28ddU},
        {0x080f12faU, 16, 0xd78dc775U}, {0x0822c9fcU, 16, 0xa3c7bf51U},
        {0x0867b6d4U, 64, 0x69b6be5eU}, {0x0867c65aU, 64, 0x4222f493U},
        {0x080da28eU, 13, 0x6c2ae238U}, {0x084ff29cU, 64, 0x13031020U},
        {0x080cbc9eU, 32, 0xcc71a544U}, {0x0865ec0eU, 64, 0x8bd9e10cU},
        {0x08696a44U, 16, 0xee1d32b2U}, {0x08659ef4U, 32, 0x053cefffU},
        {0x08658d90U, 64, 0xfa2d0bdfU}, {0x08659b60U, 48, 0x3f225790U},
        {0x08659366U, 64, 0xad73f32fU}, {0x080cb8fcU, 16, 0xdf6702cbU},
        {0x080d9ea4U, 16, 0x887b3767U}, {0x080cb958U, 16, 0x0628c9beU},
        {0x08689890U, 32, 0xaf96e135U}, {0x086898c2U, 32, 0x27c5b954U},
        {0x0868995aU, 14, 0x3df92500U}, {0x08689850U, 32, 0x29c96fd8U},
        {0x086489f4U, 32, 0x4d6dab73U},
        {0x08694736U, 15, 0x2935e798U}, {0x0863be1cU, 55, 0x22e41885U},
        {0x0822f828U, 34, 0x7cb735d7U}, {0x0864670aU, 149, 0xc2b79a4bU},
        {0x0819a870U, 12, 0x3cd5f02eU}
    };
    unsigned int i, j;
    if (supported >= 0) return supported;
    supported = 0;
    for (i = 0; i < sizeof(functions) / sizeof(functions[0]); i++) {
        const unsigned char *code = (const unsigned char *)(uintptr_t)functions[i][0];
        unsigned int hash = 2166136261U;
        for (j = 0; j < functions[i][1]; j++) hash = (hash ^ code[j]) * 16777619U;
        if (hash != functions[i][2]) return 0;
    }
    supported = 1;
    return 1;
#endif
}

struct charac_effect_entry {
    unsigned int item_id;
    unsigned int end_time;
};

struct charac_effect_vec {
    struct charac_effect_entry *begin;
    struct charac_effect_entry *end;
};

/* Luck-point buff: keeps the character's luck point (item rarity multiplier) at or above a floor for a period. */
struct charac_luck_buff {
    unsigned int account;
    unsigned int character;
    int floor;
    int original;
    unsigned long expires;
};

static struct charac_luck_buff charac_luck_buffs[CHARAC_MAX_LUCK_BUFFS];
static int charac_luck_count;
static unsigned long charac_luck_last_tick;

static void charac_attach_effect(void *user, void *dm, unsigned int item_id, unsigned int dur_sec, unsigned int now_sec) {
    struct charac_effect_vec *vec = (struct charac_effect_vec *)charac_effect_item_list(user);
    void *item = charac_find_item(dm, (int)item_id);
    charac_process_effect_item(user, item, item_id, now_sec);
    if (vec && vec->begin && vec->end >= vec->begin) {
        struct charac_effect_entry *p = vec->end;
        while (p > vec->begin) {
            --p;
            if (p->item_id == item_id) {
                p->end_time = now_sec + dur_sec;
                break;
            }
        }
    }
    charac_process_special_effect(user, item_id);
}

static int charac_user_ready(void *manager, const struct charac_luck_buff *buff, void **user_out) {
    void *user = charac_user(manager, buff->account);
    int state;
    if (!user || charac_character(user) != buff->character) return 0;
    state = charac_get_state(user);
    if (state != 3 && state != 5) return 0;
    *user_out = user;
    return 1;
}

/* Called from the main loop; re-applies luck floors and restores the original luck when a buff ends. */
static void charac_custom_tick(void) {
    unsigned long now = (unsigned long)time(NULL);
    void *manager;
    int i;
    if (!charac_luck_count || now == charac_luck_last_tick) return;
    charac_luck_last_tick = now;
    manager = charac_manager();
    if (!manager) return;
    for (i = 0; i < charac_luck_count; ) {
        struct charac_luck_buff *buff = &charac_luck_buffs[i];
        void *user = NULL;
        int ready = charac_user_ready(manager, buff, &user);
        int expired = now >= buff->expires;
        if (ready) {
            int current = charac_get_luck(user);
            if (expired) {
                if (current > buff->original) {
                    charac_enable_save_stat(user);
                    charac_set_luck(user, buff->original);
                }
            } else if (current < buff->floor) {
                charac_enable_save_stat(user);
                charac_set_luck(user, buff->floor);
            }
        }
        if (expired) {
            charac_luck_buffs[i] = charac_luck_buffs[--charac_luck_count];
            continue;
        }
        i++;
    }
}

static void charac_register_luck_buff(unsigned int account, unsigned int character, int floor, int original, unsigned long expires) {
    int i;
    for (i = 0; i < charac_luck_count; i++) {
        struct charac_luck_buff *buff = &charac_luck_buffs[i];
        if (buff->account == account && buff->character == character) {
            if (floor > buff->floor) buff->floor = floor;
            if (expires > buff->expires) buff->expires = expires;
            return;
        }
    }
    if (charac_luck_count >= CHARAC_MAX_LUCK_BUFFS) i = 0; /* replace the oldest slot rather than failing */
    else i = charac_luck_count++;
    charac_luck_buffs[i].account = account;
    charac_luck_buffs[i].character = character;
    charac_luck_buffs[i].floor = floor;
    charac_luck_buffs[i].original = original;
    charac_luck_buffs[i].expires = expires;
}

static int character_execute(const char *request, char *result, size_t capacity, int apply) {
    const char *cursor = request;
    unsigned int group, account, character, expiry, action, arg1 = 0, arg2 = 0, arg3 = 0, arg4 = 0, count = 0;
    unsigned int pair_a[CHARAC_MAX_BUFFS], pair_b[CHARAC_MAX_BUFFS];
    unsigned int i;
    void *manager, *user;
    int state;
    if (!charac_u32(&cursor, &group) || group < 1 || group > 6) return -1;
    if (group != server_group) return 0;
    if (!charac_u32(&cursor, &account) || !account || account > 2147483647U
        || !charac_u32(&cursor, &character) || character > 2147483647U
        || !charac_u32(&cursor, &expiry)
        || !charac_u32(&cursor, &action) || action > 6) return -1;
    if (!character && action != 5) return -1;
    if (action == 2 || action == 4) {
        unsigned int max_count = action == 2 ? CHARAC_MAX_ITEM_PAIRS : CHARAC_MAX_BUFFS;
        if (!charac_u32(&cursor, &count) || !count || count > max_count) return -1;
        for (i = 0; i < count; i++) {
            if (!charac_u32(&cursor, &pair_a[i]) || !pair_a[i] || pair_a[i] > 2147483647U
                || !charac_u32(&cursor, &pair_b[i]) || !pair_b[i]) return -1;
            if (action == 2 && pair_b[i] > 2147483647U) return -1;
            if (action == 4 && pair_b[i] > CHARAC_MAX_BUFF_DURATION) return -1;
        }
    } else {
        if (!charac_u32(&cursor, &arg1) || !charac_u32(&cursor, &arg2)) return -1;
        if (action == 6 && (!charac_u32(&cursor, &arg3) || !charac_u32(&cursor, &arg4))) return -1;
    }
    if (*cursor == '\n') cursor++;
    if (*cursor) return -1;
    if ((unsigned long)time(NULL) > expiry) return snprintf(result, capacity, "expired\n");
    if (!charac_supported()) return snprintf(result, capacity, "unsupported\n");
    if (action == 0 && (arg1 < 1 || arg1 > 200)) return -1;
    if (action == 1 && (arg1 > 37 || arg2 > 2147483647U)) return -1;
    if (action == 3 && (arg1 == 0 || arg1 > 2147483647U || arg2 != 0)) return -1;
    if (action == 5 && (arg1 > 2 || (arg1 == 1 && arg2 == 0))) return -1;
    if (action == 6) {
        /* kind 1: exp multiplier (arg2 carrier item, arg3 seconds, arg4 bonus permille);
         * kind 2: luck point floor (arg2 floor, arg3 seconds or 0 for instant, arg4 must be 0). */
        if (arg1 == 1) {
            if (!arg2 || arg2 > 2147483647U || !arg3 || arg3 > CHARAC_MAX_BUFF_DURATION
                || arg4 < CHARAC_EXP_BONUS_MIN_PERMILLE || arg4 > CHARAC_EXP_BONUS_MAX_PERMILLE) return -1;
        } else if (arg1 == 2) {
            if (!arg2 || arg2 > CHARAC_LUCK_MAX || arg3 > CHARAC_MAX_BUFF_DURATION || arg4 != 0) return -1;
        } else {
            return -1;
        }
    }

    manager = charac_manager();
    if (!manager) return 0;
    user = charac_user(manager, account);
    if (!user) return 0;
    if (action == 5) {
        if (!apply) return snprintf(result, capacity, "ready\n");
        if (arg1 == 0) {
            int prev = charac_get_trade_punish_type(user);
            charac_del_trade_punish_type(user, prev | 0xff);
            charac_set_trade_punish_over30(user, 0);
            if (prev & 0x20) {
                unsigned int packet[16];
                charac_packet_init(packet);
                charac_packet_header(packet, 0, 0x13f);
                charac_packet_short(packet, 2);
                charac_packet_short(packet, 0x20);
                charac_packet_finalize(packet, 1);
                charac_packet_send(user, packet);
                charac_packet_free(packet);
            }
            return snprintf(result, capacity, "punish-cleared %d\n", prev);
        }
        if (arg1 == 1) {
            charac_set_trade_punish_type(user, (int)arg2);
            return snprintf(result, capacity, "punish-set %u\n", arg2);
        }
        charac_disconn_sig(user, (int)(arg2 > 0 ? arg2 : 0x2e), 1, 0);
        return snprintf(result, capacity, "kicked\n");
    }
    if (charac_character(user) != character) return snprintf(result, capacity, "other-character\n");
    state = charac_get_state(user);
    if (state != 3 && state != 5) return snprintf(result, capacity, "not-ready\n");

    if (action == 2 || action == 4) {
        void *dm = charac_data_manager();
        if (!dm) return snprintf(result, capacity, "not-ready\n");
        for (i = 0; i < count; i++) {
            void *item = charac_find_item(dm, (int)pair_a[i]);
            if (!item) return snprintf(result, capacity, action == 2 ? "invalid-item %u\n" : "invalid-buff %u\n", pair_a[i]);
            if (action == 4) {
                if (!charac_is_stackable(item)
                    || *((const unsigned char *)item + CHARAC_STACKABLE_HAS_STAT_DURATION_OFFSET) != 1) {
                    return snprintf(result, capacity, "invalid-buff %u\n", pair_a[i]);
                }
            }
        }
    }

    if (action == 6 && arg1 == 1) {
        void *dm = charac_data_manager();
        void *item;
        if (!dm) return snprintf(result, capacity, "not-ready\n");
        item = charac_find_item(dm, (int)arg2);
        if (!item || !charac_is_stackable(item)
            || *((const unsigned char *)item + CHARAC_STACKABLE_HAS_STAT_DURATION_OFFSET) != 1
            || !charac_is_exp_affect(item)) {
            return snprintf(result, capacity, "invalid-buff %u\n", arg2);
        }
    }

    if (!apply) return snprintf(result, capacity, "ready\n");

    if (action == 6) {
        if (arg1 == 1) {
            void *dm = charac_data_manager();
            unsigned int now_sec = charac_get_cur_sec((void *)(uintptr_t)CHARAC_SYSTEM_TIME_ADDR);
            charac_clear_useless_effect(user, now_sec);
            /* The carrier exp item keeps the effect alive in the item list; its ratio is then overridden. */
            charac_attach_effect(user, dm, arg2, arg3, now_sec);
            charac_set_exp_affect(user, 1, (float)arg4 / 1000.0f);
            charac_update_effect_item_info(user, now_sec);
            charac_send_effect_item_info(user, now_sec);
            return snprintf(result, capacity, "custom-exp %u\n", arg4);
        }
        {
            int current = charac_get_luck(user);
            int floor = (int)arg2;
            if (current < floor) {
                charac_enable_save_stat(user);
                charac_set_luck(user, floor);
            }
            if (arg3) {
                charac_register_luck_buff(account, character, floor, current < floor ? current : floor,
                                          (unsigned long)time(NULL) + arg3);
            }
            return snprintf(result, capacity, "custom-luck %d\n", charac_get_luck(user));
        }
    }

    if (action == 0) {
        int target_level = (int)arg1;
        int current_level = charac_get_level(user);
        void *data_manager;
        int exp_value = (int)arg2;
        void *quests;
        if (current_level < 1 || current_level > 200) return snprintf(result, capacity, "not-ready\n");
        while (current_level < target_level) {
            if (!charac_set_level(user, current_level + 1)) break;
            current_level++;
        }
        while (current_level > target_level) {
            if (!charac_set_level(user, current_level - 1)) break;
            current_level--;
        }
        data_manager = charac_data_manager();
        if (data_manager) {
            int dm_exp = charac_get_level_exp(data_manager, current_level);
            if (current_level == 1 || dm_exp != 0) exp_value = dm_exp;
        }
        charac_set_exp(user, exp_value);
        charac_calc_max_level(user);
        charac_send_noti(user, 1, 0x25, 0);
        if (state == 3) {
            charac_send_noti(user, 0, 2, 0);
            charac_send_noti(user, 1, 2, 1);
        } else {
            charac_send_noti(user, 2, 2, 1);
        }
        quests = charac_quest_read(user);
        if (quests) {
            unsigned int packet[16];
            charac_packet_init(packet);
            charac_get_quest_info(quests, packet);
            charac_packet_send(user, packet);
            charac_packet_free(packet);
        }
        return snprintf(result, capacity, "updated\n");
    }

    if (action == 1) {
        void *pvp = charac_pvp_result_w(user);
        if (!pvp) return snprintf(result, capacity, "not-ready\n");
        *(int *)((char *)pvp + CHARAC_PVP_POINT_OFFSET) = (int)arg2;
        *(int *)((char *)pvp + CHARAC_PVP_GRADE_OFFSET) = (int)arg1;
        charac_send_pvp_record(user);
        return snprintf(result, capacity, "updated\n");
    }

    if (action == 2) {
        void *dm = charac_data_manager();
        int delivered = 0;
        for (i = 0; i < count; i++) {
            unsigned int item_id = pair_a[i];
            unsigned int remaining = pair_b[i];
            void *item = charac_find_item(dm, (int)item_id);
            unsigned char stackable = item ? charac_is_stackable(item) : 0;
            if (stackable) {
                int limit = charac_stackable_limit(item);
                if (limit <= 0) limit = 1;
                while (remaining > 0) {
                    int chunk = remaining > (unsigned int)limit ? limit : (int)remaining;
                    int space = 0;
                    int slot = charac_add_item(user, (int)item_id, chunk, 6, &space, 0);
                    if (slot < 0) return snprintf(result, capacity, "full %d %u\n", delivered, item_id);
                    charac_send_item_list(user, 1, space, slot);
                    remaining -= (unsigned int)chunk;
                    delivered++;
                }
            } else {
                while (remaining > 0) {
                    int space = 0;
                    int slot = charac_add_item(user, (int)item_id, 1, 6, &space, 0);
                    if (slot < 0) return snprintf(result, capacity, "full %d %u\n", delivered, item_id);
                    charac_send_item_list(user, 1, space, slot);
                    remaining--;
                    delivered++;
                }
            }
        }
        return snprintf(result, capacity, "delivered %d\n", delivered);
    }

    if (action == 3) {
        void *inven = charac_inven_w(user);
        int gained;
        if (!inven) return snprintf(result, capacity, "not-ready\n");
        gained = charac_gain_money(inven, (int)arg1, 16, 1, 0);
        charac_send_item_list(user, 1, 0, 0);
        return snprintf(result, capacity, "gold %d\n", gained);
    }

    {
        void *dm = charac_data_manager();
        unsigned int now_sec = charac_get_cur_sec((void *)(uintptr_t)CHARAC_SYSTEM_TIME_ADDR);
        struct charac_effect_vec *vec;
        charac_clear_useless_effect(user, now_sec);
        vec = (struct charac_effect_vec *)charac_effect_item_list(user);
        for (i = 0; i < count; i++) {
            unsigned int item_id = pair_a[i];
            unsigned int dur_sec = pair_b[i];
            void *item = charac_find_item(dm, (int)item_id);
            charac_process_effect_item(user, item, item_id, now_sec);
            if (vec && vec->begin && vec->end >= vec->begin) {
                struct charac_effect_entry *p = vec->end;
                while (p > vec->begin) {
                    --p;
                    if (p->item_id == item_id) {
                        p->end_time = now_sec + dur_sec;
                        break;
                    }
                }
            }
            charac_process_special_effect(user, item_id);
        }
        charac_update_effect_item_info(user, now_sec);
        charac_send_effect_item_info(user, now_sec);
        return snprintf(result, capacity, "buffed %u\n", count);
    }
}

static void process_character_requests(void) {
    char directory[MAX_PATH_SIZE];
    DIR *dir;
    struct dirent *entry;
    int processed = 0;
    if (!charac_supported()) return;
    charac_custom_tick();
    if (snprintf(directory, sizeof(directory), "%s/characters", mail_dir) >= (int)sizeof(directory)) return;
    mkdir(directory, 0700);
    {
        char ready[MAX_PATH_SIZE];
        if (snprintf(ready, sizeof(ready), "%s/ready-%ld", directory, (long)getpid()) < (int)sizeof(ready)) {
            int ready_fd = open(ready, O_WRONLY | O_CREAT | O_TRUNC | O_NOFOLLOW, 0600);
            if (ready_fd >= 0) close(ready_fd);
        }
    }
    dir = opendir(directory);
    if (!dir) return;
    while (processed < 4 && (entry = readdir(dir)) != NULL) {
        char path[MAX_PATH_SIZE], claimed[MAX_PATH_SIZE], done[MAX_PATH_SIZE], temp[MAX_PATH_SIZE];
        char payload[2048], result[512];
        int fd, length, size;
        if (!request_name(entry->d_name)) continue;
        if (snprintf(path, sizeof(path), "%s/%s", directory, entry->d_name) >= (int)sizeof(path)
            || snprintf(claimed, sizeof(claimed), "%s/%.*s.work", directory, 32, entry->d_name) >= (int)sizeof(claimed)
            || snprintf(done, sizeof(done), "%s/%.*s.done", directory, 32, entry->d_name) >= (int)sizeof(done)
            || snprintf(temp, sizeof(temp), "%s/%.*s.result.%ld", directory, 32, entry->d_name, (long)getpid()) >= (int)sizeof(temp)) continue;
        fd = open(path, O_RDONLY | O_NOFOLLOW);
        if (fd < 0) continue;
        length = (int)read(fd, payload, sizeof(payload) - 1);
        close(fd);
        if (length <= 0 || length >= (int)sizeof(payload) - 1) continue;
        payload[length] = '\0';
        if (access(done, F_OK) == 0) { unlink(path); continue; }
        size = character_execute(payload, result, sizeof(result), 0);
        if (size == 0) continue;
        if (size < 0) { unlink(path); continue; }
        if (rename(path, claimed) != 0) continue;
        size = character_execute(payload, result, sizeof(result), 1);
        if (size <= 0) size = snprintf(result, sizeof(result), "not-ready\n");
        fd = open(temp, O_WRONLY | O_CREAT | O_EXCL | O_NOFOLLOW, 0600);
        if (fd >= 0) {
            if (write(fd, result, (size_t)size) == size) rename(temp, done);
            else unlink(temp);
            close(fd);
        }
        unlink(claimed);
        processed++;
    }
    closedir(dir);
}
