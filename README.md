# AutoTower 使用說明手冊 (User Manual)

**AutoTower** 是一款專為 5×6 轉珠遊戲（如《神魔之塔》 Tower of Saviors 等）設計的**高效率自動轉珠演算法與實體遊戲自動化輔助工具**。

本專案結合了基於 **Beam-Search（束搜尋）** 的高效求解演算法、視覺化轉珠模擬器，以及基於 Android 無障礙服務（Accessibility Service）的免 Root 實時畫面擷取與手勢播放功能。

---

## 📖 目錄

1. [專案特色與亮點](#1-專案特色與亮點)
2. [系統需求與權限說明](#2-系統需求與權限說明)
3. [核心模組與架構簡介](#3-核心模組與架構簡介)
4. [主畫面與模擬器使用指南](#4-主畫面與模擬器使用指南)
5. [實戰自動轉珠服務說明](#5-實戰自動轉珠服務說明)
6. [首次使用校正與範本圖庫建立流程](#6-首次使用校正與範本圖庫建立流程)
7. [進階參數與演算法說明](#7-進階參數與演算法說明)
8. [常見問題與疑難排解 (FAQ)](#8-常見問題與疑難排解-faq)

---

## 1. 🌟 專案特色與亮點

- 🚀 **免 Root 自動化**：採用 Android 14+ 官方無障礙服務 API，安全實現螢幕畫面擷取、懸浮按鈕 overlay 與流暢自動轉珠手勢。
- 🧠 **Beam-Search 最佳化解盤演算法**：能在幾毫秒內搜尋數千種轉珠路徑，尋找最大 Combo 數與最少步數的解法。
- 🎯 **8 方向斜轉支援**：支援上下左右 4 向以及對角線 8 向斜轉（Diagonal Moves）。
- 🖼️ **範本圖庫（Template Matching）精準辨識**：支援自訂水、火、木、光、暗、心 6 種符石的範本採樣，無視特殊符石皮膚或皮膚特效，辨識率高達 99%+。
- 🎮 **內建轉珠模擬器**：無需開啟遊戲即可在 App 內手動練習轉珠或測試求解演算法。

---

## 2. 📱 系統需求與權限說明

### 系統需求
- **作業系統**：Android 14 (API level 34) 或更高版本（實體畫面截圖需使用 `AccessibilityService.takeScreenshot`）。
- **螢幕方向**：建議直立模式使用。

### 權限需求
- **無障礙服務 (Accessibility Service)**：
  - 用於將懸浮控制按鈕繪製於遊戲畫面上層（`TYPE_ACCESSIBILITY_OVERLAY`）。
  - 用於執行螢幕擷取與自動繪製手勢軌跡 (`dispatchGesture`)。

---

## 3. 🏗️ 核心模組與架構簡介

| 模組 / 檔案 | 說明 |
| :--- | :--- |
| [`MainActivity.kt`](app/src/main/java/com/hairay/autotower/MainActivity.kt) | App 主要入口，提供轉珠模擬器、參數設定與無障礙服務開啟跳轉。 |
| [`AutoTowerAccessibilityService.kt`](app/src/main/java/com/hairay/autotower/accessibility/AutoTowerAccessibilityService.kt) | 無障礙服務主體，管理懸浮按鈕、選單、截圖與流程調度。 |
| [`Solver.kt`](app/src/main/java/com/hairay/autotower/logic/Solver.kt) | Beam-Search 轉珠演算法核心。 |
| [`Evaluator.kt`](app/src/main/java/com/hairay/autotower/logic/Evaluator.kt) | 盤面 Combo 與消除評估器。 |
| [`RuneClassifier.kt`](app/src/main/java/com/hairay/autotower/accessibility/RuneClassifier.kt) | 符石圖像辨識（支援顏色距離與 Template Matching 範本比對）。 |
| [`TemplateStore.kt`](app/src/main/java/com/hairay/autotower/accessibility/TemplateStore.kt) | 符石本地範本圖庫管理（儲存與載入）。 |
| [`CalibrationView.kt`](app/src/main/java/com/hairay/autotower/accessibility/CalibrationView.kt) | 全螢幕盤面範圍框選校正介面。 |
| [`GesturePlayer.kt`](app/src/main/java/com/hairay/autotower/accessibility/GesturePlayer.kt) | 將解盤路徑轉換為平滑手勢並執行播放。 |

---

## 4. 🎛️ 主畫面與模擬器使用指南

開啟 **AutoTower** 應用程式後，介面主要分為三大區域：

1. **模擬器盤面區 ([`BoardView`](app/src/main/java/com/hairay/autotower/ui/BoardView.kt))**：
   - 顯示 5×6 符石盤面。
   - 可直接用手指滑動符石進行手動轉珠練習，放開後自動計算消除 Combo。
2. **轉珠參數設定區**：
   - **步數 (Steps) 滑桿**：設定求解演算法預期移動的最大步數（預設 25 步，最高可調至 50 步）。
   - **允許斜轉 (Diagonal) 核取方塊**：勾選時允許對角線 8 方向移動；取消勾選則僅允許上下左右 4 方向。
3. **控制按鈕區**：
   - 🎲 **洗牌 (Shuffle)**：隨機重新刷出一副全新的 5×6 符石盤面。
   - 🤖 **模擬自動轉珠 (Auto Solve)**：啟動求解器計算最佳路徑並在模擬器上動畫演示播放。
   - ⚡ **開啟無障礙服務 (Settings)**：一鍵開啟系統設定頁面以啟用 AutoTower 無障礙服務。

---

## 5. ⚡ 實戰自動轉珠服務說明

當無障礙服務啟用後，畫面上會出現一個浮動的圓形懸浮按鈕（標示 **「轉」**）。

### 懸浮鈕操作方式

| 操作方式 | 功能動作 | 說明 |
| :--- | :--- | :--- |
| **點擊 (Tap)** | **一鍵自動轉珠** | 立即擷取當前遊戲畫面 ➔ 辨識盤面符石 ➔ 求解最佳路線 ➔ 在遊戲中自動模擬手勢轉珠。 |
| **拖曳 (Drag)** | **移動懸浮鈕** | 拖動至畫面上任意不遮擋遊戲介面的位置。 |
| **長按 (Long-Press)** | **開啟設定與校正選單** | 彈出長按選單，進行盤面校正與範本圖庫建置。 |

---

## 6. 🛠️ 首次使用校正與範本圖庫建立流程

為了確保在遊戲實戰中能 100% 正確辨識盤面位置與符石種類，首次使用請依照以下步驟進行設定：

### 步驟 1：開啟遊戲並長按懸浮鈕
1. 打開《神魔之塔》或目標遊戲並進入戰鬥盤面。
2. 長按 AutoTower 懸浮鈕 **「轉」** 彈出功能選單。

### 步驟 2：① 框選盤面範圍
1. 點擊選單中的 **「① 框選盤面範圍」**。
2. 系統會載入並顯示先前設定的藍色範圍框（附帶 5×6 網格與調校控制點）：
   - **平移位置**：按住範圍框內部拖曳，即可整體平移調整位置。
   - **調整大小**：按住 4 個角落圓點或 4 條邊線中點拖曳，即可微調寬度與高度。
   - **重新劃框**：點擊下方 **「🔄 重拉」** 按鈕或直接在空白處拖曳，即可重新繪製全新框線。
3. 確認 5×6 虛線網格精確對齊盤面上的每顆符石後，點擊下方 **「✓ 確定儲存」** 儲存座標。

### 步驟 3：② 建立珠子圖庫（強烈推薦 ⭐）
1. 點擊選單中的 **「② 建立珠子圖庫（推薦）」**。
2. 系統會截取當前盤面並開啟範本採樣介面，畫面上方會依序提示目前要採樣的符石種類（水 ➔ 火 ➔ 木 ➔ 光 ➔ 暗 ➔ 心）。
3. 點擊畫面上對應種類的符石位置，系統會自動擷取該符石特徵並儲存。
4. 點擊 **「下一種符石」** 依次完成 6 種符石採樣，採樣完成後圖庫即可使用。

### 步驟 4：③ 測試辨識結果
1. 點擊選單中的 **「③ 測試辨識結果」**。
2. 系統會截取盤面並將辨識結果（文字標籤 overlay）覆蓋在畫面上。
3. 確認每顆符石辨識結果皆與遊戲內完全一致後，點擊任意處退出。

> 💡 **重設校正**：若未來更換遊戲皮膚或發現辨識異常，點擊選單中的 **「④ 清除所有校正」** 即可清除圖庫重新建立。

---

## 7. ⚙️ 進階參數與演算法說明

在 [`Prefs.kt`](app/src/main/java/com/hairay/autotower/accessibility/Prefs.kt) 與 [`Solver.kt`](app/src/main/java/com/hairay/autotower/logic/Solver.kt) 中提供以下可調參數：

- **Beam Width (`beam` 預設: 600)**：
  - 每一步搜尋保留的候選盤面數量。數值越高求出的 Combo 數可能更多，但計算耗時會增加。
- **Max Steps (`steps` 預設: 25)**：
  - 轉珠路徑的最大步數。數值越大路線越長，在盤面混亂時能獲得更高 Combo。
- **Diagonal (`diagonal` 預設: true)**：
  - 是否啟用斜轉。斜轉可以有效縮短移動距離並獲得更高平均 Combo。

---

## 8. ❓ 常見問題與疑難排解 (FAQ)

### Q1：點擊懸浮鈕提示「需要 Android 14 以上才能擷取螢幕」？
- **原因**：系統無障礙畫面截圖 API (`takeScreenshot`) 需 Android 14 (API 34) 以上支援。
- **解決方案**：請確認裝置系統版本已升級至 Android 14 或以上。

### Q2：自動轉珠時手勢滑動位置偏離符石中心？
- **原因**：盤面校正框選不夠精確。
- **解決方案**：長按懸浮鈕選擇 **「① 框選盤面範圍」**，重新精確拉出包含 5×6 符石區域的矩形框。

### Q3：符石辨識錯誤（例如水珠被看成光珠）？
- **原因**：僅使用預設顏色辨識時受遊戲背景光影或特殊皮膚影響。
- **解決方案**：請使用選單 **「② 建立珠子圖庫」** 功能建立實體符石範本，即可解決 99% 的辨識問題。

---

*手冊製作日期：2026年8月*
