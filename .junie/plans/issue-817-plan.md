# Issue #817 UC-BL-005 フィードバックを更新する 実装計画

## 仕様（docs/22 UC-BL-005、EVT-BL-004 属性一覧で確認）
- 前置条件: ログイン済み、フィードバック（INF-BL-03）が存在すること
- 基本フロー: SCR-010 で既存フィードバックを選択 → 編集 → 対応状況・判断理由を修正 → 保存 → 更新 → 完了メッセージ
- 後置条件: EVT-BL-004「フィードバックが更新された」発行（属性: フィードバックID、対応状況=必須、判断理由=任意）
- 制約: 対応状況は必須、判断理由は1000文字以内

## 設計判断
- 更新は PATCH /api/v1/feedbacks/{id}（部分更新。#814 の PUT=全体更新と区別）
- 判断理由は INF-BL-03 の属性一覧に無いが、UC-BL-005 と EVT-BL-004 が要求するため Feedback に handlingReason（TEXT）を持たせる。Flyway で列追加
- 状態遷移の制限は UC・ステート一覧に定義が無いため、遷移先の制限は設けない（値の集合は ST-BL-06〜08 の3値）
- 権限は登録と同じくスクラムチームメンバー（#813/#814 の慣例）。参照系は従来どおり制限なし
- イベントは spi の FeedbackUpdated（feedbackId、scrumTeamId、status、handlingReason、actorEmployeeId、occurredAt）
- エラーは FeedbackExceptionHandler の既存マッピング（403/400/409、RFC 9457）を使う

## Tidy First（対象: frontend FeedbackSection.tsx）
1. 登録ダイアログを CreateFeedbackDialog コンポーネントへ抽出
2. 一覧テーブルを FeedbackTable コンポーネントへ抽出
3. エラー／成功アラートを FeedbackAlerts コンポーネントへ抽出
（振る舞い不変を既存テスト3件で確認する）

## テストリスト
- フィードバックの状態と判断理由を更新したとき、更新内容が保存され FeedbackUpdated が発行される
- 判断理由が1000文字を超えたとき、更新が拒否される
- チームメンバーでない従業員が更新したとき、権限エラーとなる
- 存在しないフィードバックを更新したとき、エラーとなる
- （medium）更新したフィードバックを再取得したとき、状態と判断理由が反映されている
- （FE）編集ダイアログで状態と判断理由を変更して保存したとき、updateFeedback が呼ばれ成功メッセージが表示される

## 実装
- spi: Feedback に handlingReason と updateStatus を追加、FeedbackUpdated を追加
- internal: UpdateFeedbackCommand、UpdateFeedbackCommandService、UpdateFeedbackRequest、FeedbackCommandController に PATCH を追加、FeedbackResponse／Converter に handlingReason を追加
- Flyway: V20261130194000__add_feedback_handling_reason.sql
- FE: feedbackService に updateFeedback を追加、FeedbackSection に編集ダイアログ（状態セレクト＋判断理由、maxLength 1000）と判断理由列を追加
