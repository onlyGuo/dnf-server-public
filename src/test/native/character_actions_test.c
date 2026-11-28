#define DNF_MAIL_TEST
#include "../../../deploy/integrated/online-mail/mail_notify.c"
#define DNF_CHARACTER_TEST
static unsigned int server_group = 3;
static const char *mail_dir;
#include "../../../deploy/integrated/online-mail/character_actions.h"
#include <assert.h>
#include <string.h>

static int user_state = 3;
static int cur_level = 10;
static int cur_exp = 135412;
static int pvp_buf[32];
static int noti_count, quest_packets, pvp_packets, max_level_calls;
static int last_noti_target, last_noti_type;
static unsigned char stack_item_buf[0x300];
static unsigned char nonstack_item_buf[0x100];
static int added_items[16][2];
static int added_count, updated_lists, last_gold_added, last_gold_space = -1;
static struct charac_effect_entry effect_entries[16];
static struct charac_effect_vec effect_vec = { effect_entries, effect_entries };
static int clear_effect_calls, update_effect_calls, send_effect_calls, special_effect_calls;
static int trade_punish_type, trade_punish_over30 = 1, punish_cancel_packets, kick_calls, last_kick_sig;
static int exp_affect_ok = 1, exp_affect_flag, exp_affect_calls, luck_point = 5045, luck_save_calls;
static float exp_affect_ratio;

static unsigned char is_exp_affect_stub(void *item) { return (item == stack_item_buf && exp_affect_ok) ? 1 : 0; }
static void set_exp_affect_stub(void *user, int flag, float ratio) { (void)user; exp_affect_flag = flag; exp_affect_ratio = ratio; exp_affect_calls++; }
static int get_luck_stub(void *user) { (void)user; return luck_point; }
static void set_luck_stub(void *user, int value) { (void)user; luck_point = value; }
static void enable_save_stub(void *user) { (void)user; luck_save_calls++; }

static void *find_item_stub(void *dm, int id) {
    (void)dm;
    if (id == 3037 || id == 2600561 || id == 7377) return stack_item_buf;
    if (id == 50001) return nonstack_item_buf;
    return NULL;
}
static unsigned char is_stack_stub(void *item) { return item == stack_item_buf ? 1 : 0; }
static int stack_limit_stub(void *item) { (void)item; return 100; }
static int add_item_stub(void *user, int item_id, int count, int reason, int *space, int upg) {
    (void)user; (void)reason; (void)upg;
    if (added_count >= 3) return -1;
    added_items[added_count][0] = item_id;
    added_items[added_count][1] = count;
    *space = 0;
    return added_count++;
}
static int send_item_list_stub(void *user, int target, int space, int slot) {
    (void)user; (void)target; (void)slot;
    updated_lists++;
    if (slot == 0 && target == 1 && space == 0) last_gold_space = space;
    return 1;
}
static void *inven_w_stub(void *user) { (void)user; return pvp_buf; }
static int gain_money_stub(void *inven, int amount, int reason, int notify, int param) {
    (void)inven; (void)reason; (void)notify; (void)param;
    last_gold_added += amount;
    return amount;
}
static unsigned int cur_sec_stub(void *st) { (void)st; return 1000000U; }
static void process_effect_stub(void *user, void *item, unsigned int item_id, unsigned int now_sec) {
    (void)user; (void)item;
    for (struct charac_effect_entry *p = effect_vec.begin; p < effect_vec.end; p++) {
        if (p->item_id == item_id) { p->end_time = now_sec + 60; return; }
    }
    effect_vec.end->item_id = item_id;
    effect_vec.end->end_time = now_sec + 60;
    effect_vec.end++;
}
static void *effect_list_stub(void *user) { (void)user; return &effect_vec; }
static void clear_effect_stub(void *user, unsigned int sec) { (void)user; (void)sec; clear_effect_calls++; }
static void update_effect_stub(void *user, unsigned int sec) { (void)user; (void)sec; update_effect_calls++; }
static void special_effect_stub(void *user, unsigned int id) { (void)user; (void)id; special_effect_calls++; }
static unsigned char send_effect_stub(void *user, unsigned int sec) { (void)user; (void)sec; send_effect_calls++; return 1; }

static void pheader_stub(void *packet, int type, int id) { (void)packet; if (type == 0 && id == 0x13f) punish_cancel_packets++; }
static void pshort_stub(void *packet, int v) { (void)packet; (void)v; }
static void pfinalize_stub(void *packet, int v) { (void)packet; (void)v; }
static void set_punish_stub(void *user, int mask) { (void)user; trade_punish_type |= mask; }
static void del_punish_stub(void *user, int mask) { (void)user; trade_punish_type &= ~mask; }
static int get_punish_stub(void *user) { (void)user; return trade_punish_type; }
static void set_over30_stub(void *user, int flag) { (void)user; trade_punish_over30 = flag; }
static void disconn_stub(void *user, int sig, int flag, int param) { (void)user; (void)flag; (void)param; kick_calls++; last_kick_sig = sig; }

