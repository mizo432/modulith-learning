package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * タスクと User Story の関連（UC-SP-023）の Flyway マイグレーションスクリプトのテスト。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL の
 * NULL 許容や FK の有無は実行時の DB では確かめられない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReviewFeedbackClassificationMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、tasks に backlog_item_id
 * 列を追加するスクリプトを ag フォルダから探す。
 */
@Tag("small")
@DisplayName("タスクのUser Story関連のマイグレーションスクリプトのテスト（UC-SP-023）")
class TaskBacklogItemMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern VERSIONED_NAME = Pattern.compile("^V(\\d{14})__.+\\.sql$");

  private Resource[] resources;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  private String scriptFileName;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(
                resource -> {
                  String body = normalized(resource);
                  return body.contains("ALTER TABLE UNDECIDED_AG.TASKS")
                      && body.contains("ADD COLUMN BACKLOG_ITEM_ID");
                })
            .toList();
    assertThat(candidates)
        .as("tasks に backlog_item_id 列を追加するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    script = normalized(candidates.get(0));
    scriptFileName = Objects.requireNonNull(candidates.get(0).getFilename());
  }

  private static String normalized(Resource resource) {
    try {
      return resource
          .getContentAsString(StandardCharsets.UTF_8)
          .replaceAll("--[^\\n]*", "")
          .replaceAll("\\s+", " ")
          .toUpperCase(Locale.ROOT);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** ADD COLUMN BACKLOG_ITEM_ID の後ろの列定義（次の「,」または「;」まで）。 */
  private String backlogItemIdColumnDefinition() {
    int start = script.indexOf("ADD COLUMN BACKLOG_ITEM_ID") + "ADD COLUMN BACKLOG_ITEM_ID".length();
    int end = script.length();
    for (char terminator : new char[] {',', ';'}) {
      int index = script.indexOf(terminator, start);
      if (index >= 0 && index < end) {
        end = index;
      }
    }
    return script.substring(start, end).strip();
  }

  @Test
  @DisplayName("User Story IDの列はSnowflake IDを入れるBIGINTで追加する（ID規約）")
  void shouldAddBacklogItemIdColumnAsBigint() {
    assertThat(backlogItemIdColumnDefinition()).startsWith("BIGINT");
  }

  @Test
  @DisplayName("関連は任意のため、User Story IDの列はNOT NULLにも既定値付きにもしない（BUC-SP-06 制約2）")
  void shouldAddBacklogItemIdColumnAsNullable() {
    String definition = backlogItemIdColumnDefinition();

    assertThat(definition).doesNotContain("NOT NULL").doesNotContain("DEFAULT");
  }

  @Test
  @DisplayName("User Storyは他モジュールの概念のため、User Story IDの列にFKを張らない（モジュール跨ぎはID参照のみ）")
  void shouldNotAddForeignKey() {
    assertThat(backlogItemIdColumnDefinition()).doesNotContain("REFERENCES");
    assertThat(script).doesNotContain("REFERENCES").doesNotContain("FOREIGN KEY");
  }

  @Test
  @DisplayName("スクリプトのバージョンは日時ベース（14桁）で、agフォルダの他のスクリプトと重複しない")
  void shouldUseUniqueDateTimeVersion() {
    Matcher matcher = VERSIONED_NAME.matcher(scriptFileName);
    assertThat(matcher.matches()).as("ファイル名 %s", scriptFileName).isTrue();
    String version = matcher.group(1);

    List<String> sameVersion =
        Arrays.stream(resources)
            .map(Resource::getFilename)
            .filter(Objects::nonNull)
            .filter(name -> name.startsWith("V" + version + "__"))
            .toList();
    assertThat(sameVersion).containsExactly(scriptFileName);
  }
}
