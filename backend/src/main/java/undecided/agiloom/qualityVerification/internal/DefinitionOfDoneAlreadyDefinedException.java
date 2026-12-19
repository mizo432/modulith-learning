package undecided.agiloom.qualityVerification.internal;

import org.jspecify.annotations.Nullable;

/**
 * スクラムチームに Definition of Done がすでに定義されている場合にスローされる例外（docs/plans/issue-1033-plan.md D1・D6）。プレゼンテーション
 * 層で HTTP 409（{@code w.ag.ql.2003}）に変換する。
 *
 * <p>同時の定義による一意制約違反も、この例外に変換する。業務競合を専用の型で表し、採番処理などが投げる {@link IllegalStateException}
 * （システムエラー）と区別する。
 */
class DefinitionOfDoneAlreadyDefinedException extends RuntimeException {

  DefinitionOfDoneAlreadyDefinedException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