static void *mgr_stub(void) { return &user_state; }
static void *usr_stub(void *manager, unsigned int account) { (void)manager; return account == 2 ? &user_state : NULL; }
static unsigned int char_stub(void *user) { (void)user; return 1; }
static int state_stub(void *user) { (void)user; return user_state; }
static int get_lvl_stub(void *user) { (void)user; return cur_level; }
static int set_lvl_stub(void *user, int level) { (void)user; cur_level = level; return 1; }
static void *dm_stub(void) { return &cur_level; }
static int dm_exp_stub(void *dm, int level) { (void)dm; return level == 70 ? 320829378 : 0; }
static void set_exp_stub(void *user, int exp) { (void)user; cur_exp = exp; }
static void calc_max_stub(void *user) { (void)user; max_level_calls++; }
static int noti_stub(void *user, int target, int type, int arg) {
    (void)user; (void)arg;
    last_noti_target = target;
    last_noti_type = type;
    noti_count++;
    return 1;
}
static void *qread_stub(void *user) { (void)user; return &user_state; }
static void qinfo_stub(void *quests, void *packet) { (void)quests; (void)packet; }
static void pinit_stub(void *packet) { (void)packet; }
static void psend_stub(void *user, void *packet) { (void)user; (void)packet; quest_packets++; }
static void pfree_stub(void *packet) { (void)packet; }
static void *pvp_w_stub(void *user) { (void)user; return pvp_buf; }
static void pvp_send_stub(void *user) { (void)user; pvp_packets++; }

