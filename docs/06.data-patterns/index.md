table patterns
=====
AI の進化、本当にすごいですよね。コードの補完どころか、機能まるごとの実装まで任せられるようになりました。テーブル設計も例外ではなく、「ある機能のテーブルを作って」と頼めば、数秒で
CREATE TABLE 文ができあがります。

でも、そのテーブル定義を「これで大丈夫」と言い切れるでしょうか？
今回は、その判断の物差しとして、新規プロダクト開発でテーブル設計を任されたときに押さえておきたい定番パターンを紹介します。対象はアプリケーションを支える
DB の設計です。DWH(データウェアハウス)や分析基盤のテーブル設計は前提が違うので、この限りではありません。

# AI が書く時代でも、設計は人間の仕事

テーブル設計も AI に任せちゃえばいいかというと、私はむしろ逆で、AI
が書く量が増えるほどテーブル設計の重みは増すと思っています。理由は3つあります。

コードは作り直せるけど、データは作り直せない
AI
のおかげで、コードは「気に入らなければ書き直せばいい」ものになりつつあります。でもテーブルはそうはいきません。本番にデータが入った瞬間から、設計を変えるにはデータ移行がついて回ります。間違った設計で溜まったデータは、あとから復元できないこともあります。作り直しが安くなった世界で、作り直しが高いままの部分。それが
DB です。

AI は「よくある書き方」を、そのまま出してくる
何も考えずに「注文機能のテーブル作って」と頼むと、status 列を上書きする設計や deleted_at
の論理削除が、さも当然のように出てくることがあります。世の中でよく見かける書き方だからこそ、ですよね。動くし、一見正しそうに見える。でも、この記事で紹介する「あとからつらくなるやつ」そのものだったりします。

生成されたマイグレーションを見て「これ、半年後に困るやつだ」と気づけるかどうか。実装を AI
に任せるほど、人間にはその目利きが求められます。

# スキーマは AI への一番強いコンテキストになる

AI は既存のテーブル定義を読んでコードを書きます。テーブル名や関係が素直だと、意図を汲んだコードが出てきやすくなります。favorites
や order_events のように名前が付いていれば、それだけで「何を表すテーブルか」が伝わります。

さらに、外部キー・UNIQUE・CHECK などの制約は、AI が書いたコードの間違いを DB
側で弾いてくれる最後の砦でもあります。レビューをすり抜けたバグがあっても、制約に反するデータは入りません。AI
と一緒に開発するなら、この安心感はかなり大きいです。

つまり AI駆動開発では、人間が手を動かす場所が「実装」から「設計とレビュー」に移っていきます。では、AI
が出してきたテーブル定義を、何を物差しにしてレビューすればいいのか。ここからが本題です。

テーブル設計の8割は4パターンでできている(体感)
AI が出してきたマイグレーションを前にしたときや、新規開発で「じゃあテーブル設計よろしく」と言われたとき、「これで本当に大丈夫かな……」と手が止まったこと、ありませんか？
私はあります。何度も。

でも実際のところ、出てくるテーブルのほとんどは「1対多」「多対多」「時間軸(時間とともに変わるデータ)
」「階層」の4つの組み合わせでなんとかなります。逆に言うと、この4つさえ押さえておけば、新規開発の8割くらいは怖くありません。

この記事では、前半で、EC サイトを題材にその4つの定番パターンを紹介します。どれも「ついやりがちな『あとからつらくなるやつ』
(アンチパターン)→ メリットとデメリット → それでもアリなケース →
じゃあどうするか」の順で見ていきます。後半は、4パターン以外でよくある罠と、この記事で扱わないことをまとめました。なお、ジェイウォークや
EAV のようなアンチパターンの名前は『SQLアンチパターン』[1]のものです。

!
この「8割」は統計に基づく数字ではありません。いくつかのプロジェクトを経験してきた、あくまで私の体感です。

