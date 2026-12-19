# 設計メモ: カテゴリ・コメント受付設定・フォロー

**仕様**: [spec.md](./spec.md)

**Created**: 2026-12-19

要件定義の会話で合意した、画面とURL、データベースの変更、今回はやらないこと、完成チェックリストをまとめる。`/speckit-plan` の入力として使う。

## カテゴリの値

| コード（DB） | 表示名 |
|---|---|
| `CHEATING` | 浮気 |
| `VALUES` | 価値観 |
| `MONEY` | お金 |
| `CONTACT` | 連絡頻度 |
| `OTHER` | その他 |

## エラー時の応答

| 場面 | 応答 |
|---|---|
| ホームに存在しないカテゴリを指定 | 400 |
| コメントを受け付けない事件にコメントを送信（ログイン中） | 403、保存しない |
| 自分自身へのフォロー | 400、保存しない |
| 存在しないユーザーのページ・フォロー | 404 |
| 未ログインでコメント・フォロー・解除 | ログイン画面へリダイレクト |
| 二重フォロー | エラーにしない（1件のまま） |

## 画面とURL

### 機能1：カテゴリ

- **新しく作るもの：** なし
- **変えるもの：**
  - 投稿画面 `GET /trials/new`、`POST /trials`：カテゴリの選択欄を追加
  - ホーム `GET /`：カテゴリの絞り込みリンクを追加し、`?category=` を受け付ける
  - もっと見る `GET /trials/newest`：`category` を受け付ける
  - 一覧カード（`fragments/trial-list.html`）と詳細 `GET /trials/{id}`：カテゴリを表示

### 機能2：コメント受付の設定

- **新しく作るもの：** なし
- **変えるもの：**
  - 投稿画面 `GET /trials/new`、`POST /trials`：「コメントを受け付ける」チェックボックスを追加（初期値はチェックあり）
  - 詳細画面 `GET /trials/{id}`：受け付けないときは入力欄を隠して案内を表示
  - コメント送信 `POST /trials/{id}/comments`：受け付けない事件なら 403

### 機能3：フォロー

- **新しく作るもの：**
  - ユーザーページ `GET /users/{id}`（だれでも閲覧可）
  - フォロー `POST /users/{id}/follow`、フォロー解除 `POST /users/{id}/unfollow`（ログイン必須、CSRFトークン必須）
- **変えるもの：**
  - マイページ `GET /me`：フォロー中・フォロワーの人数と一覧を追加
  - 一覧カードと詳細 `GET /trials/{id}`：投稿者名とユーザーページへのリンクを追加
  - `SecurityConfiguration`：`GET /users/*` を公開にする

## データベースの変更

既存データがある前提で、機能ごとに1ファイルずつ追加する。制約と索引の名前は、実装時に既存の命名（`chk_`、`idx_`）に揃えた。

### `V5__add_trial_category.sql`

```sql
-- 既存の事件は DEFAULT で 'OTHER' が入る
ALTER TABLE trials ADD COLUMN category VARCHAR(50) NOT NULL DEFAULT 'OTHER';
-- 今後は必ずアプリから値を入れさせるため、初期値を外す
ALTER TABLE trials ALTER COLUMN category DROP DEFAULT;
ALTER TABLE trials ADD CONSTRAINT chk_trials_category
    CHECK (category IN ('CHEATING', 'VALUES', 'MONEY', 'CONTACT', 'OTHER'));
-- カテゴリで絞り込んで新しい順に並べるための索引
CREATE INDEX idx_trials_category_created_at_id ON trials (category, created_at DESC, id DESC);
```

> 初期値を外すため、テストで直接 `INSERT INTO trials` している箇所（2026-12-19 時点で12か所）に `category` を書き足す必要がある。

### `V6__add_trial_allow_comments.sql`

```sql
-- 既存の事件は DEFAULT で TRUE（受け付ける）になる
ALTER TABLE trials ADD COLUMN allow_comments BOOLEAN NOT NULL DEFAULT TRUE;
```

### `V7__create_follows.sql`

```sql
CREATE TABLE follows (
    follower_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    followed_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (follower_id, followed_id),
    CONSTRAINT chk_follows_not_self CHECK (follower_id <> followed_id)
);
-- 「この人のフォロワー」を数える・一覧にするための索引
-- （主キーは follower_id 側の検索にしか効かないため）
CREATE INDEX idx_follows_followed_id ON follows (followed_id);
```

> 二重フォローは主キーで防ぐ。アプリ側は `INSERT ... ON CONFLICT DO NOTHING` でエラーにしない。

## 既存仕様への影響

- `specs/001-romance-trial/spec.md` の FR-011（公開画面で投稿者を匿名化）と、US1 の受け入れ条件5を書き換える。
- 匿名を前提にしたテスト（`PublicTrialControllerTest.anonymousVisitorCanViewTrialDetailsWithoutAuthorUsername` など）を書き換える。

## 今回はやらないこと

### カテゴリ

- 管理画面からカテゴリを追加・変更すること（変えるときはマイグレーションで行う）
- 1つの事件に複数のカテゴリを付けること
- カテゴリごとの専用ページ、件数の表示
- 投稿したあとにカテゴリを変えること（編集機能がないため）

### コメント受付の設定

- 投稿したあとに受付のオン/オフを切り替えること
- コメントを削除・非表示にすること、通報、NGワード
- 「ログインユーザーだけ」など、受付の細かい条件

### フォロー

- 「フォロー中の人の投稿」だけのタイムライン、ホームのタブ
- フォローされたときの通知
- ブロック、非公開アカウント、フォローの承認制
- ユーザーページの投稿や一覧のページ分け（全件表示）
- フォロー・解除のボタンをページ移動なしで動かすこと

## 完成チェックリスト

### DB

- [ ] V5（カテゴリ）、V6（コメント受付）、V7（フォロー）が、空のDBにも既存データのあるDBにもエラーなく適用できる
- [ ] 既存の事件が `category = 'OTHER'`、`allow_comments = TRUE` になっている
- [ ] テストで直接 `INSERT INTO trials` している箇所に `category` を書き足した

### カテゴリ

- [ ] 投稿画面で5つから選べて、未選択や不正な値では保存されない
- [ ] 一覧と詳細にカテゴリが日本語で表示される
- [ ] `/?category=` で絞り込めて、「もっと見る」でも絞り込みが続く。不正な値は 400

### コメント受付

- [ ] チェックボックスが最初からチェックされていて、外すと `FALSE` で保存される
- [ ] 受け付けない事件では入力欄が隠れ、案内が表示される
- [ ] 受け付けない事件へのコメント送信は、直接送っても 403 で保存されない

### フォロー

- [ ] 一覧と詳細に投稿者名が表示され、`/users/{id}` に移動できる
- [ ] `/users/{id}` に名前、人数、全投稿が表示される（未ログインでも見られる）
- [ ] フォロー・解除ができ、二重フォローでもエラーにならず1行のまま
- [ ] 自分へのフォローは 400、存在しないユーザーは 404、未ログインはログイン画面へ
- [ ] `/me` に人数とフォロー中・フォロワーの一覧があり、各ユーザーページに行ける

### 仕様書とテスト

- [ ] `specs/001-romance-trial/spec.md` の FR-011（匿名表示）と関係する受け入れ条件を書き換えた
- [ ] 匿名を前提にしたテストを書き換えた
- [ ] 完成の条件をテストにして、`.\mvnw.cmd test` がすべて通る
