package undecided.agiloom.sprintExecution.internal.presentation;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;

/**
 * ES-03 から取得した関連付け候補一覧のレスポンス（UC-SP-018）。
 *
 * @param candidates 関連付け候補の一覧
 */
public record SprintSourceControlCandidatesResponse(List<Candidate> candidates) {

  /** 候補一覧から応答を作る。 */
  public static SprintSourceControlCandidatesResponse from(List<SourceControlCandidate> candidates) {
    return new SprintSourceControlCandidatesResponse(
        candidates.stream()
            .map(c -> new Candidate(c.linkType(), c.identifier(), c.title(), c.url()))
            .toList());
  }

  /**
   * 関連付け候補1件。
   *
   * @param linkType 種別
   * @param identifier 識別子（関連付けリクエストの identifier に指定する値）
   * @param title 表示用タイトル
   * @param url ES-03 上の URL。ブランチの場合は null
   */
  public record Candidate(
      SourceControlLinkType linkType,
      String identifier,
      @Nullable String title,
      @Nullable String url) {}
}
