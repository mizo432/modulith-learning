# Issue #815 UC-BL-003 課題を参照する 実装計画

## 照合結果（2026-11-30 実測）

UC-BL-003 の基本フロー:
1. SCR-010 にアクセスする → BacklogItemList に RegisteredIssueSection を組み込み済み（#813）
2. 課題の一覧を表示する → 実装済み（一覧 GET /api/v1/registered-issues、表に課題名・詳細・影響・背景・状態・緊急度）
3. ユーザーが特定の課題を選択する → **画面に選択・詳細表示の導線がない**
4. システムが課題の詳細を表示する → 詳細 GET API と FE service の getRegisteredIssue はあるが、画面から呼ばれていない
5. ユーザーが内容を確認する → 詳細表示があれば充足

制約（表示権限）: クエリ系は Feature パターンどおりメンバーシップチェックなし。ログイン必須はアプリ全体の認証で担保し、前置条件（ログインしていること）と整合する。

バックエンドは変更不要（RegisteredIssueQueryServiceTest・RegisteredIssueMediumTest で一覧・詳細を検証済み）。
不足はフロントエンドの詳細表示のみ。

## Tidy First（実装前の整理、振る舞い不変を既存テストで確認）

RegisteredIssueSection.tsx（365行）に対して、詳細表示を足す前に整理を3回行う。

1. 緊急度セレクトの抽出: 登録・編集ダイアログで重複する緊急度 TextField(select) を `UrgencySelect` コンポーネントに切り出す
2. 入力フィールド群の抽出: 登録・編集で重複する課題名・詳細・影響・背景の4フィールドを `IssueFormFields` コンポーネントに切り出す
3. 状態セレクトの抽出: 編集ダイアログの状態 TextField(select) を `StatusSelect` コンポーネントに切り出し、UrgencySelect と形を揃える

## テストリスト（詳細表示）

- 詳細ボタンを押したとき、詳細取得APIが呼ばれ、課題の詳細ダイアログが表示される
- 詳細ダイアログを表示したとき、課題名・詳細・影響・背景・状態・緊急度が表示される
- 詳細ダイアログの「閉じる」ボタンを押したとき、ダイアログが閉じる

## 実装

- RegisteredIssueSection の操作列に「詳細」ボタンを追加する
- 詳細ダイアログ: 開くときに registeredIssueService.getRegisteredIssue(issue.id) で最新を取得して表示する（課題名・詳細・影響・背景・状態・緊急度・登録者・登録日時）。取得失敗時はエラーメッセージを表示する
- セクションのコメントに UC-BL-003 を追記する

## 検証

- frontend: RegisteredIssueSection のテスト（既存9件＋新規3件）、全テスト、npmBuild
- backend: 変更なしのため実行しない（クエリの振る舞いは既存テストで検証済み）
