# 規劃

## 前提
- 自用；目標裝置：小米 14T Pro，Android 16。
- 深度分析使用 Shizuku（第 3 階段才需要安裝），不需 root。
- 在 GitHub 上建置，以 GitHub Releases 發佈正式版，APK 檔名含版本號。

## 限制
一般 App 看不到其他 App 的 wakelock、鬧鐘和喚醒原因，需透過 Shizuku 讀取系統資料。

| 層級 | 資料 | 回答的問題 |
|---|---|---|
| 一般權限 | 電量、深度睡眠比例 | 掉多少電？手機有沒有睡著？ |
| 使用情形存取權 | App 活動、網路流量 | 誰在背景活動？ |
| Shizuku | `dumpsys batterystats`、`alarm`、`deviceidle` | 誰喚醒手機？ |

## 階段
- [x] 1. 熄屏／亮屏記錄、掉電率、深度睡眠比例、歷史列表
- [x] 2. 背景 App 與流量排行
- [x] 3. 接 Shizuku，解析系統耗電資料
- [ ] 4. 原因判斷、前後比較、匯出

## 原則
- App 本身不輪詢、不持有 wakelock，只在螢幕與電源事件時記錄。
- App 耗電量為系統估算值，只適合比較。

## 技術
Kotlin、Jetpack Compose、前景服務；minSdk 29、targetSdk 36。
第 1 階段用純文字檔儲存紀錄，資料變複雜時再改用 Room。

## 風險
- HyperOS 可能關閉背景服務，造成紀錄中斷。
- 各版本 `dumpsys` 格式不同，需用實機樣本測試。
