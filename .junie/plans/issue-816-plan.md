# Issue #816 実装計画: UC-BL-004 フィードバックを登録する

## UC仕様（docs/22）
- アクター ACT-01（従業員）/ ACT-02（PO）。前置条件はログイン済みのみ
- 基本フロー: SCR-010 → 「フィードバックを登録」→ 内容・分類・評価を入力 → 保存 → フィードバック（INF-BL-03）を登録 → 登録完了メッセージ
- 後置条件: イベント EVT-BL-003「フィードバックが登録された」を発行
- 制約: 内容は必須、2000文字以内
- INF-BL-03 属性: feedback_id（Snowflake）/ project_id（UUID・必須）/ submitted_by（必須）/ problem_id（Snowflake・任意、関連する課題）/ content（Text・必須）/ rating（Integer・任意）/ created_at / updated_at
- フィードバックの状態はステート一覧で定義済み: ST-BL-06 新規 / ST-BL-07 分類済み / ST-BL-08 対応済み

## 設計判断
- project_id はコードベースの慣例に合わせ scrumTeamId とする（RegisteredIssue・UndecidedItem と同じく SCR-010 のチーム単位で扱う。属性一覧の UUID 表記とは異なる）
- 状態（FeedbackStatus）は NEW=新規 / CLASSIFIED=分類済み / HANDLED=対応済み とし、登録時は新規。状態遷移は UC-BL-005（#817）の範囲とする
- 分類（カテゴリ）は INF-BL-03 の属性に無く、値の集合も資料のどこにも定義されていないため、本 Issue では属性として持たない（EVT-BL-003 でも任意項目）。定義はサブ Issue を起票して扱う
- 評価（rating）は Integer・任意。範囲は資料に無いため範囲検証はしない
- 登録はチームメンバー必須とする（RegisteredIssue・UndecidedItem の登録と同じ）。参照（クエリ）は Feature パターンの慣例でメンバー確認をしない
- イベントは spi の record FeedbackRegistered（EVT-BL-003）: feedbackId / scrumTeamId / content / submitterEmployeeId / rating / occurredAt

## Tidy First（実装前の整理、対象は組み込み先の BacklogItemList.tsx、振る舞い不変）
1. StoryPoint 合計表示の IIFE を StoryPointTotal コンポーネントへ抽出する
2. 追加フォームの Dialog を CreateBacklogItemDialog コンポーネントへ抽出する
3. 状態変更確認の Dialog を StatusChangeConfirmDialog コンポーネントへ抽出する
既存テストの全通過で振る舞い不変を確認する

## テストリスト
### Backend
- チームメンバーが内容・評価・関連課題を指定して登録したとき、フィードバックが新規状態で保存され、FeedbackRegistered が発行されること
- 評価と関連課題を省略して登録したとき、未設定のまま保存されること
- 内容が空のとき、登録が拒否されること
- 内容が2000文字を超えるとき、登録が拒否されること
- チームメンバーでない従業員が登録したとき、権限エラーになること
- 登録したフィードバックを一覧と詳細で参照できること（Medium）
### Frontend
- フィードバックの一覧が表示されること
- 登録ダイアログで内容・評価・関連課題を入力して保存したとき、登録APIが呼ばれ、完了メッセージが表示されること
- 内容が未入力のとき、保存ボタンが無効であること

## 実装
### Backend（requirementBacklog、RegisteredIssue と同じ構成）
- spi: Feedback エンティティ、FeedbackStatus、FeedbackRegistered
- internal: FeedbackRepository、CreateFeedbackCommand / CreateFeedbackCommandService / CreateFeedbackRequest、FeedbackQueryService、FeedbackResponse / FeedbackResponseConverter、FeedbackCommandController（POST /api/v1/feedbacks → 201）、FeedbackQueryController（GET 一覧・詳細）、FeedbackExceptionHandler（RFC 9457: 403 / 400 / 409）
- Flyway: V20261130152500__add_feedbacks_table.sql（undecided_ag.feedbacks）
### Frontend
- services/feedbackService.ts
- pages/products/FeedbackSection.tsx（一覧テーブル＋登録ダイアログ。関連課題は registeredIssueService の一覧から選択、任意）
- BacklogItemList.tsx へ RegisteredIssueSection の後に組み込む。完了メッセージは「フィードバックを登録しました」

## 検証
- backend small 全件（cleanTest + --no-build-cache で実測）
- backend medium 対象（FeedbackMediumTest）
- frontend 全件（react-scripts test）
- CI=true ./gradlew :frontend:npmBuild
