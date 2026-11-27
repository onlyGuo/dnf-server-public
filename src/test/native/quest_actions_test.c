#define DNF_MAIL_TEST
#include "../../../deploy/integrated/online-mail/mail_notify.c"
#define DNF_QUEST_TEST
static unsigned int server_group = 3;
static const char *mail_dir;
#include "../../../deploy/integrated/online-mail/quest_actions.h"
#include <assert.h>
#include <string.h>

static int state[0x7600 / 4];
static int saves, packets, stage, strict_pkt = 1;
static unsigned char quest_obj_epic[256], quest_obj_common[256], quest_obj_daily[256];
static unsigned char cleared_flags[1000];
static int user_state = 3, clear_list_sent, quest_info_sent, on_clear_calls;

static void *manager_stub(void) { return state; }
static void *user_stub(void *manager, unsigned int account) { assert(manager == state); return account == 2 ? state : NULL; }
static unsigned int character_stub(void *user) { assert(user == state); return 1; }
static void *read_stub(void *user) { assert(user == state); return state; }
static void *write_stub(void *user) { saves++; return read_stub(user); }
static void init_stub(void *packet) { (void)packet; stage = 1; }
static void header_stub(void *packet, int type, int id) { (void)packet; if (strict_pkt) assert(stage++ == 1 && type == 1 && id == 35); }
static void byte_stub(void *packet, int value) { (void)packet; if (strict_pkt) assert(stage++ == 2 && value == 1); }
static void short_stub(void *packet, int value) { (void)packet; if (strict_pkt) assert(stage++ == 3 && value == 101); }
static void int_stub(void *packet, int value) { (void)packet; if (strict_pkt) assert(stage++ == 4 && value == 0); }
static void finalize_stub(void *packet, int value) { (void)packet; if (strict_pkt) assert(stage++ == 5 && value == 1); }
static void send_stub(void *user, void *packet) { (void)packet; assert(user == state); if (strict_pkt) assert(stage++ == 6); packets++; }
static void free_stub(void *packet) { (void)packet; if (strict_pkt) assert(stage++ == 7); }

static int qstate_stub(void *user) { (void)user; return user_state; }
static void *qdm_stub(void) { return state; }
static void *qfind_stub(void *dm, int qid) {
    (void)dm;
    if (qid == 7 || qid == 8) return quest_obj_epic;
    if (qid == 1016) return quest_obj_common;
    if (qid == 900) return quest_obj_daily;
    return NULL;
}
static unsigned char is_cleared_stub(void *clear, unsigned int qid) { (void)clear; return qid < 1000 ? cleared_flags[qid] : 0; }
static void sel_param_stub(void *param, void *user) { (void)param; (void)user; }
static unsigned char acceptable_stub(void *q, void *clear, void *param) {
    (void)clear; (void)param;
    return q != quest_obj_daily ? 1 : 0;
}
static void qaction_stub(void *user, int op, int qid, int sel, int mult) {
    (void)user; (void)sel; (void)mult;
    if (op == 0x21) {
        for (int i = 0; i < QUEST_SLOTS; i++) {
            int *ids = (int *)((char *)state + QUEST_IDS_OFFSET);
            if (ids[i] == 0) { ids[i] = qid; ((int *)((char *)state + QUEST_TRIGGERS_OFFSET))[i] = 1; break; }
        }
    } else if (op == 0x24 && qid == 7) {
        for (int i = 0; i < QUEST_SLOTS; i++) {
            int *ids = (int *)((char *)state + QUEST_IDS_OFFSET);
            if (ids[i] == qid) { ids[i] = 0; ((int *)((char *)state + QUEST_TRIGGERS_OFFSET))[i] = 0; }
        }
        cleared_flags[7] = 1;
    }
    /* qid == 8 simulates quest_reward declining so finish_quest fallback runs. */
}
static int qfinish_stub(void *quests, int qid) {
    for (int i = 0; i < QUEST_SLOTS; i++) {
        int *ids = (int *)((char *)quests + QUEST_IDS_OFFSET);
        if (ids[i] == qid) { ids[i] = 0; ((int *)((char *)quests + QUEST_TRIGGERS_OFFSET))[i] = 0; }
    }
    if (qid < 1000) cleared_flags[qid] = 1;
    return 0;
}
static void on_clear_stub(void *user, int qid, int npc) { (void)user; (void)qid; (void)npc; on_clear_calls++; }
static void send_clear_list_stub(void *user) { (void)user; clear_list_sent++; }
static void get_qinfo_stub(void *quests, void *packet) { (void)quests; (void)packet; quest_info_sent++; }

