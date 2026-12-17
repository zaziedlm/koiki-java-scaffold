# クラウド実行（Claude Code cloud session）手順

Claude Codeのcloud sessionでビルド・テストを行うための手順です。Ubuntu 24.04コンテナにJDK 21とDockerは同梱済みです。
PowerShell 7は環境のsetup scriptがインストールします（`pwsh --version`で確認）。

## 前提（環境側の設定）

- setup scriptでPowerShell 7（`packages.microsoft.com`のapt）を導入します。
- ネットワークは標準許可リストで足ります（Release ZIPは`github.com`、MavenはMaven Central、imageは`registry-1.docker.io`）。
- `gh release download`はcloud sessionで使えないため、`PublicRelease`設定のcurl相当のダウンロードを使います（`tools/koiki-distribution.properties`の既定）。

## 手順

```bash
# 1. Docker daemonを起動（session毎に必要。コンテナ内でsocketが無い場合）
nohup dockerd > /tmp/dockerd.log 2>&1 &
sleep 8 && docker ps

# 2. DB起動、Framework取込（hash照合）、verify（Testcontainersを含む38 test）、JAR生成
pwsh ./tools/run-local.ps1 -Action Prepare
```

2026-12-17にcloud sessionでPrepareを実行し、13 test成功とJAR生成を確認しました（業務アプリ実装前のScaffold時点）。
業務アプリ実装後のPrepareでも、全test成功とJAR生成を確認しています。

## 補足

- 初回管理ユーザー登録（`-Action CreateAdmin`）は対話入力が必要です。
- 漏洩password確認の既定（Have I Been Pwned）は`api.pwnedpasswords.com`へ接続しますが、標準許可リストにありません。
  cloud sessionでアプリを起動するときは`EQUIPMENT_PASSWORDCHECK_MODE=offline`を設定し、同梱の短い拒否リストで代用します。
  これは検証用の代替です。本番・社内環境では既定のまま使います（自動testは常にofflineで実行します）。
- 起動確認はJAR方式（`-Action Start`）を使います。`StartContainer`はDocker in Dockerの制約を受ける場合があります。
- cloud sessionのコンテナは使い捨てです。`.env`と`~/.m2`は新しいsessionでは再生成されます。

## アプリの起動確認

```bash
EQUIPMENT_PASSWORDCHECK_MODE=offline pwsh ./tools/run-local.ps1 -Action Start
```

2026-12-18（JST）にcloud sessionで備品貸出管理アプリを起動し、Playwrightで次の21項目を確認しました：
利用者3名の登録（管理者）、備品2件の登録（資産番号の正規化）、htmx検索、予約申請、承認（担当者1）、貸出、
貸出中の廃棄拒否、返却（担当者2）、廃棄による未完了予約の自動取消、ロール外画面の403、logout後のsession無効化。