SQL は PostgreSQL 前提で書いていますが、考え方自体はどの RDB(リレーショナルデータベース)
でも同じです。また、コードは説明用の断片なので、上から順に流しても動きません。

パターン EC サイトだと 扱う関係
ヘッダ・明細 注文と注文明細 1対多
中間テーブル 商品とタグ 多対多
履歴・状態遷移 注文ステータス、価格改定、退会 時間軸
木構造 大・中・小カテゴリ 階層
パターン1：ヘッダ・明細(1対多)
親(ヘッダ)が1件に、子(明細)がぶら下がる形です。注文と注文明細、請求書と請求明細、カートとカートの中身。業務系だと一番よく見るやつですね。

あとからつらくなるやつ：マスタを参照しっぱなし
正規化をちゃんと意識している人ほど、「明細には商品IDだけ持たせて、価格や商品名はマスタ(ここでは商品テーブル
products)から JOIN すればいいよね」となりがちです。気持ちはすごく分かります。

```plantuml
entity order_items{
*    id         BIGSERIAL
    order_id   BIGINT
    product_id BIGINT
    quantity   INT
}
```

```sql
-- NG：明細が商品IDしか持っていない
CREATE TABLE order_items
(
    id         BIGSERIAL PRIMARY KEY,
    order_id   BIGINT NOT NULL REFERENCES orders (id),
    product_id BIGINT NOT NULL REFERENCES products (id),
    quantity   INT    NOT NULL
);

```

```sql
-- 注文金額を出すたびにマスタの「今の価格」を見ている
SELECT oi.order_id, SUM(p.price * oi.quantity)
FROM order_items oi
         JOIN products p ON p.id = oi.product_id
GROUP BY oi.order_id;

```

メリット・デメリット
メリット

テーブルがシンプルで、データの重複がない
マスタを直せば全画面に反映される(誤字の修正などはむしろ便利)
デメリット

商品を値上げした瞬間、過去の注文の金額まで変わる
商品名を変えると、過去の領収書の表記まで変わる
商品を削除(販売終了)しようとしても、過去の注文が参照しているので消せないし、販売終了フラグで絞り込むと、今度は過去の注文が表示できなくなる
「先月買ったときより高くなってるんだけど？」という問い合わせが来て、調べたらマスタの価格改定が過去の注文にまで効いていた……なんて地獄は避けたいところです。

注文は「その時点で、何を、いくらで買ったか」という事実の記録です。マスタの今の値に引きずられちゃダメなんですよね。

それでもアリなケース

商品画像や商品説明のように、「過去の注文でも今の情報を見せたい」項目は参照のままでOKです。全部コピーする必要はなく、変わってほしくない値だけコピーすれば十分です。

じゃあどうするか：値をコピーして持つ
明細に、注文時点の単価と商品名をコピーして持たせちゃいましょう。product_id は「どの商品だったか」を辿れるように残しておきます。

```plantuml
entity orders{
*    id           BIGSERIAL
    customer_id  BIGINT
    ordered_at   TIMESTAMPTZ
    total_amount INT
}
entity order_items{
*    order_id     BIGINT
*    line_no      INT
    product_id   BIGINT
    product_name TEXT
    unit_price   INT
    quantity     INT
}

```

```sql
CREATE TABLE orders
(
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT      NOT NULL REFERENCES customers (id),
    ordered_at   TIMESTAMPTZ NOT NULL,
    total_amount INT         NOT NULL -- 確定した合計金額(円)
);

CREATE TABLE order_items
(
    order_id     BIGINT NOT NULL REFERENCES orders (id),
    line_no      INT    NOT NULL,
    product_id   BIGINT NOT NULL REFERENCES products (id),
    product_name TEXT   NOT NULL, -- 注文時点の商品名
    unit_price   INT    NOT NULL, -- 注文時点の単価(円)
    quantity     INT    NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, line_no)
);

```

ポイントは2つだけです。

