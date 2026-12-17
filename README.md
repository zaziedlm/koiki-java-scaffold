# equipment-lending（備品貸出管理）

社内の備品（ノートPC・プロジェクター・カメラ等）を1台ずつ管理し、**予約→承認→貸出→返却**を記録する業務アプリケーションです。
KOIKI-JavaWeb-FW `0.1.0-preview.2`の規約（module構成・ArchUnit規則・Identity／監査の公開API）に沿って実装しています。
Spring MVC／Thymeleaf／htmx、local認証、JDBC Session、PostgreSQLを使用します。

設計（module・状態遷移・業務ルール・監査）は[設計メモ](docs/design/equipment-lending-design.md)を参照してください。
初めてcloneして動かす場合は[開発環境構築手順書](docs/development/local-setup-guide.md)を順に進めてください。
Framework採用上の判断と検証履歴は[KOIKI Framework採用方針](docs/policy/koiki-framework-adoption-policy.md)にあります。

## 機能とロール

| ロール | 付与されるpermission | できること |
| --- | --- | --- |
| 管理者 `APP_ADMIN` | `MEMBER:ADMIN` | 利用者の登録・表示名変更・ロール変更・有効／無効・password再設定 |
| 備品担当 `EQUIPMENT_STAFF` | `EQUIPMENT:MANAGE`、`LENDING:PROCESS` | 備品台帳の登録・変更・廃棄、予約の承認／却下・貸出・返却・代理取消 |
| 利用者 `EQUIPMENT_USER` | `LENDING:REQUEST` | 備品の検索、予約申請、自分の予約の確認・取消 |

1人に複数ロールを付けられます。主な業務ルール：

- 予約期間は最長14日、開始日は今日から90日先まで。同じ備品で期間が重なる申請中・承認済み・貸出中の予約は作れません。
- 申請者本人は自分の予約を承認・却下できません（備品担当が利用者を兼ねる場合も同様）。
- 貸出は承認済みの予約について、予約期間中にだけ記録できます。延滞中の貸出が返却されるまで次の貸出はできません。
- 貸出中の備品は廃棄できません。廃棄すると、その備品の申請中・承認済みの予約は理由付きで自動取消されます。
- 更新はすべて版番号で競合を検出し、操作はKOIKIの業務監査（`koiki_audit_event`）へ記録します。

| module | tier | 役割 |
| --- | --- | --- |
| `member` | SIMPLE | 利用者管理。Identityの`IdentityAdministration`を経由し、表示名だけを自前で保持 |
| `asset` | SIMPLE | 備品台帳。登録・変更・廃棄をdomain eventで通知 |
| `lending` | RICH | 予約のDomain Model（状態遷移と規則）、assetのeventで貸出用の備品写しを同期 |

module間はdomain eventだけで連携します（`lending`→`asset`の一方向）。

## ローカル実行：JAR／Docker Compose／Kubernetes

