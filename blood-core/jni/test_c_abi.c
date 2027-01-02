#include <assert.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "malnote_core.h"

static void call_ok(const char *req, const char *expect_substr) {
    uint8_t small[4];
    int32_t r0 = malnote_dispatch_json((const uint8_t *)req, strlen(req), small, sizeof(small));
    assert(r0 < -1 || r0 >= 0);
    size_t cap = (r0 < -1) ? (size_t)(-r0) : 4096;
    uint8_t *buf = (uint8_t *)malloc(cap + 1);
    assert(buf != NULL);
    int32_t r1 = malnote_dispatch_json((const uint8_t *)req, strlen(req), buf, cap);
    assert(r1 >= 0);
    buf[r1] = '\0';
    if (strstr((const char *)buf, expect_substr) == NULL) {
        fprintf(stderr, "FAIL req=%s\n  got=%s\n  expect=%s\n", req, (const char *)buf, expect_substr);
        exit(1);
    }
    free(buf);
}

static void call_once_ok(const char *req, const char *expect_substr) {
    size_t cap = 65536;
    uint8_t *buf = (uint8_t *)malloc(cap + 1);
    assert(buf != NULL);
    int32_t r = malnote_dispatch_json((const uint8_t *)req, strlen(req), buf, cap);
    assert(r >= 0);
    buf[r] = '\0';
    if (strstr((const char *)buf, expect_substr) == NULL) {
        fprintf(stderr, "FAIL req=%s\n  got=%s\n  expect=%s\n", req, (const char *)buf, expect_substr);
        exit(1);
    }
    free(buf);
}

