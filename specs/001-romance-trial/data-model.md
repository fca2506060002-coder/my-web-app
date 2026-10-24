# データモデル: 恋愛裁判 MVP

DB は PostgreSQL 17 とし、DDL は Flyway の版管理 SQL で導入する。下記は論理設計であり、実行用マイグレーションではない。

## エンティティ

### users（会員）

| 属性 | 型・制約 | 意味 |
|---|---|---|
| `id` | `bigint` 主キー、生成値 | 内部の会員識別子 |
| `username` | `varchar(30)` NOT NULL | 表示用のユーザー名。前後空白を除去した値 |
| `username_normalized` | `varchar(30)` NOT NULL UNIQUE | 前後空白を除去し、ロケール非依存で小文字化した一意判定値 |
| `password_hash` | `varchar(255)` NOT NULL | Argon2id 等の適応型ハッシュ。平文を保存しない |
| `created_at` | `timestamptz` NOT NULL | アカウント作成日時 |

- `username` は1〜30文字、空白のみ不可。正規化した値の一意制約で大小文字・前後空白違いの重複を防ぐ。
- パスワードは8〜128文字。ハッシュ化前の値は保存・ログ出力しない。
- ユーザー削除は MVP の機能外。ユーザー行は投稿・投票・いいねの参照元として保持する。

### trials（裁判投稿）

| 属性 | 型・制約 | 意味 |
|---|---|---|
| `id` | `bigint` 主キー、生成値 | 裁判識別子 |
| `author_id` | `bigint` NOT NULL、`users.id` 外部キー | 投稿者。公開表示では使わず、権限判定に使う |
| `title` | `varchar(100)` NOT NULL | 1〜100文字 |
| `situation` | `varchar(1000)` NOT NULL | 状況説明、1〜1000文字 |
| `claim_a` | `varchar(500)` NOT NULL | A 側の主張、1〜500文字 |
| `claim_b` | `varchar(500)` NOT NULL | B 側の主張、1〜500文字 |
| `created_at` | `timestamptz` NOT NULL | 投稿日時、新着順表示に使う |

- 各文字列は前後空白を整え、空白のみを拒否する。文字数は Java のコードポイント数と DB の文字数判定を揃える。
- CHECK 制約でも文字数・空白のみを検査する。NOT NULL と CHECK の両方を用いる。
- 投稿の編集 UI / 更新処理は作らない。削除は投稿者本人だけ許可する。
- `created_at DESC, id DESC` の複合インデックスで安定した新着順ページングを支える。

### votes（投票）

| 属性 | 型・制約 | 意味 |
|---|---|---|
| `user_id` | `bigint` NOT NULL、`users.id` 外部キー | 投票者 |
| `trial_id` | `bigint` NOT NULL、`trials.id` 外部キー | 対象の裁判 |
| `choice` | 制約付き文字列、NOT NULL | `A_BAD`、`B_BAD`、`NEITHER` のいずれか |
| `created_at` | `timestamptz` NOT NULL | 初回投票日時 |
| `updated_at` | `timestamptz` NOT NULL | 最終投票変更日時 |

- `(user_id, trial_id)` を複合主キーにし、1ユーザーにつき1裁判1票を DB でも保証する。
- 再投票は `choice` と `updated_at` を同一行で更新する。
- 投稿者本人の投票を Service の認可条件で拒否する。結果集計は3選択肢ごとに票数を数え、全票数を分母に整数％へ四捨五入する。
- `trial_id` の外部キーは裁判削除時に CASCADE する。

### likes（いいね）

| 属性 | 型・制約 | 意味 |
|---|---|---|
| `user_id` | `bigint` NOT NULL、`users.id` 外部キー | いいねした会員 |
| `trial_id` | `bigint` NOT NULL、`trials.id` 外部キー | 対象の裁判 |
| `created_at` | `timestamptz` NOT NULL | いいね日時 |

- `(user_id, trial_id)` を複合主キーとし、同じ会員が同じ裁判に重複していいねできないようにする。
- いいねの追加と解除は別個の目標状態として処理する。追加時は競合を安全に扱い、解除時は該当行を削除する。
- 投稿者本人のいいねは Service で拒否する。公開件数は未ログイン利用者にも表示する。
- `trial_id` の外部キーは裁判削除時に CASCADE する。

## 関係とライフサイクル

- `users 1 ─ N trials`、`users 1 ─ N votes`、`users 1 ─ N likes`。
- `trials 1 ─ N votes`、`trials 1 ─ N likes`。投票・いいねは会員と裁判の組み合わせごとに0件または1件。
- 裁判投稿は作成後に編集しない。投稿者本人が削除した場合、裁判に従属する投票といいねは CASCADE 削除し、公開一覧・結果・件数から除外する。
- 公開用問い合わせは投稿者のユーザー名を取得・表示しない。所有者判定に限り `author_id` を使う。
- 個人情報を記載しない注意喚起は投稿フォームで表示する。報告、運営者レビュー、非公開状態の列や権限は MVP に設けない。

## トランザクション境界

- 投票の初回作成・既存票更新は `(user_id, trial_id)` の一意制約と一つの短い書き込み処理で整合させる。
- いいね目標状態の反映は Service トランザクションで行い、リクエスト再送が二重反転にならないようにする。
- 投稿削除は認証ユーザー ID を条件に含む削除を行い、外部キー CASCADE と同じトランザクションで完了させる。
- 投票集計は投稿が存在する場合に3選択肢すべてを返し、合計0件なら割合を計算しない。
