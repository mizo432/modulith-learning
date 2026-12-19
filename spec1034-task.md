# Issue #1034 UC-QL-002 Definition of Doneを更新する

## 対象
- UC ID: UC-QL-002「Definition of Doneを更新する」（完成基準を修正・更新する）
- 業務領域: AG-05 品質検証、関連BUC: BUC-QL-01、アクター: ACT-03 スクラムマスター・ACT-04 開発者、優先度: 高
- UC定義: `docs/22 要件定義書/AG アジルーム/03 機能要件/AG-05 品質検証/03.システム境界/01.ユースケース/UC-QL-002 Definition of Doneを更新する.md`
- 前提: #1033（UC-QL-001）で qualityVerification モジュールと Definition of Done の定義機能が実装済み。本Issueはその更新機能を追加する。既存の構造・命名・パターンに厳密に従うこと

## 進め方
1. 計画ドキュメント `docs/plans/issue-1034-plan.md` を作成し、UC定義の読み取り結果、設計判断、RDRA成果物間の矛盾とその解決を記録する
2. Tidy First（コード整理）を3回実施してから TDD で実装する
3. テストのアサーションは AssertJ のみ。サービス層のテストは Spring Boot に依存しない small test を基本とし、Medium テストで API と永続化を通す
4. コミット・push・PR作成はしない（着地は別途行う）

## RDRA成果物の優先順位（矛盾時の解決ルール）
- 項目辞書がフィールド長と初期ステータス値の正本
- 物理データモデルがテーブル構造と FK 関係の正本
- UC記述が必須性など明示された制約の正本
- EVT 属性一覧と画面仕様は正本ではない
- 項目辞書・物理データモデルに定義がない項目は、計画ドキュメントで決めて記録する
- 終端ステータスは完全不変とし、更新は 409 を返す。対象が存在しない場合は 404、数値でない ID は 400（いずれも RFC 9457 Problem Details）

## 共通ルール
- API エラーは RFC 9457（application/problem+json）に統一し、スタックトレースは応答に入れない
- 日時は java.time を使い、現在時刻は Clock 経由で取得する
- 集約が `LocalDateTime.now(clock)` のタイムスタンプを永続化し、コマンド応答とクエリ応答で文字列比較される場合は、createdAt／updatedAt を ChronoUnit.MICROS に切り捨てる（#1287 の教訓。Linux ではナノ秒精度、PostgreSQL はマイクロ秒まで）
- ログは構造化（ECS）形式、業務エラーは WARN・システムエラーは ERROR、エラー応答にはメッセージIDを含める
- モジュール規約: internal のクラス・インタフェイスはできる限りパッケージプライベートにし、public は spi の公開型のみ。他事業領域のデータは直接参照せず、イベント連携と射影で扱う
- 更新系では更新イベント（例: DefinitionOfDoneUpdated）を spi に発行し、必要に応じて変更履歴リスナーのパターン（#1017 の EvaluationCriteriaChangeHistoryListener）を踏襲する

## Flyway
- 新規マイグレーションが必要な場合は `backend/src/main/resources/db/migration/ag/` に **V20261230100000 以降**のバージョンで追加する（V20261228100000 は #1033、V20261229100000 は #1023 で使用済み。絶対に重複させない）
- マイグレーションを検証する Medium テスト（実 PostgreSQL への Flyway 適用）を含める

## 受け入れ条件
- ユースケース記述の基本フローが実現できること
- 権限や事前条件など、UC定義に記載された制約を満たすこと
- 振る舞いをテストで検証すること
