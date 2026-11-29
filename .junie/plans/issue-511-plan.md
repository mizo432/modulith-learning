# Issue #511 残件対応計画: コメントのネスト深さを1階層に制限する

## 背景
#511（コメントスレッド backend）は大半が実装済み（parentComment、親の存在・同一アイテム・自己参照の検証、一覧の parentId/hasReplies、子返信ありの削除禁止）。唯一の未実装は「返信の返信は許可しない（ネスト1階層まで）」の検証。

## テストリスト
- 親コメントが返信（親を持つ）のとき、IllegalArgumentException がスローされ、保存されない
- 既存の親なし追加・返信追加・各検証テストが引き続き通る

## 変更
- AddBacklogItemCommentCommandServiceTest に shouldThrowWhenParentIsReply を追加（Red を確認）
- AddBacklogItemCommentCommandService の親検証に「親が親を持つ場合はエラー」を追加