事実はコピーして固定する。
「コピーしたら正規化違反では？」と思うかもしれませんが、大丈夫です。正規化は「同じ事実を二重に持たない」ためのもの。注文時の価格と今の価格は別の事実なので、コピーしてOKです。orders
の total_amount も同じ考え方で、送料や割引を反映した確定額を、明細から計算し直さずにそのまま持っています。
明細の主キーは親IDと行番号の組にする。 明細は親なしでは存在しないので、(order_id, line_no) で十分です。
迷ったら「あとでマスタが変わったとき、この値も一緒に変わってほしい？」と自分に聞いてみてください。変わってほしくないなら、コピーして持つのが正解です。

パターン2：中間テーブル(多対多)
1つの商品にタグがいくつも付いて、1つのタグもいろんな商品に付く。こういう多対多の関係は、間に中間テーブルを挟んで表します。

あとからつらくなるやつ：カンマ区切りで持つ(ジェイウォーク)
「タグくらいなら文字列でいいでしょ」と、ついやっちゃうやつです。

```plantuml
entity products{
*    id      BIGSERIAL
    name    TEXT
    tag_ids TEXT
}
```

```sql
-- NG：タグIDをカンマ区切りの文字列で持つ
CREATE TABLE products
(
    id      BIGSERIAL PRIMARY KEY,
    name    TEXT NOT NULL,
    tag_ids TEXT -- '3,7,12'
);

```

```sql
-- タグ7の商品を探す
SELECT *
FROM products
WHERE tag_ids LIKE '%7%';

```

メリット・デメリット
メリット

テーブルが1つで済み、実装がとにかく楽
1回の SELECT で全部取れる
並び順をそのまま保持できる
デメリット

LIKE '%7%' だと、タグ17やタグ70にも引っかかる
通常のインデックスが効かないので、商品が増えるほど遅くなる
外部キーが張れないので、存在しないタグIDも普通に入る
「タグ7だけ外したい」だけで文字列操作が必要になる
最初は楽なんですけど、あとからじわじわ効いてきます。

それでもアリなケース

検索・集計・JOIN に一切使わず、画面に表示するだけの値なら許容範囲です。また最近は、カンマ区切りの文字列ではなく
PostgreSQL の配列型や JSONB で持つ選択肢もあります。GIN インデックスを張れば検索もできます
(ただし外部キーは張れないので、整合性は自分で守る必要があります)。

じゃあどうするか：中間テーブルを作る
商品とタグの組み合わせを1行で持つ中間テーブルを素直に作りましょう。

```plantuml
entity tags{
*    id   BIGSERIAL
    name TEXT
}
entity  product_tags{
*    product_id BIGINT
*    tag_id     BIGINT
}
```

```sql
CREATE TABLE tags
(
    id   BIGSERIAL PRIMARY KEY,
    name TEXT NOT NULL UNIQUE
);

CREATE TABLE product_tags
(
    product_id BIGINT NOT NULL REFERENCES products (id),
    tag_id     BIGINT NOT NULL REFERENCES tags (id),
    PRIMARY KEY (product_id, tag_id)
);

```

地味に大事なのが、主キーを (product_id, tag_id) の複合キーにしているところ。中間テーブルにもとりあえず
id 列を付けて、ユニーク制約を張り忘れると、同じタグが二重に付いちゃいます
(『SQLアンチパターン』でいう「IDリクワイアド」)。サロゲートキー派(id
のような連番の代理キーを主キーにする派)の人も、UNIQUE (product_id, tag_id) だけは忘れずに張っておきましょう。

属性が付いたら「関連エンティティ」に昇格させる
中間テーブルに列が増えてきたら、それはもうただの「つなぎ」じゃありません。ちゃんと名前を付けてあげましょう。

たとえば「会員が商品をお気に入り登録する」関係。最初は customer_products
で十分ですが、登録日時や値下がり通知の設定が付いたあたりで、これはもう「お気に入り」という立派なエンティティです。

