package undecided.agiloom.qualityVerification.internal;

/**
 * スクラムチームに Definition of Done が定義されていない場合にスローされる例外（UC-QL-002 前置条件2、docs/plans/issue-1034-plan.md D6）。
 * プレゼンテーション層で HTTP 404（{@code w.ag.ql.2004}）に変換する。
 */
class DefinitionOfDoneNotFoundException extends RuntimeException {

  DefinitionOfDoneNotFoundException(String message) {
    super(message);
  }
}
