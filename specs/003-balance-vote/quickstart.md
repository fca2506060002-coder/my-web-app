# Quickstart: 天秤投票の動作確認

**Feature**: [spec.md](./spec.md) | **Contracts**: [contracts/](./contracts/) | **Data model**: [data-model.md](./data-model.md)

実装後に、この手順で「完成したか」を確かめる。

## 前提

- Docker が動いている（テストの Testcontainers とローカルの PostgreSQL に使う）
- `.env.example` を元にした `.env` があり、`compose.yaml` で DB を起動できる

## 1. 自動テスト

```powershell
./mvnw test
```

期待する結果：すべて成功。特に次のテストが含まれていること。

| テスト | 確かめること |
|--------|--------------|
| `BalanceVerdictCalculatorTest` | [data-model.md](./data-model.md) の「テスト用の表」の全行で、判決と傾きが一致する |
| `TrialQueryServiceTest` | 未ログイン・投稿者・未投票・投票済みの 4 通りで `canVote` と `showResults` が表どおり |
| `VoteRepository` の `findChoice` のテスト | 投票なしで空、投票ありで値、変更後は新しい値 |
| `PublicTrialControllerTest` | 4 通りの見え方で、[balance-fragment.md](./contracts/balance-fragment.md) の要素が出る／出ない。`vote-results-link` がない。`/trials/{id}/results` が 301 で `/trials/{id}` へ、存在しない事件は 404 |
| `VotingControllerTest` | 投票後のリダイレクト先が `/trials/{id}#balance-vote` |
| `AcceptanceFlowTest` | 登録 → 投稿 → 別ユーザーで投票 → 事件ページで判決が見える、が結果ページなしで通る |

## 2. アプリを起動して手で確認

```powershell
docker compose up -d
```

```powershell
./mvnw spring-boot:run
```

ブラウザで `http://localhost:8080` を開き、ユーザーを 3 人（投稿者、投票者 1、投票者 2）登録して、投稿者で事件を 1 件投稿する。

| # | 操作 | 期待する結果 | 対応 |
|---|------|--------------|------|
| 1 | ログアウトした状態で事件ページを開く | 天秤は水平、「まだ投票がありません」、ボタンは押せず「ログインすると投票できます」 | US2-8, FR-016 |
| 2 | 投票者 1 でログインして事件ページを開く | 天秤は水平、票数も判決も出ない | US1-1, FR-003 |
| 3 | A の皿を押す | ページが移動せず（アドレスバーが変わらない）、天秤が A 側に最大まで傾き、A の皿が悪魔の上へ移動、「1票（100%）」、A の皿に自分の印 | US1-2, FR-013 |
| 4 | B の皿を押す | 投票が置き換わり、B 側に傾き直す。A は 0票、B は 1票 | US3-1 |
| 5 | B の皿をもう一度押す | 票数は変わらない | US3-2 |
| 6 | 投票者 2 でログインし、悪魔を押す | B 1票・どちらも悪くない 1票で、天秤は水平、悪魔の上に「両成敗」 | US1-4, US2-4 |
| 7 | 投稿者でログインして事件ページを開く | 傾いた天秤と票数が見えるがボタンは押せない、「あなたの投稿です。投票はできません。」 | US2-7 |
| 8 | `http://localhost:8080/trials/{id}/results` を開く | 事件ページに移動する。存在しない id なら「裁判が見つかりません」 | US5 |
| 9 | 投票者 1 で、マウスを使わず Tab キーだけで移動し Enter を押す | A の皿 → 悪魔 → B の皿の順に枠が付き、Enter で投票される | US4-1, US4-2 |
| 10 | 読み上げソフト（Windows のナレーター：Ctrl + Win + Enter）で天秤を読む | 「Aが悪い ボタン」などと読まれ、投票後に判決と票数が読まれる | US4-3, US4-4 |
| 11 | ブラウザの開発者ツールで幅 360px にする | 天秤と票数が横にはみ出さず、皿と悪魔をタップできる | SC-005 |
| 12 | Windows の「設定 → アクセシビリティ → 視覚効果 → アニメーション効果」をオフにして投票する | 傾きと皿の移動が一瞬で最終状態になる | FR-021 |
| 13 | 投票者 1 で事件ページを開いたまま、別タブでログアウトしてから皿を押す | 投票されず、「ログインの有効期限が切れました…」と表示され、天秤は変わらない | FR-017 |
| 14 | 開発者ツールで JavaScript を無効にして皿を押す | ページが再読み込みされ、事件ページの天秤の位置に結果が出る | Assumptions |

## 3. 完成の判断

- 1 の自動テストがすべて成功している
- 2 の 14 項目がすべて期待どおり
- `templates/trial/results.html` が消えており、アプリ内に `/results` へのリンクが残っていない
