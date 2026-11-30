# Issue #818 UC-BL-006 フィードバックを参照する 実装計画

## 1. Issue の内容

- UC-BL-006「フィードバックを参照する」: 登録されたフィードバックの一覧・詳細を確認する
- アクター: ACT-01 従業員、ACT-02 プロダクトオーナー、ACT-05 トラッキング担当
- 関連: BUC-BL-05、SCR-010、INF-BL-03。イベントなし、条件なし
- 優先度: 高（Issue 本文）

## 2. 現行コードとの照合（2026-11-30、origin/develop 9f5235439 で実測）

- 一覧: 実装済み（#816）。GET /api/v1/feedbacks と FeedbackSection の一覧テーブル
- 詳細 API: 実装済み（#816）。GET /api/v1/feedbacks/{id}、FE feedbackService.getFeedback も定義済み
- 詳細表示: 未実装。FeedbackSection から getFeedback は呼ばれておらず、詳細を確認する導線がない
- → 本 Issue の差分は FE の詳細表示のみ。#815（UC-BL-003 課題を参照する）と同じパターンで実装する

## 3. 設計

- FeedbackTable の操作列に「詳細」ボタンを追加（「編集」と並置）
- クリックで feedbackService.getFeedback(id) を呼び、読み取り専用の詳細ダイアログ「フィードバックの詳細」を開く
- ダイアログの表示項目: 内容、評価（未設定の場合は「未設定」）、状態（日本語ラベル）、判断理由、関連課題（タイトル解決、#816 の problemTitle を再利用）、提出者、登録日時、更新日時
- 取得失敗時は「フィードバックの詳細の取得に失敗しました」を表示（#815 の文言パターンに合わせる）
- バックエンドの変更なし

## 4. Tidy First（実装前の整理、振る舞い不変）

FeedbackSection.tsx に対して次を行う。各整理の後に既存テスト（4件）が通ることを確認する。

1. 登録・編集ダイアログで重複している DialogActions（キャンセル／保存）を FormDialogActions として抽出する
2. 編集ダイアログの対応状況セレクトを StatusSelectField として抽出する
3. セクション見出し（タイトル＋登録ボタン）を FeedbackSectionHeader として抽出する

## 5. テストリスト（〜したとき、〜となる）

1. 一覧の行で「詳細」をクリックしたとき、getFeedback がその行の ID で呼ばれ、詳細ダイアログに内容・状態・判断理由・関連課題・提出者・登録日時・更新日時が表示される
2. 詳細の取得に失敗したとき、「フィードバックの詳細の取得に失敗しました」が表示される

## 6. 検証

- FE: FeedbackSection テスト（対象）、frontend 全件＋本番ビルド（./gradlew :frontend:npmBuild）
- バックエンドは変更なし（詳細 API は #816 で実装・検証済み）
