# データモデル: カテゴリ・コメント受付設定・フォロー

**仕様**: [spec.md](spec.md) | **計画**: [plan.md](plan.md) | **日付**: 2026-12-19

既存の V1〜V4 に、V5〜V7 の3つのマイグレーションを追加する。SQL の全文は [design-notes.md](design-notes.md#データベースの変更) にある。ここでは各項目の意味、検証ルール、関係をまとめる。

## 裁判投稿 `trials`（変更）

| 項目 | 型 | 必須 | 初期値 | ルール | 追加 |
|---|---|---|---|---|---|
| `category` | `VARCHAR(50)` | はい | なし（既存行のみ `OTHER`） | `CHEATING` / `VALUES` / `MONEY` / `CONTACT` / `OTHER` のいずれか（`CHECK` 制約） | V5 |
| `allow_comments` | `BOOLEAN` | はい | `TRUE` | なし | V6 |

- 既存の項目（`id`、`author_id`、`title`、`situation`、`claim_a`、`claim_b`、`created_at`）は変更しない。
- どちらの項目も、投稿後に変更する手段はない（編集機能がないため）。
- 索引：`idx_trials_category_created_at_id (category, created_at DESC, id DESC)`（V5）

### カテゴリの値（`TrialCategory`）

| コード | 表示名 | 並び順 |
|---|---|---|
| `CHEATING` | 浮気 | 1 |
| `VALUES` | 価値観 | 2 |
| `MONEY` | お金 | 3 |
| `CONTACT` | 連絡頻度 | 4 |
| `OTHER` | その他 | 5 |

### 検証ルール（投稿時）

| 項目 | 条件 | エラーメッセージ |
|---|---|---|
| `category` | 空ではない | カテゴリを選んでください |
| `category` | 上の5つのコードのいずれか | カテゴリを選んでください |
| `allowComments` | チェックありで `true`、なしで `false` | （エラーなし） |

## フォロー `follows`（新規、V7）

| 項目 | 型 | 必須 | ルール |
|---|---|---|---|
| `follower_id` | `BIGINT` | はい | フォローする人。`users.id` を参照。ユーザー削除時は一緒に削除 |
| `followed_id` | `BIGINT` | はい | フォローされる人。`users.id` を参照。ユーザー削除時は一緒に削除 |
| `created_at` | `TIMESTAMPTZ` | はい | 初期値 `now()`。一覧の並び順（新しい順）に使う |

- 主キー：`(follower_id, followed_id)`。同じ組み合わせは1行だけ（二重フォローを防ぐ）。
- `CHECK (follower_id <> followed_id)`：自分自身はフォローできない。
- 索引：`idx_follows_followed_id (followed_id)`。フォロワーを数える・一覧にするときに使う。

### 状態の移り変わり

```text
未フォロー --(フォローする)--> フォロー中
フォロー中 --(フォローする：二重送信)--> フォロー中（変化なし、エラーなし）
フォロー中 --(フォロー解除)--> 未フォロー
未フォロー --(フォロー解除)--> 未フォロー（変化なし、エラーなし）
```

## 関係

```text
users 1 ──< trials        （投稿する：author_id）
users 1 ──< follows       （フォローする側：follower_id）
users 1 ──< follows       （フォローされる側：followed_id）
trials 1 ──< votes / likes / comments（既存。事件の削除時に一緒に削除）
```

ER 図：`docs/er-diagram.png`

## 画面用の読み取りモデル（Java の record）

| モデル | 変更 | 追加・変更する項目 |
|---|---|---|
| `TrialSummary` | 変更 | `authorId`、`authorName`、`category`（`TrialCategory`） |
| `TrialDetail` | 変更 | `authorId`、`authorName`、`category`、`allowComments` |
| `MyPage` | 変更 | `followingCount`、`followerCount`、`following`（一覧）、`followers`（一覧） |
| `UserProfile` | 新規 | `id`、`username`、`followingCount`、`followerCount`、`trials`（全件）、`followedByViewer`（閲覧者がフォロー中か） |
| `UserLink` | 新規 | `id`、`username`（フォロー中・フォロワー一覧の1行） |
