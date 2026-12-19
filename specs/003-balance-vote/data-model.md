# Data Model: 天秤投票

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

## DB の変更

なし。既存の `votes` テーブル（`src/main/resources/db/migration/V1__create_core_tables.sql`）をそのまま使う。

| 列 | 型 | 説明 |
|----|----|------|
| user_id | BIGINT（PK, FK→users.id） | 投票した人 |
| trial_id | BIGINT（PK, FK→trials.id, ON DELETE CASCADE） | 投票先の事件 |
| choice | VARCHAR(16), CHECK IN ('A_BAD','B_BAD','NEITHER') | 選択肢 |
| created_at / updated_at | TIMESTAMPTZ | 投票日時／変更日時 |

1 人 1 事件 1 票は複合主キー `(user_id, trial_id)` で保証され、投票の変更は `VoteRepository.upsertVote` の `ON CONFLICT ... DO UPDATE` で置き換わる。

## 新しく追加する読み取り

### `VoteRepository.findChoice(long userId, long trialId)` → `Optional<String>`

- `SELECT choice FROM votes WHERE user_id = ? AND trial_id = ?`
- 投票していなければ空。値は `A_BAD` / `B_BAD` / `NEITHER` のいずれか。

## 表示用モデル（保存しない）

### `BalanceVerdict`（enum, `model` パッケージ）

| 値 | 意味 | 画面の文言 |
|----|------|------------|
| `A_BAD` | A が悪い | 「Aが悪い」 |
| `B_BAD` | B が悪い | 「Bが悪い」 |
| `DRAW` | 両成敗 | 「両成敗」 |
| `NONE` | 判決なし（総票数 0） | 「まだ投票がありません」 |

文言は enum に `label()` として持たせ、テンプレートは `${balance.verdict.label()}` で使う（既存の `TrialCategory.label()` と同じ形）。

### `BalanceView`（record, `model` パッケージ）

| 項目 | 型 | 説明 |
|------|----|------|
| `trialId` | long | 事件 ID（フォームの送信先に使う） |
| `results` | `TrialResults` | 既存の集計（総票数、各選択肢の票数と割合）。割合は既存どおり四捨五入の整数 |
| `verdict` | `BalanceVerdict` | 判決 |
| `tiltDegrees` | double | 竿の傾き。A 側は負、B 側は正、水平は 0。範囲は -18.0〜18.0 |
| `myChoice` | `Optional<String>` | 見ている人の投票。未ログイン・未投票なら空 |
| `canVote` | boolean | ボタンを押せるか |
| `showResults` | boolean | 傾き・判決・票数を見せるか |

`showResults` が false のときは、`verdict` を `NONE`、`tiltDegrees` を 0 として描画し、票数・割合・判決の文字を出さない（FR-003）。

## 判定規則

### 表示可否（R8）

| 見ている人 | canVote | showResults |
|------------|---------|-------------|
| 未ログイン | false | true |
| 投稿者本人 | false | true |
| ログイン済み・未投票 | true | false |
| ログイン済み・投票済み | true | true |

### 判決（FR-005）

A, B, N をそれぞれ「Aが悪い」「Bが悪い」「どちらも悪くない」の票数、T を総票数とする。

1. T = 0 → `NONE`
2. A > B かつ A > N → `A_BAD`
3. B > A かつ B > N → `B_BAD`
4. それ以外 → `DRAW`

### 傾き（FR-007, R6）

- `verdict` が `A_BAD` → `-18 × (A − B) / T`
- `verdict` が `B_BAD` → `+18 × (B − A) / T`
- それ以外 → `0`
- 小数第 2 位で四捨五入し、小数第 1 位まで持つ。

### テスト用の表（`BalanceVerdictCalculatorTest` にそのまま使う）

| A | B | N | 判決 | 傾き | 確認したいこと |
|---|---|---|------|------|----------------|
| 0 | 0 | 0 | NONE | 0 | 票がない |
| 6 | 2 | 2 | A_BAD | -7.2 | spec US2-1 の例 |
| 2 | 6 | 2 | B_BAD | 7.2 | 左右反転 |
| 1 | 0 | 0 | A_BAD | -18.0 | 上限 |
| 0 | 1 | 0 | B_BAD | 18.0 | 上限 |
| 51 | 49 | 0 | A_BAD | -0.4 | 僅差は小さく傾く（US2-5） |
| 90 | 10 | 0 | A_BAD | -14.4 | 大差は大きく傾く（US2-5） |
| 3 | 3 | 1 | DRAW | 0 | A と B が同数 |
| 3 | 1 | 3 | DRAW | 0 | N が A と同数 |
| 3 | 1 | 5 | DRAW | 0 | N が最多 |
| 2 | 2 | 2 | DRAW | 0 | 三つとも同数 |
| 0 | 0 | 4 | DRAW | 0 | N だけ |
| 5 | 4 | 4 | A_BAD | -1.4 | A が僅差で最多 |

## 状態の移り変わり（見ている人ごと）

```text
ログイン済み・未投票（水平、数字なし）
   └─ 皿か悪魔を押す ─→ ログイン済み・投票済み（傾き、数字あり、自分の選択に印）
                           └─ 別の対象を押す ─→ 同じ状態のまま、投票と表示が置き換わる
                           └─ 同じ対象を押す ─→ 変化なし
```

投票の取り消しはない（既存の仕様どおり）。
