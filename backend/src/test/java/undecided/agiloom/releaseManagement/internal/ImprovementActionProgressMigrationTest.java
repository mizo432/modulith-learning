package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;

/**
 * 改善アクションの進捗（UC-AD-020）の列を追加する Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL は実行時の DB に
 * 現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する（ImprovementActionMigrationTest と同じ方針）。
 * INF-AD-09 に進捗の属性がないため、改善アクションのテーブルに進捗の列を追加する（docs/plans/issue-793-plan.md P1）。適用済みの
 * 作成スクリプトは書き換えず、新しいスクリプトで ALTER する。記録（UC-AD-019）では進捗を入力せず、既存の行もあるため、NULL を許す。
 * ファイル名は固定せず、improvement_actions に progress 列を追加するスクリプトを ag フォルダから探す。桁数は ImprovementAction の
 * 定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("改善アクションの進捗の列を追加するマイグレーションスクリプトのテスト（UC-AD-020）")
class ImprovementActionProgressMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String ALTER_TABLE = "ALTER TABLE UNDECIDED_AG.IMPROVEMENT_ACTIONS";
  private static final String ADD_PROGRESS = "ADD COLUMN PROGRESS ";

  /** improvement_actions を作成したスクリプト（V20261221100000__add_improvement_actions_table.sql）のバージョン。 */
  private static final long CREATE_TABLE_VERSION = 20261221100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** progress 列を追加するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(
                resource -> {
                  String body = normalized(resource);
                  return body.contains(ALTER_TABLE) && body.contains(ADD_PROGRESS);
                })
            .toList();
    assertThat(candidates)
        .as("improvement_actions に progress 列を追加するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static long versionNumber(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return Long.parseLong(name.substring(1, name.indexOf("__")));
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

  /** progress 列の定義（列名の後ろから、次のカンマまたは文の終わりまで）を返す。 */
  private String progressColumn() {
    Matcher matcher = Pattern.compile(ADD_PROGRESS + "([^,;]*)").matcher(script);
    assertThat(matcher.find()).as("progress 列の追加がある").isTrue();
    return matcher.group(1).strip();
  }

  @Test
  @DisplayName("スクリプトのバージョンは改善アクションのテーブルを作成したV20261221100000より大きく、agフォルダの他のスクリプトと重複しない（作成スクリプトを書き換えない）")
  void migrationVersionShouldBeLaterThanCreateTableAndUnique() {
    long number = versionNumber(scriptResource);

    assertThat(number).isGreaterThan(CREATE_TABLE_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(scriptResource))
                .mapToLong(ImprovementActionProgressMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("進捗の列は定数の最大文字数（ImprovementAction.PROGRESS_MAX_LENGTH）のVARCHARで、NULLを許す（記録では進捗を入力しない、P1・P2、ADR-002）")
  void shouldAddNullableProgressColumnWithMaxLength() {
    assertThat(progressColumn())
        .startsWith("VARCHAR(" + ImprovementAction.PROGRESS_MAX_LENGTH + ")")
        .doesNotContain("NOT NULL");
  }
}