```plantuml
entity  favorites{
*    customer_id    BIGINT
*    product_id     BIGINT
    notify_on_sale BOOLEAN
    created_at     TIMESTAMPTZ
}
```

```sql
CREATE TABLE favorites
(
    customer_id    BIGINT      NOT NULL REFERENCES customers (id),
    product_id     BIGINT      NOT NULL REFERENCES products (id),
    notify_on_sale BOOLEAN     NOT NULL DEFAULT false,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (customer_id, product_id)
);

```

A_B みたいな名前じゃなくて、お気に入り・在籍・参加・契約……みたいな自然な名前が付けられたら、それは関連エンティティです。名前が付くと、アプリ側のモデルや
API の設計も不思議とスッキリします。

迷ったら「1つの列に複数の値を詰めようとしている？」と自分に聞いてみてください。詰めようとしているなら、中間テーブルの出番です。

パターン3：履歴・状態遷移(時間軸)
4つの中で、一番「やってるチーム」と「やってないチーム」で差が出るのがここだと思っています。考え方はシンプルで、UPDATE
で上書きしないで、出来事を INSERT する。これだけです。EC
サイトだと、注文ステータス・価格改定・退会あたりが該当します。ここでは「状態が変わる」場面と「消す」場面の2つを見ていきます。見た目は違いますが、根っこは同じで「上書きや削除で事実を消さない」ことです。あわせて、価格のように期間で変わる値の持ち方にも触れます。

あとからつらくなるやつ：ステータス列の上書き

```sql
-- NG：状態が変わるたびに UPDATE
UPDATE orders
SET status = 'shipped'
WHERE id = 1001;

```

メリット・デメリット
メリット

今の状態が1列で分かり、クエリが簡単で速い
テーブルが増えない
デメリット

いつ発送されたのかが残らない
キャンセル前に何の状態だったのか分からない
「いつ」を残そうとすると paid_at、shipped_at、cancelled_at……と列がどんどん増えていく
それでもアリなケース

「公開／非公開」の切り替えのように、過去の状態を誰も気にしないものは上書きで十分です。目安は「いつ変わったのか、誰かに聞かれる可能性があるか」です。

じゃあどうするか：イベントテーブル
状態が変わったことを「出来事」として、1行ずつ積んでいきます。

```plantuml
entity order_events{
*    id          BIGSERIAL
    order_id    BIGINT
    event_type  TEXT
    occurred_at TIMESTAMPTZ
}
```

```sql
CREATE TABLE order_events
(
    id          BIGSERIAL PRIMARY KEY,
    order_id    BIGINT      NOT NULL REFERENCES orders (id),
    event_type  TEXT        NOT NULL
        CHECK (event_type IN ('placed', 'paid', 'shipped', 'delivered', 'cancelled')),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 各注文の現在のステータス = 最新のイベント
SELECT DISTINCT ON (order_id) order_id, event_type, occurred_at
FROM order_events
ORDER BY order_id, occurred_at DESC, id DESC;

```

「毎回これを引くの重くない？」と思ったら、orders
に現在のステータスをキャッシュとして持たせちゃってOKです。ただ、正しい値の出どころはあくまでイベントテーブル、という線引きだけは守っておきましょう。

期間で変わる値：有効期間を持たせる
価格みたいに「この期間だけ有効」な値は、有効期間付きの行で管理するのがおすすめです。来週からのセール価格を先に仕込んでおく、なんてこともそのままできます。なお、価格の履歴があっても、パターン1の明細へのコピーは残します。割引やクーポンで実際の販売額は定価と違うことがあり、注文で確定した金額は明細にしか残らないからです。

```plantuml
entity product_prices{
*    product_id BIGINT
*    valid_from TIMESTAMPTZ
    price      INT
    valid_to   TIMESTAMPTZ
}
```

