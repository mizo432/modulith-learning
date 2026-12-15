package undecided.agiloom.releaseManagement.internal;

/**
 * リリース管理の操作に必要なプロダクトでの役割を持たない場合にスローされる例外。プレゼンテーション層で HTTP 403 に変換する。
 *
 * <ul>
 *   <li>計画（UC-AD-001 関連アクター ACT-02・ACT-04）: 対象プロダクトのいずれかのチームの PO または開発者のみ
 *   <li>更新（UC-AD-002 関連アクター ACT-02・ACT-04）: 計画が属するプロダクトのいずれかのチームの PO または開発者のみ
 *   <li>リリースノートの作成（UC-AD-004 関連アクター ACT-02・ACT-04、BUC-AD-02 制約2）: 計画が属するプロダクトのいずれかのチームの PO または開発者のみ
 *   <li>デプロイの実行（UC-AD-007 関連アクター ACT-04、BUC-AD-03 制約2）: 計画が属するプロダクトのいずれかのチームの開発者のみ（PO は含まない）
 *   <li>成功指標の定義（UC-AD-010 関連アクター ACT-02、BUC-AD-05 制約2）: 計画が属するプロダクトのいずれかのチームの PO のみ（開発者は含まない）
 *   <li>レトロスペクティブの記録（UC-AD-017 関連アクター ACT-03・ACT-04、BUC-AD-08）: スプリントが属するプロダクトのいずれかのチームの SM または開発者のみ（PO は含まない）
 *   <li>改善アクションの記録（UC-AD-019 関連アクター ACT-03・ACT-04、BUC-AD-08 制約2）: レトロスペクティブのスプリントが属するプロダクトのいずれかのチームの SM または開発者のみ（PO は含まない）
 *   <li>改善アクションの更新（UC-AD-020 関連アクター ACT-03・ACT-04、BUC-AD-08 制約2）: レトロスペクティブのスプリントが属するプロダクトのいずれかのチームの SM または開発者のみ（PO は含まない）
 * </ul>
 */
class ReleasePlanPermissionDeniedException extends RuntimeException {

  ReleasePlanPermissionDeniedException(String message) {
    super(message);
  }
}
