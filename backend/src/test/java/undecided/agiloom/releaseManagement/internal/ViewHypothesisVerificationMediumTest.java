package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerificationStatus;
import undecided.agiloom.releaseManagement.spi.HypothesisVerified;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証の参照（UC-AD-014）の統合テスト。
 *
 * <p>releases に保存した計画と hypothesis_verifications に保存した仮説検証を、参照 API（一覧・詳細）から実 DB を通して確かめる。
 * 参照は UC-AD-014 の関連アクター（ACT-01・ACT-02・ACT-05）の全員に許すため、計画は productDiscovery に存在しないプロダクト ID
 * （PO も開発者もいない）で作り、操作者を指定せずに参照できることを確かめる。参照は状態を変えず、イベントも発行しない（UC-AD-014
 * 関連イベント「-」）ため、参照の前後で行の状態・version・更新日時が変わらないことと、EVT-AD-009 が発行されないことも確かめる。
 *
 * <p>一覧は全件を返すため、ほかのテストが残した行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ViewHypothesisVerificationMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("仮説検証の参照の統合テスト（UC-AD-014）")
class ViewHypothesisVerificationMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    HypothesisVerifiedEventRecorder hypothesisVerifiedEventRecorder() {
      return new HypothesisVerifiedEventRecorder();
    }
  }

  static class HypothesisVerifiedEventRecorder {
    @EventListener
    void on(HypothesisVerified event) {
      RECORDED_EVENTS.add(event);
    }
  }

  // productDiscovery に存在しないプロダクト ID。参照がプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId PRODUCT_WITHOUT_TEAM_ID = SnowflakeId.of(7_787_001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_787_101L);

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(7_787_201L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(7_787_202L);

  private static final LocalDateTime OLDEST_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する。
  // 状態は検証中と検証完了を混ぜ、状態で絞り込む誤りを区別する。計画も 2 つに分け、特定の計画に限る誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_787_340L);
  private static final SnowflakeId OLDER_WITH_THIRD_ID = SnowflakeId.of(7_787_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_787_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_787_320L);

  private static final String HYPOTHESIS_CONTENT = "チュートリアルを短くすると初週の継続率が上がる";
  private static final String EXPECTED_RESULT = "初週の継続率が 5 ポイント上がる";
  private static final String VERIFICATION_RESULT = "継続率は 6 ポイント上がった";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ReleasePlanRepository releasePlanRepository;
  @Autowired private HypothesisVerificationRepository hypothesisVerificationRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private void savePlan(SnowflakeId id, String name, String targetVersion) {
    releasePlanRepository.save(
        ReleasePlan.plan(
            id,
            PRODUCT_WITHOUT_TEAM_ID,
            name,
            targetVersion,
            LocalDate.of(2027, 1, 15),
            null,
            CREATED_BY,
            OLDEST_AT));
    entityManager.flush();
  }

  /** 仮説検証を作る。検証結果を渡せば検証完了、null なら検証中になる。 */
  private static HypothesisVerification verification(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String hypothesisName,
      @Nullable String verificationResult,
      LocalDateTime createdAt) {
    return HypothesisVerification.record(
        id,
        releasePlanId,
        hypothesisName,
        HYPOTHESIS_CONTENT,
        EXPECTED_RESULT,
        verificationResult,
        CREATED_BY,
        createdAt);
  }

  /** 仮説検証を保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(HypothesisVerification... verifications) {
    for (HypothesisVerification verification : verifications) {
      hypothesisVerificationRepository.saveAndFlush(verification);
    }
    entityManager.clear();
  }

  /**
   * 計画と仮説名（計画の中で一意）で特定した仮説検証の行の、状態・version・更新日時を返す。テストのスキーマは Hibernate が生成し、
   * ID の列は BIGINT にならないため、ID ではなく計画と仮説名で行を特定する。
   */
  private Map<String, Object> rowOf(SnowflakeId releasePlanId, String hypothesisName) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version, updated_at FROM undecided_ag.hypothesis_verifications"
            + " WHERE release_plan_id = ? AND hypothesis_name = ?",
        releasePlanId.value(),
        hypothesisName);
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  private static String detailPath(SnowflakeId releasePlanId, SnowflakeId verificationId) {
    return "/api/v1/release-plans/"
        + idString(releasePlanId)
        + "/hypothesis-verifications/"
        + idString(verificationId);
  }

  /** 一覧の要素のうち、このテストで作った ID の要素だけを応答の順のまま返す。 */
  private static List<Map<String, Object>> elementsOf(MvcResult result, Set<String> ids)
      throws Exception {
    List<Map<String, Object>> elements =
        JsonPath.read(result.getResponse().getContentAsString(), "$[*]");
    return elements.stream().filter(element -> ids.contains(element.get("id"))).toList();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detailOf(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は200で、全計画の検証中・検証完了の仮説検証を絞り込まずに、作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListAllStatusesNewestFirstThenByIdDescending() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(
        verification(OLDEST_WITH_LARGEST_ID, PLAN_A_ID, "オンボーディング改善", null, OLDEST_AT),
        verification(OLDER_WITH_THIRD_ID, PLAN_A_ID, "通知の頻度", VERIFICATION_RESULT, OLDER_AT),
        verification(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "価格表示の変更", VERIFICATION_RESULT, NEWER_AT),
        verification(NEWER_WITH_SECOND_ID, PLAN_B_ID, "検索結果の並び順", null, NEWER_AT));

    MvcResult result = get("/api/v1/hypothesis-verifications");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(
            result,
            Set.of(
                idString(OLDEST_WITH_LARGEST_ID),
                idString(OLDER_WITH_THIRD_ID),
                idString(NEWER_WITH_SMALLEST_ID),
                idString(NEWER_WITH_SECOND_ID)));
    assertThat(elements)
        .extracting(element -> element.get("id"))
        .containsExactly(
            idString(NEWER_WITH_SECOND_ID),
            idString(NEWER_WITH_SMALLEST_ID),
            idString(OLDER_WITH_THIRD_ID),
            idString(OLDEST_WITH_LARGEST_ID));
    assertThat(elements)
        .extracting(element -> element.get("status"))
        .containsExactly(
            HypothesisVerificationStatus.IN_PROGRESS.name(),
            HypothesisVerificationStatus.COMPLETED.name(),
            HypothesisVerificationStatus.COMPLETED.name(),
            HypothesisVerificationStatus.IN_PROGRESS.name());
    assertThat(elements)
        .extracting(element -> element.get("releasePlanId"))
        .containsExactly(
            idString(PLAN_B_ID), idString(PLAN_B_ID), idString(PLAN_A_ID), idString(PLAN_A_ID));
  }

  @Test
  @DisplayName("一覧の要素は、hypothesis_verificationsの全属性を持ち、IDと作成者は文字列で返す（PO・開発者のいないプロダクトでも、操作者を指定せずに参照できる）")
  void shouldListVerificationContent() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(
        verification(
            NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "オンボーディング改善", VERIFICATION_RESULT, NEWER_AT));

    MvcResult result = get("/api/v1/hypothesis-verifications");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID)));
    assertThat(elements).hasSize(1);
    Map<String, Object> element = elements.get(0);
    assertThat(element.get("releasePlanId")).isEqualTo(idString(PLAN_A_ID));
    assertThat(element.get("hypothesisName")).isEqualTo("オンボーディング改善");
    assertThat(element.get("hypothesisContent")).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(element.get("expectedResult")).isEqualTo(EXPECTED_RESULT);
    assertThat(element.get("verificationResult")).isEqualTo(VERIFICATION_RESULT);
    assertThat(element.get("status")).isEqualTo(HypothesisVerificationStatus.COMPLETED.name());
    assertThat(element.get("createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(element.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(element.get("updatedAt")).isEqualTo("2026-12-13T10:30:00");
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだ検証完了の仮説検証を計画のIDと仮説検証のIDで参照すると、操作者を指定しなくても200でその1件の仮説・期待結果・検証結果・状態を返す")
  void shouldReturnSelectedCompletedVerification() throws Exception {
    // 同じ計画の別の仮説検証も保存し、指定した ID の仮説検証だけを返すことを確かめる
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(
        verification(NEWER_WITH_SECOND_ID, PLAN_B_ID, "検索結果の並び順", null, NEWER_AT),
        verification(
            NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "価格表示の変更", VERIFICATION_RESULT, OLDER_AT));

    MvcResult result = get(detailPath(PLAN_B_ID, NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo(idString(PLAN_B_ID));
    assertThat(JsonPath.<Object>read(json, "$.hypothesisName")).isEqualTo("価格表示の変更");
    assertThat(JsonPath.<Object>read(json, "$.hypothesisContent")).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(JsonPath.<Object>read(json, "$.expectedResult")).isEqualTo(EXPECTED_RESULT);
    assertThat(JsonPath.<Object>read(json, "$.verificationResult")).isEqualTo(VERIFICATION_RESULT);
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(HypothesisVerificationStatus.COMPLETED.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-05T09:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-05T09:00:00");
  }

  @Test
  @DisplayName("検証中の仮説検証を参照すると、200で検証結果を null、状態を検証中のコード値で返す")
  void shouldReturnSelectedInProgressVerification() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(verification(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "オンボーディング改善", null, NEWER_AT));

    MvcResult result = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.verificationResult")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(HypothesisVerificationStatus.IN_PROGRESS.name());
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、仮説検証の行の状態・version・更新日時は変わらず、仮説検証のイベント（EVT-AD-009）も発行しない")
  void shouldNotChangeVerificationWhenViewed() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(verification(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "オンボーディング改善", null, NEWER_AT));
    Map<String, Object> before = rowOf(PLAN_A_ID, "オンボーディング改善");

    MvcResult listResult = get("/api/v1/hypothesis-verifications");
    MvcResult detailResult = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOf(PLAN_A_ID, "オンボーディング改善");
    assertThat(after.get("status"))
        .isEqualTo(HypothesisVerificationStatus.IN_PROGRESS.name())
        .isEqualTo(before.get("status"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(after.get("updated_at")).isEqualTo(before.get("updated_at"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別の計画に属する実在する仮説検証を指定すると、仮説検証が見つからない404のProblem Detailsを返す（UC-AD-014 前置条件2）")
  void shouldReturnNotFoundForVerificationOfAnotherPlan() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(verification(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "価格表示の変更", null, NEWER_AT));

    MvcResult result = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(
            NotFoundExceptions.hypothesisVerificationOf(PLAN_A_ID, NEWER_WITH_SMALLEST_ID)
                .getMessage());
  }

  @Test
  @DisplayName("存在する計画に存在しない仮説検証のIDを指定すると、仮説検証が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingVerification() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    SnowflakeId missingVerificationId = SnowflakeId.of(7_787_999L);

    MvcResult result = get(detailPath(PLAN_A_ID, missingVerificationId));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(
            NotFoundExceptions.hypothesisVerificationOf(PLAN_A_ID, missingVerificationId)
                .getMessage());
  }

  @Test
  @DisplayName("存在しないリリース計画のIDを指定すると、計画が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingPlanId = SnowflakeId.of(7_787_998L);

    MvcResult result = get(detailPath(missingPlanId, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、計画が見つからない例外から作った応答であることを detail で区別する
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.releasePlan(missingPlanId).getMessage());
  }

  @Test
  @DisplayName("数値でないリリース計画のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericPlanId() throws Exception {
    MvcResult result =
        get("/api/v1/release-plans/abc/hypothesis-verifications/" + idString(NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 400);
  }

  @Test
  @DisplayName("数値でない仮説検証のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericVerificationId() throws Exception {
    MvcResult result =
        get("/api/v1/release-plans/" + idString(PLAN_A_ID) + "/hypothesis-verifications/abc");

    assertProblem(result, 400);
  }
}