```sql
CREATE TABLE product_prices
(
    product_id BIGINT      NOT NULL REFERENCES products (id),
    price      INT         NOT NULL CHECK (price >= 0),
    valid_from TIMESTAMPTZ NOT NULL,
    valid_to   TIMESTAMPTZ, -- NULL = 終了日未定
    PRIMARY KEY (product_id, valid_from)
);

-- 現在の価格
SELECT price
FROM product_prices
WHERE product_id = 42
  AND valid_from <= now()
  AND (valid_to IS NULL OR now() < valid_to);

```

期間がかぶらないことまで DB に保証させたいなら、PostgreSQL の排他制約(EXCLUDE USING gist)
が使えます。ただし、product_id のような整数列と組み合わせるには btree_gist 拡張が必要です。

あとからつらくなるやつ：論理削除フラグ
退会した会員に deleted_at を入れて「消したことにする」やつです。みんな一度はやったことがあるんじゃないでしょうか
(私はあります)。

````sql
-- NG
ALTER TABLE customers
    ADD COLUMN deleted_at TIMESTAMPTZ;

````

メリット・デメリット
メリット

間違えて消しても、すぐに戻せる
関連する注文などのデータがそのまま残る
UPDATE 1本で済むので実装が楽
デメリット

同じメールアドレスで再登録しようとすると、email のユニーク制約に引っかかる
全部のクエリに WHERE deleted_at IS NULL が要る。1か所でも書き忘れたらバグ
削除済みの会員にも外部キーが普通に通るので、制約が守ってくれない
それでもアリなケース

記事やファイルの「ゴミ箱から復元」のように、復元そのものが機能として必要な場合は論理削除が素直です。ユニーク制約の問題は、PostgreSQL
なら部分ユニークインデックス(CREATE UNIQUE INDEX ... WHERE deleted_at IS NULL)で回避できます。

じゃあどうするか：退会を出来事として分ける
「会員という存在」と「ログインできるアカウント」を分けて、退会は出来事として記録します。

```plantuml
entity customers{
*    id         BIGSERIAL
    created_at TIMESTAMPTZ
}
entity customer_accounts{
*    customer_id BIGINT
    email       TEXT
    name        TEXT
}
entity customer_withdrawals{
*    customer_id  BIGINT
    withdrawn_at TIMESTAMPTZ
    reason       TEXT
}
```

```sql
-- 会員そのもの。注文などから参照されるので消さない
CREATE TABLE customers
(
    id         BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 有効なアカウントだけがここにある
CREATE TABLE customer_accounts
(
    customer_id BIGINT PRIMARY KEY REFERENCES customers (id),
    email       TEXT NOT NULL UNIQUE,
    name        TEXT NOT NULL
);

-- 退会という出来事
CREATE TABLE customer_withdrawals
(
    customer_id  BIGINT PRIMARY KEY REFERENCES customers (id),
    withdrawn_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    reason       TEXT
);

```

退会したら customer_withdrawals に INSERT して、customer_accounts の行は
DELETE。これでメールアドレスが空くので再登録もできますし、過去の注文は customers
を見たままちゃんと残ります。アカウント側を消すのは、メールアドレスや名前といった個人情報を退会後まで残さないためです。再登録した場合は、新しい
customers の行として作ります。

ただし、orders は customers を参照しているので、外部キーだけでは退会済みの会員からの新しい注文を弾けません。注文を受けるときは、customer_accounts
に行があることを確認しましょう。

迷ったら「この行を UPDATE や DELETE したとき、変更前の値をあとで誰かが知りたくなる？」と考えてみてください。なりそうなら、上書きや削除じゃなくて
INSERT です。

パターン4：木構造(階層)
EC サイトだと、「ファッション > メンズ > ジャケット」みたいな大・中・小カテゴリが必ずと言っていいほど出てきます。組織図やコメントのスレッドも同じ形ですね。

あとからつらくなるやつ：階層を列で固定する
「うちは3階層だから」と、階層の数だけ列を並べちゃうやつです。

```plantuml
entity products{
*    id              BIGSERIAL
    name            TEXT
    large_category  TEXT
    middle_category TEXT
    small_category  TEXT
}
```

