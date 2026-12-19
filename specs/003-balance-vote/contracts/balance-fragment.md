# Contract: 天秤部分の HTML

**Feature**: [../spec.md](../spec.md)

`templates/fragments/balance.html` のフラグメント `balance(balance)` が出力する HTML の約束事。JS（`static/js/balance-vote.js`）、CSS、テストはこの id と属性だけに頼る。見た目の細部（SVG の形や色）は自由に変えてよい。

## 外側の要素

```html
<section id="balance-vote" class="balance"
         aria-labelledby="balance-heading"
         data-verdict="A_BAD|B_BAD|DRAW|NONE"
         data-show-results="true|false"
         data-can-vote="true|false"
         style="--tilt: -7.2deg">
  <h2 id="balance-heading">判決</h2>
  …
</section>
```

| 属性 | 値 | 使う人 |
|------|----|--------|
| `id="balance-vote"` | 固定 | JS が差し替え対象を探す。リダイレクト先のアンカー |
| `data-verdict` | `BalanceView.verdict`。`showResults=false` なら `NONE` | CSS（どの皿を悪魔の上へ動かすか）、テスト |
| `data-show-results` | `BalanceView.showResults` | CSS（数字を隠す）、テスト |
| `data-can-vote` | `BalanceView.canVote` | テスト |
| `--tilt` | `BalanceView.tiltDegrees` + `deg`。`showResults=false` なら `0deg` | CSS が竿と皿を回す |

## 投票フォーム（`canVote=true` のときだけ）

```html
<form id="balance-form" data-testid="vote-form" method="post" action="/trials/{id}/vote">
  <input type="hidden" name="_csrf" value="…" />
  <button type="submit" name="choice" value="A_BAD"   class="balance-pan balance-pan-a" aria-label="Aが悪い" aria-pressed="true|false">…SVG…</button>
  <button type="submit" name="choice" value="NEITHER" class="balance-devil"            aria-label="どちらも悪くない" aria-pressed="true|false">…SVG…</button>
  <button type="submit" name="choice" value="B_BAD"   class="balance-pan balance-pan-b" aria-label="Bが悪い" aria-pressed="true|false">…SVG…</button>
</form>
<p id="balance-status" role="status" aria-live="polite"></p>
```

- ボタンの DOM 順は A → 悪魔 → B（Tab の順番、FR-018）。
- `aria-pressed="true"` は `BalanceView.myChoice` と一致するボタンだけ（FR-011）。見た目でも印を付ける。
- `data-testid="vote-form"` は既存テストとの互換のため残す。
- `#balance-status` は JS がエラーメッセージを入れる場所。

## 投票できない人（`canVote=false`）

- `<form>` は出さず、同じ SVG を `<div class="balance-pan balance-pan-a" aria-hidden="true">` などで描く。押しても何も起きない。
- 未ログインなら `<p data-testid="balance-login-hint"><a href="/login">ログイン</a>すると投票できます。</p>` を出す。
- 投稿者本人には既存の「あなたの投稿です。投票はできません。」（`detail.html` にある）をそのまま使う。

## 結果の文字表示（`showResults=true` のときだけ）

```html
<p class="balance-verdict" data-testid="balance-verdict">両成敗</p>       <!-- 悪魔の上に表示 -->
<p class="balance-count balance-count-a" data-testid="balance-count-a">6票（60%）</p>
<p class="balance-count balance-count-neither" data-testid="balance-count-neither">2票（20%）</p>
<p class="balance-count balance-count-b" data-testid="balance-count-b">2票（20%）</p>
<p class="visually-hidden" data-testid="balance-summary">判決：Aが悪い。Aが悪い 6票（60%）、どちらも悪くない 2票（20%）、Bが悪い 2票（20%）</p>
```

- `balance-verdict` の文言は `BalanceVerdict.label()`。`NONE` なら「まだ投票がありません」。判決が `A_BAD` / `B_BAD` のときは悪魔の上に文字を出さず、皿の移動で示す（文字は `balance-summary` で読み上げる）。
- `balance-summary` は画面には見せず、読み上げソフト向けに判決と全票数を 1 文で伝える（FR-020）。
- `showResults=false` のときは、この 5 要素をどれも出力しない（テストで `doesNotExist` を確認できるように）。

## CSS が守ること

- `.balance-beam`（竿）と左右の皿のグループは `rotate(var(--tilt))` で傾く。皿のひもは常に真下を向くよう、皿は竿の端を中心に逆回転させる。
- `[data-verdict="A_BAD"] .balance-pan-a` / `[data-verdict="B_BAD"] .balance-pan-b` は悪魔の上の位置へ移動する。
- `@media (prefers-reduced-motion: reduce)` では `transition: none`。
- `:focus-visible` でボタンにはっきりした枠を出す。
- 幅 360px で横スクロールが出ない（SVG は `width: 100%; height: auto` で縮む）。
