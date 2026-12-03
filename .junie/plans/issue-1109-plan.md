# Issue #1109 計画：フィードバック（INF-BL-03）の分類（カテゴリ）の値の集合を定義する

## 設計判断（2026-12-03、オーナー決定・案A）

- フィードバックに分類（カテゴリ）を持たせる
- 値の集合：機能要望（FEATURE_REQUEST）／不具合報告（BUG_REPORT）／改善提案（IMPROVEMENT）／質問（QUESTION）／その他（OTHER）
- バリエーション一覧へ VAR-BL-08 として追加する
- カテゴリは任意項目とする（EVT-BL-003 の「カテゴリ（Enum・任意）」に合わせる）

## 設計方針

- spi に `FeedbackCategory` 列挙型を新設する（FeedbackStatus と同じく label() を持つ。DB にはコード値のみ保持、ADR-003）
- Feedback エンティティに category カラムを追加する（EnumType.STRING、任意）
- 登録（UC-BL-004）：CreateFeedbackRequest／Command にカテゴリを追加し、FeedbackRegistered（EVT-BL-003）にもカテゴリを含める（EVT-BL-003 属性一覧にカテゴリがあるため）
- 更新（UC-BL-005）：UpdateFeedbackRequest／Command にカテゴリを追加する。更新時の意味は判断理由と同じく「リクエスト値で置き換える」（null はクリア）。FeedbackUpdated（EVT-BL-004）の属性一覧にカテゴリは無いためイベントは変更しない
- FeedbackResponse に category（コード値）を追加する
- Flyway V20261203170000 で feedbacks テーブルに category VARCHAR(30) を追加する
- Tidy：新規 enum の追加と既存ファイルへの最小限の追加のみとし、既存コードの再編成は行わない

## docs の統一

- フィードバック属性一覧（.md／.tsv）に category 行を追加する
- バリエーション一覧.tsv に VAR-BL-08（フィードバックカテゴリ）を追加する
- UC-BL-004 の制約事項に「分類は任意入力とし、値の集合は VAR-BL-08 に従う」を追加する（基本フローの「分類」は既に記載あり）
- EVT-BL-003 の属性「種類」を「分類」に改め VAR-BL-08 を参照する。EVT-BL-003 イベント属性一覧のカテゴリ行の説明に VAR-BL-08 を追記する

## テストリスト

### バックエンド small

1. カテゴリを指定してフィードバックを登録したとき、保存されるフィードバックにカテゴリが設定され、発行される FeedbackRegistered にカテゴリが含まれる
2. カテゴリを省略してフィードバックを登録したとき、カテゴリは null となる
3. 更新でカテゴリを指定したとき、フィードバックのカテゴリがその値に更新される
4. 更新でカテゴリに null を指定したとき、フィードバックのカテゴリがクリアされる

### バックエンド medium

5. カテゴリを指定して登録したフィードバックを再取得したとき、カテゴリが永続化されている

### フロントエンド

6. 登録ダイアログで分類を選択して保存したとき、createFeedback に選択した category が渡る
7. フィードバック一覧に分類のラベルが表示される
8. 編集ダイアログで分類を変更して保存したとき、updateFeedback に変更した category が渡る

## 対象外

- 分類による絞り込み・集計（本 Issue の範囲外）
- FeedbackUpdated（EVT-BL-004）へのカテゴリ追加（属性一覧に無いため）

## 実施結果（2026-12-03）

- docs：VAR-BL-08 を追加し、属性一覧・UC-BL-004・EVT-BL-003 を統一した
- バックエンド：FeedbackCategory 新設、Feedback へ category 追加、Flyway V20261203170000、登録・更新・応答へ反映
- フロントエンド：登録・編集ダイアログに分類セレクト、一覧・詳細に分類表示を追加
- 検証（実測）：バックエンド small 全体 2746 件・失敗 0・スキップ 1、medium FeedbackMediumTest 3 件・失敗 0、フロントエンド npmBuild 37 スイート 379 件（378 成功・1 スキップ）