```sql
-- NG：大・中・小を列で持つ
CREATE TABLE products
(
    id              BIGSERIAL PRIMARY KEY,
    name            TEXT NOT NULL,
    large_category  TEXT,
    middle_category TEXT,
    small_category  TEXT
);

```

メリット・デメリット
メリット

JOIN も再帰もなしで、1行で全階層が取れる
「大カテゴリ別の売上」のような階層ごとの集計が簡単
見たまんまなので分かりやすい
デメリット

「やっぱり4階層目が欲しい」と言われた瞬間、ALTER TABLE と関連コードの修正が必要になる
カテゴリによって深さが違う(2階層で終わる枝もある)と、空の列だらけになる
カテゴリ名を変えると、商品の行を全部更新することになる
それでもアリなケース

年・月・日のように、階層の深さが仕様として絶対に変わらないものは列で持って問題ありません。分析用に階層を横に展開した集計テーブルも、この形がよく使われます。

じゃあどうするか：親を指す列を持つ(隣接リスト)
カテゴリを独立したテーブルにして、各行に「親は誰か」を持たせます。自分自身を参照するのがポイントです。

```plantuml
entity categories{
*    id        BIGSERIAL
    parent_id BIGINT
    name      TEXT
}
```

```sql
CREATE TABLE categories
(
    id        BIGSERIAL PRIMARY KEY,
    parent_id BIGINT REFERENCES categories (id), -- NULL = 最上位
    name      TEXT NOT NULL
);

-- 商品は一番下のカテゴリだけ持てばOK
ALTER TABLE products
    ADD COLUMN category_id BIGINT REFERENCES categories (id);

-- あるカテゴリ配下を、深さに関係なく全部取る
WITH RECURSIVE sub AS (SELECT id, parent_id, name
                       FROM categories
                       WHERE id = 10
                       UNION ALL
                       SELECT c.id, c.parent_id, c.name
                       FROM categories c
                                JOIN sub ON c.parent_id = sub.id)
SELECT *
FROM sub;

```

階層が何段になっても、テーブル定義はそのまま。配下をまとめて取りたいときは、再帰 CTE(WITH RECURSIVE)
で辿れます。カテゴリのように件数がそこまで多くない木なら、たいていこれで十分です。ちなみにこの形は、『SQLアンチパターン』では「ナイーブツリー」としてアンチパターン側で紹介されています。ただ、再帰
CTE が使える今なら、カテゴリ程度の木には十分実用になります。

読み取りが重くなってきたら：クロージャテーブル
「このカテゴリ配下の商品を全部」のような検索が頻繁に走って重くなってきたら、祖先と子孫の組み合わせを全部持っておくクロージャテーブルを検討します。

```plantuml
entity category_paths {
* ancestor_id   BIGINT,
* descendant_id BIGINT,
depth INT

}
```

```sql
CREATE TABLE category_paths
(
    ancestor_id   BIGINT NOT NULL REFERENCES categories (id),
    descendant_id BIGINT NOT NULL REFERENCES categories (id),
    depth         INT    NOT NULL, -- 0 = 自分自身
    PRIMARY KEY (ancestor_id, descendant_id)
);

-- カテゴリ10配下のカテゴリが、再帰なしの1発で取れる
SELECT descendant_id
FROM category_paths
WHERE ancestor_id = 10;

```

その代わり、カテゴリを追加・移動するたびにこのテーブルも更新する必要があります。最初から入れるより、「隣接リストで始めて、困ったら足す」くらいがちょうどいいと思います。

迷ったら「この階層、深さは将来も絶対変わらない？」と自分に聞いてみてください。断言できないなら、列を並べずに
parent_id です。

その他よくある罠
4パターン以外でも、わりとよく見かけるやつをサクッと紹介します。

ポリモーフィック関連
「レビューは商品にもショップにも付けたい。じゃあ参照先の種類とIDを列で持てばいいのでは？」という、一見賢そうな設計です。

