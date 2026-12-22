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

## App 排行
點任一筆紀錄可查看該段期間的網路流量與前景服務時間，需授予「使用情形存取權」。

## 深度分析
安裝並啟動 [Shizuku](https://github.com/RikkaApps/Shizuku/releases) 後，按「深度分析」可查看上次充電以來的熄屏耗電排行（系統估算）、喚醒鎖、鬧鐘喚醒、核心喚醒鎖與喚醒原因。

## 判斷、比較與匯出
紀錄詳情與深度分析會列出可能原因和建議（門檻為經驗值）。主畫面可設定比較點比較前後表現，並匯出 CSV。

## 發佈新版本
修改 `gradle.properties` 的 `appVersion` 後推送，GitHub Actions 會自動建置並發佈。

簽章金鑰固定在 `signing/standby.jks`，請勿更換，否則舊版無法覆蓋更新。
此 repo 為公開，金鑰也是公開的，只從本 repo 的 Releases 下載安裝。

規劃見 [docs/PLAN.md](docs/PLAN.md)。
