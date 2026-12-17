# 備品貸出管理 設計メモ

状態：初版（2026-12-17）。Framework `0.1.0-preview.2`。
本書はFramework[アプリケーション開発者ガイド](https://github.com/zaziedlm/KOIKI-JAVAWEB/blob/main/docs/development/application-developer-guide.md)§3.1の設計メモにあたる。

## 1. 目的と範囲

社内の備品（ノートPC、プロジェクター等）を1台ずつ台帳で管理し、利用者の予約、備品担当の承認・貸出・返却までを記録する。

| 決定事項（Owner判断 2026-12-17） | 内容 |
| --- | --- |
| 貸出の流れ | 予約 → 承認（却下あり）→ 貸出 → 返却 |
| ロール | 管理者・備品担当・利用者の3つ。1人に複数付与できる |
| 管理単位 | 1台ずつ個体管理（資産番号で識別） |
| 識別子 | `com.example.equipment`／`equipment-lending`へ一括置換 |

範囲外（今回は作らない）：メール通知、REST API、備品の画像・添付、部門マスタ、複数台まとめての予約、本番用の初期ユーザー登録経路、パスワード回復。

## 2. 業務module

業務base package `com.example.equipment`の直下にmoduleを置く。base直下のclass（起動class、Security設定、ホーム画面、ローカル初期登録）はmoduleに属さない。

| module | 業務 | Tier | 理由 |
| --- | --- | --- | --- |
| `member` | 利用者の登録、ロール付与、有効化・無効化、パスワード再設定 | SIMPLE | Identityの操作はFramework公開API（`IdentityAdministration`）に任せ、module自身は表示名の台帳だけを持つ |
| `asset` | 備品台帳の登録・変更・廃棄 | SIMPLE | 属性の登録と「使用中→廃棄」の2状態だけ |
| `lending` | 予約、承認・却下、取消、貸出、返却、延滞の把握 | RICH | 6状態と遷移規則、期間重複の禁止、承認者と申請者の分離など、複数のUse Caseが同じ規則を使う |

### 2.1 module間の連携

module間はeventだけで連携し、依存は `lending → asset` の一方向にする（Rule 003／004／009）。
`contract`の`*Query`による参照はReference限定の例外のため使わない。

| event（`asset.domain.event`） | 発行元 | 受信側（`lending.adapter.inbound.event`）の処理 |
| --- | --- | --- |
| `AssetRegistered` | 備品登録 | 貸出側の備品一覧（`lending_asset`）へ追加 |
| `AssetUpdated` | 備品の属性変更 | `lending_asset`の名称・分類・保管場所を更新 |
| `AssetRetiring` | 廃棄の直前 | 貸出中なら廃棄を拒否（例外でtransaction全体をrollback）。未完了の予約（申請中・承認済み）を自動取消し、`lending_asset`を貸出不可にする |

eventは同期`@EventListener`で受け、同じtransaction内で処理する（Rule 028：非同期・commit後処理は使わない）。
これにより、台帳と貸出側の一覧は常に一致する。

`member`は他moduleと連携しない。予約者・承認者の表示は、`lending`がFramework公開API`IdentityQuery`でメールアドレスを引く。

## 3. 権限

ロールはFramework Identityのrole、権限はpermissionで表す。画面のURLとUse Case（`@PreAuthorize`）の両方で確認する。

| ロール（role） | 付与する権限（permission） | できること |
| --- | --- | --- |
| 管理者 `APP_ADMIN` | `MEMBER:ADMIN` | 利用者の登録、ロール付与・解除、有効化・無効化、パスワード再設定、表示名変更 |
| 備品担当 `EQUIPMENT_STAFF` | `EQUIPMENT:MANAGE`、`LENDING:PROCESS` | 備品台帳の管理。全予約の閲覧、承認・却下、貸出・返却、取消 |
| 利用者 `EQUIPMENT_USER` | `LENDING:REQUEST` | 備品の検索、予約申請、自分の予約の閲覧・取消 |

- ロールと権限の組合せは初回登録（`CreateAdmin`）で作る。`IdentityAdministration`にはroleのversionを取得する公開APIがなく、画面からroleへpermissionを付与できないため。
- 初回管理者には`APP_ADMIN`だけを付ける。備品担当や利用者の役割も必要なら、管理者が自分に付与する（付与するとそのユーザーのsessionは無効になり、再ログインが必要）。

## 4. 予約の状態遷移（lending）

```text
            approve            lend            return
REQUESTED ─────────> APPROVED ──────> LENT ──────────> RETURNED
    │  └─ reject ─> REJECTED     │
    └── cancel ──> CANCELLED <───┘ cancel
```

| 操作 | 実行者 | 条件 |
| --- | --- | --- |
| 申請 | 利用者（`LENDING:REQUEST`） | 開始日は今日以降・90日以内、期間は1〜14日、備品が貸出可能、同じ備品の未完了予約（申請中・承認済み・貸出中）と期間が重ならない |
| 承認 | 備品担当（`LENDING:PROCESS`） | 申請中であること。申請者本人は承認できない。承認済み・貸出中の予約と重ならない |
| 却下 | 備品担当 | 申請中であること。理由は必須。申請者本人は却下できない |
| 取消 | 申請者本人、または備品担当 | 申請中か承認済みであること |
| 貸出 | 備品担当 | 承認済みで、今日が開始日以降・終了日以前。同じ備品が他の予約で貸出中でない |
| 返却 | 備品担当 | 貸出中であること |

- 延滞は状態ではなく、「貸出中かつ今日が終了日より後」として表示時に判定する。
- 日付の「今日」は設定`equipment.business-time-zone`（既定`Asia/Tokyo`）で決める。
- 同じ備品への同時操作は、`lending_asset`の行を悲観lockしてから期間重複を確認する。画面からの更新は`@Version`で競合を検出し、409として再読込を促す。

## 5. 監査

業務操作は`BusinessAuditRecorder`で記録する。actorはログイン中の`FrameworkPrincipal`のuser ID。

| eventType | action | resource |
| --- | --- | --- |
| `ASSET` | `REGISTER`、`UPDATE`、`RETIRE` | `ASSET`／asset ID |
| `LENDING` | `REQUEST`、`APPROVE`、`REJECT`、`CANCEL`、`LEND`、`RETURN` | `RESERVATION`／reservation ID（subjectは申請者） |
| `MEMBER` | `REGISTER`、`RENAME` | subjectは対象user（Identity側の操作はFrameworkが別途記録） |

### 5.1 監査の追跡方法

- 監査の正本は`koiki_audit_event`とする。誰が（`actor_id`）、いつ（`occurred_at`）、何に対して（`resource_type`／`resource_id`、予約では申請者を`subject_id`）、何をしたか（`event_type`／`action`）をIDで記録する。
- 具体的な内容は、そのIDで業務table（予約`lending_reservation`・備品`asset_item`・利用者`koiki_user`）を引いて確認する。予約・備品の行はアプリで削除しない。
- アプリログは障害調査など運用のための補助と位置づけ、監査の根拠にはしない。
  ログは業務更新と同じtransactionで確定・取消されず、保存期間・改ざん対策も保証しにくいためである。メールアドレス等の個人情報もログへ書かない。

監査記録は業務更新と同じtransactionで書き込む。業務更新が失敗すれば監査も残らず、監査の書込みが失敗すれば業務更新も取り消される。
このため、記録されるのは成功した更新操作とloginである。業務規則で拒否された操作、閲覧、logoutは記録しない。

予約操作を備品・利用者と突き合わせる例：

```sql
select e.occurred_at at time zone 'Asia/Tokyo' as 日時, e.action,
       actor.email as 操作者, a.asset_number as 資産番号, a.name as 備品,
       r.start_date, r.end_date, requester.email as 申請者, e.reason_code
from koiki_audit_event e
join lending_reservation r on e.resource_type = 'RESERVATION' and r.reservation_id::text = e.resource_id
join asset_item a on a.asset_id = r.asset_id
left join koiki_user actor on actor.user_id::text = e.actor_id
left join koiki_user requester on requester.user_id = r.requester_id
where e.event_type = 'LENDING'
order by e.occurred_at;
```

備品の操作（`event_type = 'ASSET'`）は、`resource_id`を`asset_item.asset_id`と突き合わせる。

**この整理で足りない点**

業務tableにあるのは最新の値だけである。たとえば備品の名称や保管場所を後から変えると、過去の監査を引いたときに出るのは今の名称になる。
備品の変更も「変更した」こと（`UPDATE`）は残るが、変更前後の値は残らない。資産番号は登録後に変更できない作りなので、どの個体かは特定できる。
もし「その時点の値」まで証跡が必要なら、ログではなく、同じtransactionで書く変更履歴table（備品の変更前後の値など）を追加する。

## 6. データ（アプリ所有table）

Flyway location `db/migration/equipment`、履歴table `equipment_flyway_history`。Framework tableへはmigrationを書かない。

| table | module | 内容 |
| --- | --- | --- |
| `member_profile` | member | user ID、表示名、登録日時、version |
| `asset_item` | asset | 資産番号（一意）、名称、分類、保管場所、備考、状態（ACTIVE／RETIRED）、version |
| `lending_asset` | lending | 貸出側の備品一覧（assetのeventで更新）。予約の重複確認時のlock対象 |
| `lending_reservation` | lending | 予約。期間、目的、状態、承認・貸出・返却の記録、version |

## 7. パスワード漏洩確認

`IdentityAdministration`はアプリが`CompromisedPasswordChecker`を提供した場合だけ有効になる。
既定はHave I Been Pwned（k-匿名性によりSHA-1の先頭5文字だけを送る）を使う。
外部へ接続できない環境向けに`equipment.password-check.mode=offline`を用意する。offlineは同梱の短い禁止リストだけで判定するため、起動時にWARNを出す。

## 8. 未決定事項（案件で決める）

| 事項 | 確認先 |
| --- | --- |
| 本番の初期管理者登録、パスワード回復 | 案件のIdentity運用設計 |
| 延滞・承認のメール通知 | 通知基盤の採否（Frameworkの非同期eventは未採用） |
| 予約期間の上限（14日）・先日付の上限（90日） | 業務担当 |
| HIBPへの外部接続の可否 | 情報セキュリティ担当 |
| 監査で「その時点の値」（変更前後の値）まで残すか、拒否された操作も記録するか | 監査・内部統制の担当 |