この節は既存のJAR／Docker Compose方式です。
KubernetesでPodを動かす場合は、[Rancher Desktop用の専用手順書](docs/development/kubernetes-local-guide.md)を使ってください。
**JAR／ComposeとKubernetesの同時実行は禁止です。DBも含めて停止してから方式を切り替えます。**
Kubernetesでの確認記録（[専用手順書§9](docs/development/kubernetes-local-guide.md#9-検証記録)）は業務アプリ実装前のScaffold時点のものです。

**アプリは次のどちらか1つで起動します。DBは両方式ともPostgreSQLコンテナです。**

| 方式 | アプリ | DB | 用途 |
| --- | --- | --- | --- |
| A. JAR実行 | PC上のJavaでアプリJARを実行 | ComposeのPostgreSQL | 手軽な起動・開発時の確認 |
| B. コンテナ実行 | 同じアプリJARをimageへ格納して実行 | 同じComposeのPostgreSQL | コンテナ構成での動作確認 |

どちらも同じ`.env`・JAR・DB volume・登録ユーザーを使い、URLは`http://127.0.0.1:8080/`です。
方式別の設定ファイルは作りません。両方式は同時起動せず、片方を停止して切り替えます。
コンテナ方式でも、buildと初回ユーザー登録にはPC上のJDK 21が必要です。

## 前提とFrameworkの取得先

Git、JDK 21、PowerShell 7、Docker＋Compose v2が必要です。Maven 3.9.16はWrapperが取得します。
実案件ではFramework sourceと同一ZIPを社内へ持ち込み、同じtag名・asset名で登録した社内Releaseだけから取得します。
**最初のPrepare前に[手順書§3.1](docs/development/local-setup-guide.md#31-社内framework-releaseの取得先を設定する初回準備の前に必須)の社内配布設定とGitHub CLI認証を済ませてください。**
公開Scaffoldの初期設定はpublic検証用です。社内持込み時には社内用exampleへ置き換えてcommitします。
社内の取得・認証が失敗してもpublicへ切り替えません。

取得したZIPは`.koiki/downloads/`にcacheし、hash照合後に通常`~/.m2/repository`へ登録します。
Maven buildがFrameworkの必要なJARとSpring等の依存をアプリJARへ内包するため、実行先にFramework JARを別途配置する必要はありません。

## 共通準備と初回ユーザー登録

Dockerを起動し、このrepositoryのrootで実行します。既定portはDBが5432、アプリが8080です。

```powershell
# .envがなければsecretを自動生成。DB起動、Framework取込、verify・アプリJAR生成
pwsh ./tools/run-local.ps1 -Action Prepare

# 初回のみ。メール・表示名・passwordを対話入力（passwordは非表示・確認入力あり）
pwsh ./tools/run-local.ps1 -Action CreateAdmin
```

既存`.env`は上書きしません。空欄入りの`.env.example`をcopy済みなら、先に値を設定してください。
初回passwordは15〜128文字かつUTF-8で72 byte以内です。固定passwordは同梱しません。
初回登録は空のローカルIdentityに限定し、既存ユーザーやpasswordを上書きしません。
初回登録は3つのロール（管理者・備品担当・利用者）を作成し、登録者に管理者ロールを付けます。
備品担当・利用者は、管理者がブラウザの「利用者管理」から登録します。
本番のbootstrapと利用者自身によるpassword回復は別途設計します（管理者による再設定は画面で可能）。

利用者登録・password再設定では漏洩passwordを既定でHave I Been Pwnedへ照会します。
外部へ接続できない環境では起動前に`EQUIPMENT_PASSWORDCHECK_MODE=offline`を設定すると、同梱の短い拒否リストで代用します。
以前のScaffold版で作った`.env`（`SCAFFOLD_DB_*`）は使えません。Prepareが案内するとおり改名するか、削除して再生成してください。

独自Maven repositoryを使う場合はPrepareへ`-LocalRepository <path>`、別の配布設定は`-ConfigurationFile <path>`を指定します。
取込・build・IDEで同じMaven repositoryを使ってください。

## 起動と停止

JAR方式はterminalを保持します。Ctrl+CでJavaを停止します。

```powershell
pwsh ./tools/run-local.ps1 -Action Start
```

コンテナ方式はimage buildと起動後、ログイン画面のHTTP200を確認してterminalへ戻ります。

```powershell
pwsh ./tools/run-local.ps1 -Action StartContainer
# アプリの状態・log
docker compose --profile app ps
docker compose --profile app logs --tail 100 app
# アプリcontainerのみ停止（DBは保持）
pwsh ./tools/run-local.ps1 -Action StopContainer
```

[http://127.0.0.1:8080/](http://127.0.0.1:8080/)で登録したメール・passwordを入力し、
ヘッダーに「利用者管理」メニューが表示されることと、ログアウトを確認します。
両方式ともローカルHTTP用に起動時だけSecure Cookieをfalseにします。アプリJARの通常の安全な既定値は変更しません。

DBも停止する場合はアプリ停止後に`docker compose stop db`を実行します。
通常停止でvolumeを削除しません。`.env`も保持し、次回は同じユーザーを使います。
JAR再開前は`docker compose up -d --wait db`を実行します。StartContainerはDB起動も行います。

## 変更後のbuildと版の更新

StartもStartContainerもJavaのcompileは行いません。code変更後はアプリ停止→Prepare→選択した方式で起動します。
StartContainerは生成済みJARから毎回imageをbuildします。

Framework版の更新はParent版、配布版・ZIP／installer hash、レビュー済み同梱installerをまとめて更新します。
配布ZIPが同じbytesなら社内配布先への変更で版・hashは変えません。
sources／JavadocはIDE用に登録されます。アプリの依存へ追加する必要はありません。

## テスト

`./mvnw verify`（Dockerが必要）で次を実行します。38件、PostgreSQLはTestcontainersで起動します。

- ArchUnit：KOIKIのbusiness module規則とFramework境界規則
- 予約Domain Modelの単体test（期間規則・状態遷移・本人承認の禁止・取消）
- 画面経由の結合test：利用者管理、備品台帳、予約→承認→貸出→返却、廃棄の拒否と自動取消、延滞、ロール別の403、CSRF

## CI

CI定義は`docs/ci/ci.yml`に準備しており、まだ有効化していません。
社内runner、Release読取資格情報、依存・image取得経路を設定し、`.github/workflows/`へ配置後に検証します。
