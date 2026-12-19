# Contract: HTTP エンドポイント

**Feature**: [../spec.md](../spec.md)

新しい URL は作らない。既存の 3 つの振る舞いを変える。

## GET /trials/{id}（事件ページ）

| 項目 | 内容 |
|------|------|
| 認証 | 不要（`SecurityConfiguration` で permitAll 済み） |
| 処理 | `PublicTrialController.detail` が `TrialQueryService.findBalanceView(trialId, viewerId)` を呼び、モデルに `balance`（`BalanceView`）を追加する。`viewerId` は未ログインなら空 |
| 成功 | 200。`trial/detail` に天秤（[balance-fragment.md](./balance-fragment.md)）を含む |
| 事件がない | 404（既存どおり） |
| 変更点 | 旧来の `data-testid="vote-form"` のラジオボタンフォームと、`data-testid="vote-results-link"` のリンクを削除する |

## POST /trials/{id}/vote（投票）

| 項目 | 内容 |
|------|------|
| 認証 | 必要。未ログインは Spring Security がログイン画面へリダイレクトする（既存どおり） |
| CSRF | 必要。フォームの hidden input `_csrf` を送る（Thymeleaf の `th:action` が自動で入れる） |
| 入力 | `choice` = `A_BAD` / `B_BAD` / `NEITHER`（押されたボタンの `name`/`value`） |
| 成功 | **302 → `/trials/{id}#balance-vote`**（旧：`/trials/{id}/results`） |
| choice が不正 | 400（既存どおり） |
| 投稿者本人 | 403（既存の `AuthorVoteForbiddenException`） |
| 事件がない | 404（既存どおり） |

JS からの送信も同じ URL・同じ形式。`fetch` はリダイレクトを自動で追い、最終的に事件ページの HTML（200）を受け取る。JS はその中の `#balance-vote` を使う（[balance-fragment.md](./balance-fragment.md)）。

| JS が受け取る結果 | JS の扱い |
|--------------------|-----------|
| 200 で、最終 URL のパスが `/trials/{id}` | `#balance-vote` を差し替える |
| 200 で、最終 URL のパスが `/login` | 「ログインの有効期限が切れました。もう一度ログインしてください。」 |
| 403 | 「自分の裁判には投票できません。」 |
| 404 | 「この裁判は見つかりませんでした。」 |
| その他・通信エラー | 「投票できませんでした。時間をおいて再度お試しください。」 |

## GET /trials/{id}/results（旧結果ページ）

| 項目 | 内容 |
|------|------|
| 認証 | 不要（permitAll を残す） |
| 事件がある | **301 → `/trials/{id}`** |
| 事件がない | 404（「裁判が見つかりません」のエラーページ） |
| 削除 | `templates/trial/results.html`、およびモデル属性 `results` / `showChart` / `noVotesMessage` を使う表示 |