int main(void) {
    blood_thread_enter();

    assert(malnote_core_version() == 20800);
    assert(malnote_time_of_day_from_hour(-1) == 3);
    assert(malnote_time_of_day_from_hour(10) == 1);
    double d = malnote_haversine_meters(37.4980, 127.0276, 37.4990, 127.0276);
    assert(d > 105.0 && d < 118.0);
    assert(malnote_validate_apk(512, 0) == 0);
    assert(malnote_validate_apk(20000, 20000) == 1);
    assert(malnote_compute_rate(4096, 2000) == 2048);

    call_ok("{\"op\":\"format_ms\",\"ms\":3725000}", "\"1:02:05\"");
    call_ok("{\"op\":\"format_storage_mb\",\"bytes\":524288}", "\"512 KB\"");
    call_ok("{\"op\":\"extract_semver\",\"raw\":\"v2.0.0-debug\"}", "\"2.0.0\"");
    call_ok("{\"op\":\"compare_semver\",\"a\":\"2.0.0\",\"b\":\"1.0.0\"}", "\"cmp\":1");
    call_ok("{\"op\":\"format_progress_label\",\"downloaded\":8388608,\"total\":16777216,\"rate\":2097152}", "50%");
    call_ok("{\"op\":\"strip_audio_extension\",\"fileName\":\"통화 녹음 김철수.m4a\"}", "통화 녹음 김철수");
    call_ok("{\"op\":\"parse_filename_date\",\"fileName\":\"REC_20261105-091500.wav\",\"tzOffsetMin\":540}", "\"millis\":");
    call_ok("{\"op\":\"derive_auto_title\",\"transcript\":\"오늘 병원 예약. 다음주 월요일\",\"fallback\":\"기본\"}", "오늘 병원 예약");
    call_ok("{\"op\":\"build_segments\",\"tokens\":[\"▁안녕\",\"하세요\"],\"timestamps\":[0.1,0.3],\"chunkOffsetMs\":10000}", "안녕하세요");
    call_ok("{\"op\":\"match_place_alias\",\"lat\":37.49835,\"lon\":127.0276,\"aliases\":[{\"id\":1,\"label\":\"집\",\"latitude\":37.4980,\"longitude\":127.0276,\"radiusMeters\":150},{\"id\":2,\"label\":\"카페\",\"latitude\":37.4984,\"longitude\":127.0276,\"radiusMeters\":150}]}", "\"index\":1");
    call_ok("{\"op\":\"filter_notes\",\"notes\":[{\"id\":1,\"title\":\"병원 메모\",\"createdAtMillis\":1000,\"durationMs\":1000,\"timeOfDay\":1,\"placeLabel\":\"병원\",\"transcriptText\":\"예방접종\"},{\"id\":2,\"title\":\"집 메모\",\"createdAtMillis\":2000,\"durationMs\":1000,\"timeOfDay\":3,\"placeLabel\":\"집\",\"transcriptText\":\"우유\"}],\"filter\":{\"query\":\"예방접종\"}}", "\"ids\":[1]");
    call_ok("{\"op\":\"compute_day_counts\",\"notes\":[{\"id\":1,\"createdAtMillis\":1796432400000,\"title\":\"\",\"durationMs\":0,\"timeOfDay\":1,\"placeLabel\":\"\",\"transcriptText\":\"\"}],\"year\":2026,\"month\":12,\"tzOffsetMin\":540}", "\"counts\":{\"5\":1}");
    call_ok("{\"op\":\"summarize_places\",\"notes\":[{\"id\":1,\"createdAtMillis\":1000,\"title\":\"\",\"durationMs\":0,\"timeOfDay\":1,\"placeLabel\":\"집\",\"transcriptText\":\"\"},{\"id\":2,\"createdAtMillis\":2000,\"title\":\"\",\"durationMs\":0,\"timeOfDay\":1,\"placeLabel\":\"\",\"transcriptText\":\"\"}]}", "장소 미지정");

    // Silence chunker test
    call_ok("{\"op\":\"find_split_points\",\"frameRms\":[0.2,0.2,0.01,0.2,0.2,0.2],\"frameMs\":1000,\"minChunkMs\":1000,\"maxChunkMs\":3000}", "\"splits\":[2,5]");

    // Blood bsqlite end-to-end CRUD smoke test (single-shot for mutating ops)
    remove("/tmp/test_malnote.db");
    call_once_ok("{\"op\":\"db_init\",\"dbPath\":\"/tmp/test_malnote.db\"}", "\"ok\":true");
    call_once_ok("{\"op\":\"db_save_note\",\"dbPath\":\"/tmp/test_malnote.db\",\"note\":{\"title\":\"블러드DB 테스트\",\"createdAtMillis\":1796432400000,\"durationMs\":5000,\"timeOfDay\":\"MORNING\",\"placeLabel\":\"병원\",\"latitude\":37.5,\"longitude\":127.0,\"audioPath\":\"/tmp/x.m4a\",\"transcriptText\":\"\",\"source\":\"RECORDED\"},\"segments\":[{\"startMs\":0,\"endMs\":2000,\"text\":\"첫 문장\"},{\"startMs\":2500,\"endMs\":5000,\"text\":\"둘째 문장\"}]}", "\"id\":1");
    call_ok("{\"op\":\"db_list_all\",\"dbPath\":\"/tmp/test_malnote.db\"}", "첫 문장 둘째 문장");
    call_ok("{\"op\":\"db_list_segments\",\"dbPath\":\"/tmp/test_malnote.db\",\"noteId\":1}", "첫 문장");
    call_once_ok("{\"op\":\"db_update_segment_text\",\"dbPath\":\"/tmp/test_malnote.db\",\"segmentId\":1,\"text\":\"수정됨\"}", "\"ok\":true");
    call_ok("{\"op\":\"db_list_all\",\"dbPath\":\"/tmp/test_malnote.db\"}", "수정됨 둘째 문장");
    call_once_ok("{\"op\":\"db_upsert_place_alias\",\"dbPath\":\"/tmp/test_malnote.db\",\"label\":\"집\",\"latitude\":37.5,\"longitude\":127.0,\"radiusMeters\":150}", "\"id\":1");
    call_once_ok("{\"op\":\"db_delete_note\",\"dbPath\":\"/tmp/test_malnote.db\",\"noteId\":1}", "/tmp/x.m4a");
    call_ok("{\"op\":\"db_list_segments\",\"dbPath\":\"/tmp/test_malnote.db\",\"noteId\":1}", "\"segments\":[]");
    remove("/tmp/test_malnote.db");

    // Speaker attribution test
    call_ok("{\"op\":\"assign_speakers\",\"segments\":[{\"startMs\":0,\"endMs\":2000,\"text\":\"안녕하세요\"},{\"startMs\":2200,\"endMs\":4000,\"text\":\"반갑습니다\"}],\"turns\":[{\"startMs\":0,\"endMs\":2100,\"speaker\":5},{\"startMs\":2150,\"endMs\":4100,\"speaker\":1}]}", "[화자 2] 반갑습니다");
    call_ok("{\"op\":\"merge_speaker_turns\",\"turns\":[{\"startMs\":0,\"endMs\":1000,\"speaker\":9},{\"startMs\":1300,\"endMs\":2500,\"speaker\":9},{\"startMs\":3000,\"endMs\":4500,\"speaker\":3}],\"maxGapMs\":600,\"maxTurnMs\":25000,\"minTurnMs\":250}", "\"endMs\":2500,\"speaker\":1");

    // Blood summary core & fact firewall smoke tests
    call_ok("{\"op\":\"summary_extract_title\",\"summary\":\"제목: 예산 리뷰\\n\\n## 대화 요약\"}", "\"예산 리뷰\"");
    call_ok("{\"op\":\"summary_build_prompt\",\"mode\":0,\"text\":\"테스트 원문\",\"index\":1,\"total\":1}", "예시 원문:");
    call_ok("{\"op\":\"summary_split\",\"transcript\":\"가나다라마바사\\n아자차카타파하\",\"maxChars\":64}", "\"chunks\":");
    call_ok("{\"op\":\"summary_verify_grounding\",\"transcript\":\"오늘 김치찌개 먹음\",\"summary\":\"## 대화 요약\\n- 김치찌개 먹음\\n\\n## 확인된 일정·할 일\\n- 2027년 5월 김대리 보고\"}", "- 없음");

    // Verify malformed JSON returns -1 cleanly
    uint8_t out[64];
    const char *bad = "{not json";
    assert(malnote_dispatch_json((const uint8_t *)bad, strlen(bad), out, sizeof(out)) == -1);
    const char *unknown = "{\"op\":\"no_such_op\"}";
    assert(malnote_dispatch_json((const uint8_t *)unknown, strlen(unknown), out, sizeof(out)) == -1);

    printf("ALL C-ABI SMOKE TESTS PASSED (distance=%.2fm)\n", d);
    return 0;
}