int main(void) {
    char request[2048], result[512];
    unsigned long expiry = (unsigned long)time(NULL) + 30;

    stack_item_buf[CHARAC_STACKABLE_HAS_STAT_DURATION_OFFSET] = 1;
    charac_manager = mgr_stub; charac_user = usr_stub; charac_character = char_stub;
    charac_get_state = state_stub; charac_get_level = get_lvl_stub; charac_set_level = set_lvl_stub;
    charac_data_manager = dm_stub; charac_get_level_exp = dm_exp_stub; charac_set_exp = set_exp_stub;
    charac_calc_max_level = calc_max_stub; charac_send_noti = noti_stub;
    charac_quest_read = qread_stub; charac_get_quest_info = qinfo_stub;
    charac_packet_init = pinit_stub; charac_packet_send = psend_stub; charac_packet_free = pfree_stub;
    charac_pvp_result_w = pvp_w_stub; charac_send_pvp_record = pvp_send_stub;
    charac_find_item = find_item_stub; charac_is_stackable = is_stack_stub;
    charac_stackable_limit = stack_limit_stub; charac_add_item = add_item_stub;
    charac_send_item_list = send_item_list_stub; charac_inven_w = inven_w_stub;
    charac_gain_money = gain_money_stub; charac_get_cur_sec = cur_sec_stub;
    charac_process_effect_item = process_effect_stub; charac_effect_item_list = effect_list_stub;
    charac_clear_useless_effect = clear_effect_stub; charac_update_effect_item_info = update_effect_stub;
    charac_process_special_effect = special_effect_stub; charac_send_effect_item_info = send_effect_stub;
    charac_packet_header = pheader_stub; charac_packet_short = pshort_stub; charac_packet_finalize = pfinalize_stub;
    charac_set_trade_punish_type = set_punish_stub; charac_del_trade_punish_type = del_punish_stub;
    charac_get_trade_punish_type = get_punish_stub; charac_set_trade_punish_over30 = set_over30_stub;
    charac_disconn_sig = disconn_stub;
    charac_is_exp_affect = is_exp_affect_stub; charac_set_exp_affect = set_exp_affect_stub;
    charac_get_luck = get_luck_stub; charac_set_luck = set_luck_stub; charac_enable_save_stat = enable_save_stub;

    snprintf(request, sizeof(request), "3 2 1 %lu 0 70 320829378\n", expiry);
    assert(character_execute(request, result, sizeof(result), 0) > 0 && strcmp(result, "ready\n") == 0);
    assert(cur_level == 10 && noti_count == 0);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "updated\n") == 0);
    assert(cur_level == 70 && cur_exp == 320829378 && max_level_calls == 1 && noti_count == 3 && quest_packets == 1);

    snprintf(request, sizeof(request), "3 2 1 %lu 1 12 315001\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "updated\n") == 0);
    assert(pvp_buf[CHARAC_PVP_GRADE_OFFSET / 4] == 12 && pvp_buf[CHARAC_PVP_POINT_OFFSET / 4] == 315001);
    assert(pvp_packets == 1);

    snprintf(request, sizeof(request), "3 2 1 %lu 2 2 3037 150 50001 1\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "delivered 3\n") == 0);
    assert(added_count == 3 && added_items[0][1] == 100 && added_items[1][1] == 50 && added_items[2][0] == 50001);
    assert(updated_lists == 3);

    snprintf(request, sizeof(request), "3 2 1 %lu 2 1 3037 1\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "full 0 3037\n") == 0);

    snprintf(request, sizeof(request), "3 2 1 %lu 3 30000 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "gold 30000\n") == 0);
    assert(last_gold_added == 30000 && last_gold_space == 0);

    snprintf(request, sizeof(request), "3 2 1 %lu 4 2 2600561 1800 7377 3600\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "buffed 2\n") == 0);
    assert(effect_vec.end - effect_vec.begin == 2);
    assert(effect_entries[0].item_id == 2600561 && effect_entries[0].end_time == 1001800U);
    assert(effect_entries[1].item_id == 7377 && effect_entries[1].end_time == 1003600U);
    assert(clear_effect_calls == 1 && update_effect_calls == 1 && send_effect_calls == 1 && special_effect_calls == 2);

    snprintf(request, sizeof(request), "3 2 1 %lu 4 1 50001 60\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "invalid-buff 50001\n") == 0);

    /* Custom exp buff: carrier item is kept in the effect list while the ratio is overridden. */
    snprintf(request, sizeof(request), "3 2 1 %lu 6 1 7377 3600 4000\n", expiry);
    assert(character_execute(request, result, sizeof(result), 0) > 0 && strcmp(result, "ready\n") == 0);
    assert(exp_affect_calls == 0);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "custom-exp 4000\n") == 0);
    assert(exp_affect_calls == 1 && exp_affect_flag == 1 && exp_affect_ratio > 3.99f && exp_affect_ratio < 4.01f);
    assert(effect_vec.end - effect_vec.begin == 2 && effect_entries[1].item_id == 7377 && effect_entries[1].end_time == 1003600U);
    assert(special_effect_calls == 3 && update_effect_calls == 2 && send_effect_calls == 2);
    exp_affect_ok = 0;
    snprintf(request, sizeof(request), "3 2 1 %lu 6 1 7377 3600 4000\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "invalid-buff 7377\n") == 0);
    exp_affect_ok = 1;
    snprintf(request, sizeof(request), "3 2 1 %lu 6 1 7377 3600 50\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) == -1);
    snprintf(request, sizeof(request), "3 2 1 %lu 6 1 7377 0 4000\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) == -1);
    snprintf(request, sizeof(request), "3 2 1 %lu 6 3 1 1 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) == -1);

    /* Custom luck buff: floor is applied, maintained after deductions and the original restored on expiry. */
    snprintf(request, sizeof(request), "3 2 1 %lu 6 2 25000 1800 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "custom-luck 25000\n") == 0);
    assert(luck_point == 25000 && luck_save_calls == 1 && charac_luck_count == 1 && charac_luck_buffs[0].original == 5045);
    luck_point = 18000;
    charac_luck_last_tick = 0;
    charac_custom_tick();
    assert(luck_point == 25000 && luck_save_calls == 2);
    snprintf(request, sizeof(request), "3 2 1 %lu 6 2 30000 600 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "custom-luck 30000\n") == 0);
    assert(charac_luck_count == 1 && charac_luck_buffs[0].floor == 30000 && charac_luck_buffs[0].original == 5045);
    charac_luck_buffs[0].expires = (unsigned long)time(NULL) - 1;
    charac_luck_last_tick = 0;
    charac_custom_tick();
    assert(luck_point == 5045 && charac_luck_count == 0);
    snprintf(request, sizeof(request), "3 2 1 %lu 6 2 100000 60 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) == -1);
    snprintf(request, sizeof(request), "3 2 1 %lu 6 2 7000 0 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "custom-luck 7000\n") == 0);
    assert(charac_luck_count == 0 && luck_point == 7000);
    luck_point = 5045;

    user_state = 2;
    snprintf(request, sizeof(request), "3 2 0 %lu 5 1 33\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "punish-set 33\n") == 0);
    assert(trade_punish_type == 33);
    snprintf(request, sizeof(request), "3 2 0 %lu 5 0 0\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "punish-cleared 33\n") == 0);
    assert(trade_punish_type == 0 && trade_punish_over30 == 0 && punish_cancel_packets == 1);
    snprintf(request, sizeof(request), "3 2 0 %lu 5 2 46\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "kicked\n") == 0);
    assert(kick_calls == 1 && last_kick_sig == 46);

    user_state = 1;
    snprintf(request, sizeof(request), "3 2 1 %lu 4 1 50001 60\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "not-ready\n") == 0);
    snprintf(request, sizeof(request), "3 2 9 %lu 1 12 315001\n", expiry);
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "other-character\n") == 0);
    snprintf(request, sizeof(request), "3 2 1 1 0 70 320829378\n");
    assert(character_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "expired\n") == 0);
    return 0;
}
