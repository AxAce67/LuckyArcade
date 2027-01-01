<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# Lucky Arcade

ゲームセンターの台を置き、チケットを景品と交換できるようにする（Minecraft プラグイン、Paper / Purpur）

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyArcade/ci.yml?branch=main)](https://github.com/AxAce67/LuckyArcade/actions/workflows/ci.yml) ![Paper](https://img.shields.io/badge/Paper-1.21.1%2B-62B47A) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00) [![license](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

[English](README.md) | **日本語**

</div>

モグラたたきや射的などの専用台が 10 種類。レトロゲーム機に座ると、さらに 5 種類のゲームで遊べます。プレイヤーはゲーム内のお金で遊び、集めたチケットを景品と交換できます。

![ゲームセンターの店内](docs/images/hall-ja.jpg)

## はじめ方

1. LuckyArcade、Vault または VaultUnlocked、経済プラグイン（Ballast Economy など）の jar を `plugins/` に入れ、サーバーを起動します。
2. 管理者が設置したい床を見て `/arcade place mole` と打ちます。台の前に立ってクリックすると遊べます。
3. 景品にするアイテムを手に持って `/arcade prize add 50` と打つと、チケット 50 枚で交換できるようになります。`/arcade prizes` で確認できます。

## 専用台の遊び方

台の名前を開くと、操作手順と実演 GIF が表示されます。設置するときは床を見て、ゲーム名の横にあるコマンドを実行してください。

<details>
<summary><strong>モグラたたき</strong> · <code>/arcade place mole</code></summary>

カウントダウンが終わったら、穴から顔を出したモグラに照準を合わせてたたきます。普通のモグラは 1 点、金色は 3 点です。

![モグラたたき](docs/images/mole-ja.gif)

</details>

<details>
<summary><strong>射的</strong> · <code>/arcade place shooting</code></summary>

動く的に照準を合わせて左クリック。上の段ほど点が高く、金の的はどの段でも 5 点です。

![射的](docs/images/shooting-ja.gif)

</details>

<details>
<summary><strong>バスケット</strong> · <code>/arcade place basket</code></summary>

ゴールに向かってクリックするとボールを投げます。手前に落ちたら、少し上を向いて次の球を投げてみてください。

![バスケット](docs/images/basket-ja.gif)

</details>

<details>
<summary><strong>エアホッケー</strong> · <code>/arcade place hockey</code></summary>

片方の席をクリックして、相手が向かい側に入るのを待ちます。ひとりで遊ぶならもう一度クリック。台の上を見回すと、視線に合わせてマレットが動きます。

![エアホッケー](docs/images/hockey-ja.gif)

</details>

<details>
<summary><strong>クレーンゲーム</strong> · <code>/arcade place crane</code></summary>

「1」を右クリックしたままにするとアームが右へ動きます。手を離して止めたら、「2」で奥へ。床の黒い印を景品に合わせて離すと、アームが下ります。

![クレーンゲーム](docs/images/crane-ja.gif)

</details>

<details>
<summary><strong>ガチャガチャ</strong> · <code>/arcade place gacha</code></summary>

台をクリックしてハンドルを回します。出てきたカプセルの色で、もらえるチケットの枚数が決まります。

![ガチャガチャ](docs/images/gacha-ja.gif)

</details>

<details>
<summary><strong>メダル落とし</strong> · <code>/arcade place pusher</code></summary>

メダルを落としたい場所を見てクリック。奥の動くポケットに入るとスロットが回ります。終わるときは、しゃがんで右クリックして当たったメダルをチケットに換えます。

![メダル落とし](docs/images/pusher-ja.gif)

</details>

<details>
<summary><strong>積み上げタワー</strong> · <code>/arcade place stacker</code></summary>

光が下の段に重なったところでクリックします。はみ出した分が落ち、重なった部分だけが次の段に残ります。

![積み上げタワー](docs/images/stacker-ja.gif)

</details>

<details>
<summary><strong>パンチングマシン</strong> · <code>/arcade place punch</code></summary>

メーターが上まで来た瞬間にパッドを左クリックします。初期設定では 3 発の合計が得点です。

![パンチングマシン](docs/images/punch-ja.gif)

</details>

<details>
<summary><strong>ハンマー台</strong> · <code>/arcade place hammer</code></summary>

走る光が緑の位置に来たらクリックします。ぴったり止めると、タワーの上のベルが鳴ります。

![ハンマー台](docs/images/hammer-ja.gif)

</details>

## レトロゲーム機

`/arcade place retro`

ゲーム機をクリックして座り、W・S でゲームを選びます。スペースを押すと料金を払ってスタート。途中でやめるには、しゃがむキーを 2 回押します。

<details>
<summary><strong>スネーク</strong> · SNAKE</summary>

W・A・S・D でヘビの向きを変えてエサを食べます。壁や自分の体にぶつかると終了です。

![スネーク](docs/images/snake-ja.gif)

</details>

<details>
<summary><strong>数字合わせ</strong> · MERGE</summary>

W・A・S・D でタイルを一方向に寄せます。同じ数字を合わせて、2 から 4、4 から 8 と大きくしていきます。

![数字合わせ](docs/images/merge-ja.gif)

</details>

<details>
<summary><strong>ブロック崩し</strong> · BRICKS</summary>

スペースで玉を打ち、A・D で板を動かして跳ね返します。上のブロックをすべて壊すとクリアです。

![ブロック崩し](docs/images/bricks-ja.gif)

</details>

<details>
<summary><strong>落ちものパズル</strong> · BLOCKS</summary>

A・D で左右に動かし、W で回転。S で速く落とすか、スペースで一気に落とします。横 1 列がそろうと消えます。

![落ちものパズル](docs/images/blocks-ja.gif)

</details>

<details>
<summary><strong>よけゲー</strong> · DODGE</summary>

A・D で左右に動いて落ちてくる岩をよけます。生き残った時間が得点になり、星を拾うと 5 点加わります。

![よけゲー](docs/images/dodge-ja.gif)

</details>

## 景品カウンター

初期設定では、チケット 20 枚でクッキー 16 個と交換できます。`/arcade tickets` で残り枚数を確認し、`/arcade prizes` で欲しい景品をクリックします。

![チケットが 100 枚から 80 枚になり、持ち物にクッキーが入る](docs/images/prizes-ja.gif)

カウンターを置くには `/arcade place counter` を使います。交換をカウンターだけに限る場合は、`config.yml` の `prizes-anywhere` を `false` にしてください。

## コマンドと権限

| コマンド | 内容 | 権限 |
|---|---|---|
| `/arcade` | メニューを開く | `luckyarcade.play` |
| `/arcade tickets` | チケットの残り枚数 | `luckyarcade.play` |
| `/arcade prizes` | 景品と交換する | `luckyarcade.play` |
| `/arcade top` | ハイスコアを見る | `luckyarcade.play` |
| `/arcade odds` | 料金とチケットの出方を見る | `luckyarcade.play` |
| `/arcade place <type>` | 床を見て設置する | `luckyarcade.admin` |
| `/arcade remove` | 見ている台を撤去する | `luckyarcade.admin` |
| `/arcade prize add <tickets>` | 手に持った景品と交換に必要な枚数を登録する | `luckyarcade.admin` |
| `/arcade prize crane <weight>` | 手に持った景品をクレーンに登録する（重みは 1〜1000） | `luckyarcade.admin` |
| `/arcade prize list` | 景品の番号を調べる | `luckyarcade.admin` |
| `/arcade prize remove <number>` | 番号で景品を削除する | `luckyarcade.admin` |
| `/arcade tickets <give/take/set> <player> <amount>` | チケットを渡す、取り上げる、枚数を指定する | `luckyarcade.admin` |
| `/arcade reload` | 設定を再読み込みする | `luckyarcade.admin` |

交換所の景品は1枚以上に設定してください。prizes.yml の読込に失敗すると現在の景品を維持し、修正して再読込するまで編集を止めます。ゲーム内で景品を編集すると、直前のファイルを prizes.yml.bak に残します。

初期設定では全員が `luckyarcade.play` を使えます。`luckyarcade.admin` は OP に付いています。

## 設定

[config.yml](paper/src/main/resources/config.yml) の初期値です。`plugins/LuckyArcade/config.yml` を編集して `/arcade reload` で反映します。

| 項目 | 初期設定 | 内容 |
|---|---|---|
| `language` | `auto` | ゲームの言語に合わせる。`ja` と `en` で固定できる |
| `games.mole.price` | 100 | モグラたたき 1 回の料金 |
| `games.mole.seconds` | 30 | 制限時間（秒） |
| `games.mole.tickets-per-point` | 1 | 1 点でもらえるチケットの枚数 |
| `prizes-anywhere` | `true` | `false` で一般プレイヤーの交換場所をカウンターに限定 |
| `pack.port` | 8175 | パックを配信するポート |
| `pack.url` | 空欄 | 自分で配信する場合の URL |
| `pack.required` | `false` | `true` でパックを必須にする |

## 動作環境

- Paper 1.21.1 以降。Java 21 以上で、サーバーのバージョンに合うものを使います
- プレイ料金の支払いには Vault または VaultUnlocked と経済プラグインが必要です
- チャットとメニューは日本語と英語に対応しています。クライアント側の Mod は不要です

ゲーム内専用です。現金や換金できる通貨でのプレイ、景品や獲得分の換金には使わないでください。

利用統計は [bStats](https://bstats.org/docs/server-owners) に送られます。サーバーのバージョンや人数などが対象です。停止するには `plugins/bStats/config.yml` で `enabled: false` にして再起動します。

### リソースパックの配信

初期設定ではサーバーが 8175 番ポートで専用のリソースパックを配ります。受け取ると台が立体モデルで表示されます。断ってもブロックでできた台で遊べます。

## ビルド

Java 25 で `./gradlew build` を実行します。jar は `paper/build/libs/` にできます。

## ライセンス

[MIT](LICENSE)