int main(void) {
    char request[8192], result[2048];
    unsigned long expiry = (unsigned long)time(NULL) + 30;
    int length, i;
    *(int *)(quest_obj_epic + QUEST_GRADE_OFFSET) = QUEST_GRADE_EPIC;
    *(int *)(quest_obj_common + QUEST_GRADE_OFFSET) = QUEST_GRADE_COMMON_UNIQUE;
    *(int *)(quest_obj_daily + QUEST_GRADE_OFFSET) = 8;

    quest_manager = manager_stub; quest_user = user_stub; quest_character = character_stub;
    quest_read = read_stub; quest_write = write_stub;
    quest_packet_init = init_stub; quest_packet_header = header_stub; quest_packet_byte = byte_stub;
    quest_packet_short = short_stub; quest_packet_int = int_stub; quest_packet_finalize = finalize_stub;
    quest_packet_send = send_stub; quest_packet_free = free_stub;
    quest_get_state = qstate_stub; quest_data_manager = qdm_stub; quest_find = qfind_stub;
    quest_is_cleared = is_cleared_stub; quest_select_param_init = sel_param_stub;
    quest_check_acceptable = acceptable_stub; quest_action_fn = qaction_stub;
    quest_finish_fn = qfinish_stub; quest_on_clear_fn = on_clear_stub;
    quest_send_clear_list = send_clear_list_stub; quest_get_quest_info = get_qinfo_stub;

    state[QUEST_IDS_OFFSET / 4] = 101; state[QUEST_TRIGGERS_OFFSET / 4] = 5;
    snprintf(request, sizeof(request), "3 2 1 %lu 0 0\n", expiry);
    assert(quest_execute(request, result, sizeof(result), 1) > 0);
    assert(strncmp(result, "snapshot 101 5 0 0", 18) == 0);
    assert(saves == 0 && packets == 0);
    snprintf(request, sizeof(request), "3 9 1 %lu 0 0\n", expiry);
    assert(quest_execute(request, result, sizeof(result), 1) == 0);
    snprintf(request, sizeof(request), "3 2 7 %lu 0 0\n", expiry);
    assert(quest_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "other-character\n") == 0);
    length = snprintf(request, sizeof(request), "3 2 1 %lu 1 1", expiry);
    for (i = 0; i < QUEST_SLOTS; i++) length += snprintf(request + length, sizeof(request) - length, " %d %d", i == 0 ? 101 : 0, i == 0 ? 5 : 0);
    snprintf(request + length, sizeof(request) - length, " 101\n");
    assert(quest_execute(request, result, sizeof(result), 0) > 0 && strcmp(result, "completed\n") == 0);
    assert(saves == 0 && state[QUEST_TRIGGERS_OFFSET / 4] == 5);
    state[QUEST_TRIGGERS_OFFSET / 4] = 6;
    assert(quest_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "changed\n") == 0);
    assert(saves == 0 && packets == 0);
    state[QUEST_TRIGGERS_OFFSET / 4] = 5;
    assert(quest_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "completed\n") == 0);
    assert(saves == 1 && packets == 1 && state[QUEST_TRIGGERS_OFFSET / 4] == 0);
    assert(quest_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "changed\n") == 0);
    assert(saves == 1 && packets == 1);
    snprintf(request, sizeof(request), "3 2 1 1 0 0\n");
    assert(quest_execute(request, result, sizeof(result), 1) > 0 && strcmp(result, "expired\n") == 0);
    assert(quest_execute("3 2 1 99999999999 0 0\n", result, sizeof(result), 1) == -1);

    /* Action 2: query acceptable normal/epic quests (900 daily must be filtered out). */
    strict_pkt = 0;
    state[QUEST_IDS_OFFSET / 4] = 0; state[QUEST_TRIGGERS_OFFSET / 4] = 0;
    snprintf(request, sizeof(request), "3 2 1 %lu 2 4 7 8 900 1016\n", expiry);
    assert(quest_execute(request, result, sizeof(result), 1) > 0);
    assert(strcmp(result, "acceptable 3 7 8 1016\n") == 0);

    /* Action 3: accept normal/epic quests (daily 900 rejected). */
    snprintf(request, sizeof(request), "3 2 1 %lu 3 3 7 8 900\n", expiry);
    assert(quest_execute(request, result, sizeof(result), 1) > 0);
    assert(strcmp(result, "accepted 2 7 8\n") == 0);

    /* Action 4: complete + clear (7 via quest_action 0x24, 8 via finish_quest fallback). */
    snprintf(request, sizeof(request), "3 2 1 %lu 4 2 7 8\n", expiry);
    assert(quest_execute(request, result, sizeof(result), 1) > 0);
    assert(strcmp(result, "cleared 2 7 8\n") == 0);
    assert(cleared_flags[7] == 1 && cleared_flags[8] == 1 && on_clear_calls == 1);
    assert(clear_list_sent == 1 && quest_info_sent == 1);
    return 0;
}
