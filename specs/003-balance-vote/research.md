# Research: 天秤投票

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-12-19

Technical Context に NEEDS CLARIFICATION は残っていない。以下は設計上の選択とその理由。

## R1. 天秤と悪魔の描き方

- **Decision**: Thymeleaf のフラグメント（`templates/fragments/balance.html`）にインライン SVG を直接書く。天秤の竿と皿は `<g>` 要素に分け、CSS の `transform: rotate()` / `translate()` で傾けたり移動したりする。
- **Rationale**: 外部素材の著作権問題がない（FR-002）。部品ごとに動かせる。サーバー側で描くので JavaScript が動かなくても結果が見える。CSS 変数で色を変えられる。
- **Alternatives considered**:
  - PNG 画像を重ねる → 竿だけ回す、皿だけ動かすには部品ごとの画像と位置合わせが必要で、拡大するとぼやける。
  - Canvas に描く → スクリプトなしでは何も見えず、ボタンとしてのキーボード操作や読み上げを別途作る必要がある。

## R2. クリックできる部品をどう作るか

- **Decision**: 1 つの `<form method="post" action="/trials/{id}/vote">` の中に、`<button type="submit" name="choice" value="A_BAD|NEITHER|B_BAD">` を 3 つ並べる。各ボタンの中に皿または悪魔の SVG を入れ、`aria-label` に「Aが悪い」などを付ける。DOM の順番は A の皿 → 悪魔 → B の皿。
- **Rationale**: ネイティブのボタンなので、Tab での移動、Enter/Space での実行、読み上げが追加実装なしで動く（FR-018, FR-019）。押したボタンの `name`/`value` がそのまま既存の `choice` パラメーターとして送られるため、`VotingController` の受け口を変えずに済む。Thymeleaf の `th:action` が CSRF トークンの hidden input を自動で入れるので、セキュリティ設定も変えずに済む。
- **Alternatives considered**:
  - SVG の `<g>` に `tabindex` と `role="button"` を付ける → キー操作と読み上げを手で作る必要があり、抜け漏れが起きやすい。
  - ボタンごとに別のフォームを置く → CSRF トークンが 3 つ並ぶだけで利点がない。

## R3. ページを移動せずに更新する方法

- **Decision**: 新しい `static/js/balance-vote.js` がフォームの `submit` を横取りし、`fetch` で同じ URL に POST する（`FormData(form, submitter)` で押したボタンの値を含める）。サーバーは今までどおりリダイレクトを返し、`fetch` はそれを自動で追いかけて事件ページの HTML を受け取る。JS はその HTML から `#balance-vote` 要素を取り出し、今の `#balance-vote` と入れ替える。
- **Rationale**: 既存の `home.js`（「もっと見る」）と同じ「HTML を取ってきて部分を差し替える」方式で、新しい JSON API や DTO を作らずに済む。描画ロジックがサーバー側の 1 か所（フラグメント）だけになり、最初の表示と更新後の表示が必ず一致する。JS が動かない環境では普通のフォーム送信になり、リダイレクト先の事件ページで結果が見える（spec の Assumptions）。
- **Alternatives considered**:
  - 投票用の JSON API を新設し、JS で SVG の角度や数字を書き換える → 判決・角度・表示の規則がサーバーと JS の 2 か所に分かれ、ずれやすい。
  - フラグメントだけを返す専用エンドポイントを作る → 余計な URL とテストが増える。全ページを取って一部を使う方が既存パターンと揃う。

## R4. 投票後のリダイレクト先

- **Decision**: `VotingController.vote` のリダイレクト先を `/trials/{id}/results` から `/trials/{id}#balance-vote` に変える。
- **Rationale**: 結果ページを廃止するため（FR-022）。JS なしの場合でも、戻ってきたときに天秤の位置へスクロールする。

## R5. 判決と傾きの計算をどこに置くか

- **Decision**: 新しいクラス `BalanceVerdictCalculator`（`service` パッケージ、Spring の `@Component`）に、票数から判決と角度を求める純粋な処理をまとめる。`TrialQueryService` に `findBalanceView(trialId, viewerId)` を追加し、票数取得・自分の投票の取得・表示可否の判断を組み立てる。
- **Rationale**: 判決の規則（FR-005）と角度（FR-007）は境界値が多く、DB なしの単体テストで網羅したい（憲章 III、コード品質「重要な業務ロジックは自動テストで検証できる構造」）。Controller に計算を書かない（役割分離）。
- **Alternatives considered**: Thymeleaf の式で判定する → テストしにくく、テンプレートが読みにくくなる。

