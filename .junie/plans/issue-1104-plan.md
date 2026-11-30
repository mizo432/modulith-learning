# Issue #1104 計画：課題（INF-BL-12）の状態と緊急度の値の集合を定義する

## 決定（ユーザー承認 2026-11-30）

- 状態は4値：未対応・対応中・対応済み・却下
- 緊急度は3値：高・中・低

## 定義

- VAR-BL-06 課題ステータス（INF-BL-12）
  - OPEN=未対応、IN_PROGRESS=対応中、RESOLVED=対応済み、REJECTED=却下
  - 遷移：未対応→対応中／却下、対応中→未対応（差し戻し）／対応済み／却下、対応済み→対応中（再オープン）
  - 却下は終端。同一状態への更新は可（他の項目のみの更新）
  - 登録時（UC-BL-001）の初期状態は未対応
- VAR-BL-07 緊急度レベル（INF-BL-12）
  - HIGH=高、MEDIUM=中、LOW=低。任意（未設定可）
  - EVT-BL-002 定義の「優先度（高、中、低）」は緊急度と同一として整理する
  - EVT-BL-002 の「状態（処理状態）」は課題ステータス（VAR-BL-06）を指す

## 要件定義書への反映

1. バリエーション一覧.tsv：VAR-BL-06・VAR-BL-07 を追加
2. INF-BL-12 属性一覧：urgency／status の説明に VAR 参照と値を明記し、状態遷移の節を追加
3. ステート一覧.md：ST-BL-29〜32（課題の4状態）を追加し、対象情報別分類に「課題」の節を追加
4. ステート一覧.tsv：課題の遷移行を追加
5. ステートマシン図_課題.md を新規作成（ステートマシン図_未決定一覧.md の形式に倣う）
6. UC-BL-001：基本フローに緊急度（任意）を追加、後置条件に初期状態（未対応）を明記
7. UC-BL-002：基本フローに緊急度を追加、制約に状態遷移ルールと緊急度を追加
8. EVT-BL-002 定義：優先度・状態の説明に VAR 参照を明記

## 実装

- spi：RegisteredIssueStatus／RegisteredIssueUrgency 列挙型（label() 付き）
- spi RegisteredIssue：status（必須、初期値 OPEN）・urgency（任意）フィールド、update() に状態・緊急度の更新と遷移検証（不正遷移は IllegalStateException）
- spi IssueUpdated：更新後の status／urgency を追加
- internal：Create に urgency、Update に status／urgency を追加（Command／Request／Service／Controller）
- internal：Response／Converter に status／urgency を追加
- internal：RegisteredIssueExceptionHandler に IllegalStateException → 409 を追加
- Flyway：V20261130113000 で status（VARCHAR(20) NOT NULL DEFAULT 'OPEN'）と urgency（VARCHAR(10)）を追加
- FE：registeredIssueService の型、一覧の状態・緊急度列、登録ダイアログの緊急度、編集ダイアログの状態・緊急度

## テストリスト

- 課題を緊急度つきで登録したとき、状態は未対応となり、緊急度が保持される
- 課題を緊急度なしで登録したとき、緊急度は未設定となる
- 未対応の課題を対応中へ更新したとき、状態が変わり、イベントに状態と緊急度が含まれる
- 未対応の課題を対応済みへ直接更新したとき、IllegalStateException で拒否される
- 却下した課題を更新したとき、IllegalStateException で拒否される
- 対応済みの課題を対応中へ戻したとき、再オープンできる
- 更新で緊急度を変更・解除できる
- （medium）登録→状態更新→再読み込みで状態と緊急度が永続化されている
- （FE）一覧に状態と緊急度のラベルが表示される
- （FE）登録ダイアログで緊急度を選んで登録できる
- （FE）編集ダイアログで状態を変更して更新できる
