# Standby — 待機耗電分析

分析手機熄屏期間的耗電。目標裝置：小米 14T Pro（Android 16）。

## 下載安裝
到本 repo 的 **Releases** 頁面下載最新的 `Standby-vX.Y.Z.apk`。

## 使用
1. 開啟 App，按「開始記錄」，允許通知。
2. 小米／HyperOS 需另外設定，否則背景服務會被系統關閉：
   - 允許「自啟動」
   - 省電策略改為「無限制」
3. 拔掉充電器，熄屏至少 10 分鐘後再解鎖，即可看到一筆紀錄。

## 發佈新版本
修改 `gradle.properties` 的 `appVersion` 後推送，GitHub Actions 會自動建置並發佈。

簽章需要兩個 repository secrets（Settings → Secrets and variables → Actions）：
`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`（金鑰別名固定為 `standby`）。
未設定時只建置測試版，不發佈。

規劃見 [docs/PLAN.md](docs/PLAN.md)。