## R6. 傾きの角度の式

- **Decision**: 最大角度は 18 度。判決が「A が悪い」「B が悪い」のときだけ傾け、角度 = 18 ×（|A − B| ÷ 総票数）。四捨五入して小数第 1 位までにする。A 側に傾くときは負の値（反時計回りで左の皿が下がる）、B 側は正の値とする。判決が「両成敗」「判決なし」のときは 0。
- **Rationale**: 差が大きいほど大きく傾き（FR-007、US2-5 の 51:49 と 90:10）、上限で頭打ちになる。総票数で割るので「どちらも悪くない」が多いと傾きが小さくなり、意見が割れている感じが出る。18 度なら幅 360px でも皿がはみ出しにくい（SC-005）。
- **Example**: A=6, B=2, N=2 → 18 × 4/10 = 7.2 度（A 側）。A=90, B=10 → 14.4 度。A=51, B=49 → 0.4 度。A=1, B=0 → 18 度。
- **Alternatives considered**: 対数で増やす、段階（小・中・大）にする → 規則の説明とテストが複雑になる割に見た目の差が小さい。

## R7. 皿が悪魔の上に移動する表現

- **Decision**: 判決が A または B のとき、外側の要素に `data-verdict="A_BAD|B_BAD|DRAW|NONE"` を付け、CSS でその側の皿のグループを悪魔の上の位置へ `translate` する。移動中も皿のボタンはそのまま押せる。`prefers-reduced-motion: reduce` のときは `transition` を無効にし、最終位置だけを表示する（FR-021）。
- **Rationale**: 位置の計算は CSS だけで完結し、JS は HTML を差し替えるだけでよい。順番は「竿が傾く（約0.6秒）→ 重い側の皿が悪魔の上へ浮かび上がる（約0.4秒）」とし、`transition-delay` で後半を遅らせる。差し替え直後にアニメーションさせるため、JS は新しい要素を `data-animate="true"` 付きで挿入し、次のフレームで外す。

## R8. 表示可否の判定

- **Decision**: 
  - `canVote` = ログイン済み かつ 投稿者ではない
  - `hasVoted` = 自分の投票が存在する
  - `showResults` = 未ログイン または 投稿者 または `hasVoted`
- **Rationale**: spec の「人による見え方」をそのまま式にした。自分の投票を取るため `VoteRepository.findChoice(userId, trialId)` を新しく作る。

## R9. 失敗時の扱い（FR-017）

- **Decision**: JS は次の場合にフォーム直下の `role="status"` 要素へメッセージを出し、天秤は差し替えない。
  - 応答の URL が `/login` で終わる（ログイン切れで Spring Security にリダイレクトされた）→「ログインの有効期限が切れました。もう一度ログインしてください。」
  - 403 → 「自分の裁判には投票できません。」
  - 404 → 「この裁判は見つかりませんでした。」
  - それ以外の失敗、通信エラー → 「投票できませんでした。時間をおいて再度お試しください。」
- **Rationale**: 既存の `GlobalExceptionHandler` が返すステータスをそのまま使える。技術的な詳細は表示しない。

## R10. 連続クリック

- **Decision**: JS は送信中フラグを持ち、送信中はボタンを `aria-disabled="true"` にして次のクリックを無視する。サーバー側は既存の `ON CONFLICT ... DO UPDATE`（`VoteRepository.upsertVote`）で 1 人 1 票が保証されている。
- **Rationale**: 二重送信を防ぎつつ、DB の制約で最終的な一貫性も守る。

## R11. 結果ページの廃止

- **Decision**: `PublicTrialController.results` を、事件が存在すれば `/trials/{id}` へ 301（恒久的な移動）でリダイレクトし、存在しなければ 404 にする処理に置き換える。`templates/trial/results.html` は削除する。`SecurityConfiguration` の `/trials/*/results` の permitAll はリダイレクトのために残す。
- **Rationale**: 古いブックマークやリンクを壊さない（FR-022, SC-006）。
