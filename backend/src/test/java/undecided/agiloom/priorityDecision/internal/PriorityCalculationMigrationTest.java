package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.PriorityScoreStatus;

/**
 * 優先順位の計算結果を priority_scores に加える Flyway マイグレーションスクリプトのテスト（UC-PR-008 優先順位を計算する）。
 *
 * <p>テストプロファイルは Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある CHECK は実行時の DB に現れない。
 * そのため、クラスパス上のスクリプトの内容で検証する（PriorityScoreMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、
 * priority_scores に計算スコアの列を加えるスクリプトを ag フォルダから探す。列と制約は docs/plans/issue-1023-plan.md D7 に従い、
 * 桁数は PriorityScore の定数と比べて数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("優先順位の計算結果のマイグレーションスクリプトのテスト（UC-PR-008）")
class PriorityCalculationMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern ALTER_SCORES_TABLE =
      Pattern.compile("ALTER TABLE (IF EXISTS )?UNDECIDED_AG\\.PRIORITY_SCORES ");

  /** spec1023-task.md 手順4 で示された番号（V20261227100000）。この番号は使用済みのため、これより後にする。 */
  private static final long LATEST_EXISTING_VERSION = 20261227100000L;

  private static final List<String> CALCULATION_COLUMNS =
      List.of("CALCULATED_SCORE", "PRIORITY", "CALCULATED_BY", "CALCULATED_AT");

  private Resource[] resources;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
  }

  /** priority_scores に計算スコアの列を加えるスクリプトを 1 つだけ探す。 */
  private Resource script() {
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(
                resource -> {
                  String content = normalized(resource);
                  return ALTER_SCORES_TABLE.matcher(content).find()
                      && content.contains("CALCULATED_SCORE");
                })
            .toList();
    assertThat(candidates)
        .as("priority_scores に計算スコアの列を加えるマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    return candidates.get(0);
  }

  /** 追加する列の定義（列名の後ろから、括弧の外にある次のカンマ・セミコロンまで）を返す。NUMERIC(5, 2) の中のカンマで切らない。 */
  private static String addedColumn(String script, String name) {
    Matcher matcher =
        Pattern.compile("ADD COLUMN (IF NOT EXISTS )?" + name + " ((?:\\([^)]*\\)|[^,;(])*)")
            .matcher(script);
    assertThat(matcher.find()).as("列 %s を追加する定義がある", name).isTrue();
    return matcher.group(2).strip();
  }

  /** スクリプトの CHECK 制約の本体（括弧の対応を見て取り出した中身）をすべて返す。 */
  private static List<String> checkBodies(String script) {
    List<String> bodies = new ArrayList<>();
    int from = 0;
    while (true) {
      int start = script.indexOf("CHECK (", from);
      if (start < 0) {
        return bodies;
      }
      int open = start + "CHECK ".length();
      int depth = 0;
      int end = open;
      for (; end < script.length(); end++) {
        char c = script.charAt(end);
        if (c == '(') {
          depth++;
        } else if (c == ')') {
          depth--;
          if (depth == 0) {
            break;
          }
        }
      }
      bodies.add(script.substring(open + 1, end));
      from = end;
    }
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  private static long versionNumber(Resource resource) {
    return Long.parseLong(version(resource).substring(1));
  }

  private static String normalized(Resource resource) {
    try {
      return resource
          .getContentAsString(StandardCharsets.UTF_8)
          .replaceAll("\\s+", " ")
          .toUpperCase(Locale.ROOT);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  @DisplayName("バージョンはV20261227100000より後で、ag フォルダの他のスクリプトと重複しない（spec1023-task.md 手順4）")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    Resource script = script();
    long number = versionNumber(script);

    assertThat(version(script)).matches("V\\d{14}");
    assertThat(number).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(script))
                .mapToLong(PriorityCalculationMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("計算スコアはNUMERIC(整数部+小数部, 小数部)で、計算前の行があるためNULLを許す（BR-PR-02、D7、ADR-002）")
  void shouldAddCalculatedScoreColumn() {
    int fraction = PriorityScore.CALCULATED_SCORE_FRACTION_DIGITS;
    int precision = PriorityScore.CALCULATED_SCORE_INTEGER_DIGITS + fraction;

    assertThat(addedColumn(normalized(script()), "CALCULATED_SCORE"))
        .matches("NUMERIC\\(" + precision + ", ?" + fraction + "\\)( NULL)?");
  }

  @Test
  @DisplayName("優先順位はINTEGER、計算者はBIGINT（従業員のSnowflake ID）、計算日時はTIMESTAMPで、いずれもNULLを許す（INF-PR-02 #7・#8、D7）")
  void shouldAddPriorityCalculatedByAndAtColumns() {
    String script = normalized(script());

    assertThat(addedColumn(script, "PRIORITY")).matches("INTEGER( NULL)?");
    assertThat(addedColumn(script, "CALCULATED_BY")).matches("BIGINT( NULL)?");
    assertThat(addedColumn(script, "CALCULATED_AT")).matches("TIMESTAMP( NULL)?");
  }

  @Test
  @DisplayName("計算スコア・優先順位・計算者・計算日時は、4つともNULLか4つとも値があることをCHECK制約で保証する（D7）")
  void shouldConstrainCalculationColumnsAllOrNone() {
    List<String> bodies = checkBodies(normalized(script()));

    assertThat(bodies)
        .anySatisfy(
            body -> {
              assertThat(body).contains("IS NULL").contains("IS NOT NULL");
              CALCULATION_COLUMNS.forEach(
                  column ->
                      assertThat(body).containsPattern("(?<![A-Z_])" + column + " IS NULL"));
              CALCULATION_COLUMNS.forEach(
                  column ->
                      assertThat(body).containsPattern("(?<![A-Z_])" + column + " IS NOT NULL"));
            });
  }

  @Test
  @DisplayName("状態のCHECK制約を作り直し、値はPriorityScoreStatusのすべてのコード値（評価中・未決定）と一致する（ADR-003、M5）")
  void shouldReplaceStatusCheckWithAllStatusCodes() {
    String script = normalized(script());
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(script);

    assertThat(script).contains("DROP CONSTRAINT");
    assertThat(matcher.find()).as("STATUS の CHECK 制約がある").isTrue();
    assertThat(
            Arrays.stream(matcher.group(1).split(","))
                .map(code -> code.strip().replace("'", ""))
                .toList())
        .containsExactlyInAnyOrder(
            Arrays.stream(PriorityScoreStatus.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("計算者は他モジュールの従業員のIDのため外部キーを張らない（モジュールをまたぐFKを張らない）")
  void shouldNotReferenceOtherModuleTable() {
    assertThat(normalized(script())).doesNotContain("REFERENCES");
  }
}