```plantuml
entity reviews{
*    id          BIGSERIAL
    target_type TEXT
    target_id   BIGINT
    rating      INT
    body        TEXT
}

```

```sql
-- NG
CREATE TABLE reviews
(
    id          BIGSERIAL PRIMARY KEY,
    target_type TEXT   NOT NULL, -- 'product' or 'shop'
    target_id   BIGINT NOT NULL, -- 外部キーが張れない
    rating      INT    NOT NULL,
    body        TEXT
);

```

target_id は行ごとに参照先のテーブルが変わるので、外部キー制約を張れません。存在しないIDも平気で入ります。素直に
product_reviews と shop_reviews に分けちゃいましょう。共通部分が多いなら、親テーブル reviews
にまとめて各子テーブルから参照する形でもOKです。

メリット：テーブル1つでレビューをまとめて扱える。Rails の Active Record など、ORM(O/R マッパー)
が標準でサポートしていることも多く、実装が楽
それでもアリなケース：操作ログや通知のように、参照先が消えても困らず、整合性より柔軟さを優先したいデータ
EAV(Entity-Attribute-Value)
「商品ごとに属性がバラバラだから、属性名と値のペアで縦に持っちゃおう」という設計です。万能感があって魅力的に見えるんですよね。

```plantuml
entity product_attributes{
    product_id BIGINT
    attr_name  TEXT
    attr_value TEXT
}
```

```sql
-- NG
CREATE TABLE product_attributes
(
    product_id BIGINT NOT NULL,
    attr_name  TEXT   NOT NULL, -- 'color', 'size', 'weight', 'release_date' ...
    attr_value TEXT
);

```

でも値は全部文字列になるので、NOT NULL
も範囲チェックも効きません。商品を1件表示するだけで縦持ち→横持ちの変換が必要になって、だんだんつらくなってきます。全商品共通の属性は普通に列にして、カテゴリ固有のものだけ
JSONB 列かカテゴリ別テーブルに逃がすのが現実的です。

メリット：列を追加せずに属性をいくらでも増やせる
それでもアリなケース：管理者が項目を自由に追加できる「カスタム項目」機能。ただし今なら JSONB
で同じことをもっと素直にできる場合が多い
金額を FLOAT で持つ
浮動小数点数は 0.1 + 0.2 がきっちり 0.3 にならない世界の住人です。税込計算や合計金額が1円ずれて、経理の人に怪訝な顔をされます。金額は
NUMERIC / DECIMAL、円しか扱わないなら整数型で持ちましょう。

メリット：計算が速く、扱える値の範囲が広い
それでもアリなケース：緯度経度やセンサーの値、スコアなど、金額以外で多少の誤差が許される値

この記事で扱わないこと
今回は入れていないけど、そのうち必要になりそうなテーマです。出てきたら個別に調べてみてください。

マルチテナント：複数ショップを1つのシステムで動かすケース。全テーブルに tenant_id を持たせるか、スキーマや
DB ごと分けるかの選択になります
集計テーブル：売上レポートなど、読み取りを速くするためにあえて非正規化するもの。マテリアライズドビューや日次バッチで作ります

# まとめ

テーブル設計で迷ったら、とりあえずこの問いを自分に投げてみてください。

パターン 自分に聞くこと Yes なら
ヘッダ・明細 マスタが変わっても、この値はそのまま残したい？ 値をコピーして持つ
中間テーブル 1つの列に複数の値を詰めようとしている？ 中間テーブルにする
(名前が付く関係なら関連エンティティに)
履歴・状態遷移 上書き・削除する前の値を、あとで知りたくなりそう？ UPDATE じゃなく INSERT
木構造 階層の深さ、将来変わるかも？ parent_id で親を指す
新規開発のテーブルは、だいたいこの4つの組み合わせで乗り切れます。まずは設計レビューのチェック項目として使ってみてもらえるとうれしいです。
