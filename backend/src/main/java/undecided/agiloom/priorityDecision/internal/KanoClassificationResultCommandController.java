package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Kano 分類結果（INF-PR-03）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class KanoClassificationResultCommandController {

  private final ClassifyKanoCategoryCommandService classifyKanoCategoryCommandService;

  KanoClassificationResultCommandController(
      ClassifyKanoCategoryCommandService classifyKanoCategoryCommandService) {
    this.classifyKanoCategoryCommandService = classifyKanoCategoryCommandService;
  }

  /**
   * 要求項目（バックログアイテム）を Kano カテゴリに分類し、200 で保存した Kano 分類結果を返す（UC-PR-005、基本フロー6 の完了は 200
   * の応答で表す）。要求項目ごとに分類結果は 1 つのため、初めての分類と分類し直しを同じ PUT で扱う（docs/plans/issue-1020-plan.md D2）。
   * 同時の分類はサーバー側の version と一意制約で検出するため、本文に version は持たない。
   */
  @PutMapping("/api/v1/backlog-items/{backlogItemId}/kano-category")
  public ResponseEntity<KanoClassificationResultResponse> classifyKanoCategory(
      @PathVariable String backlogItemId, @Valid @RequestBody ClassifyKanoCategoryRequest request) {
    return ResponseEntity.ok(
        KanoClassificationResultResponse.from(
            classifyKanoCategoryCommandService.execute(
                request.toCommand(RequestIds.of(backlogItemId)))));
  }
}
