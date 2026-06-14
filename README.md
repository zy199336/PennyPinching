# PennyPinching

PennyPinching 是一个以“存钱目标”为中心的 Android 记账 App。用户先输入月收入，选择省钱形象，App 根据形象推荐月存钱目标，然后在日常记账时持续显示本月还能花多少钱和存钱完成度。

## 展示

![PennyPinching 功能展示](docs/images/app-showcase.svg)

## 当前实现

- Android Kotlin + Jetpack Compose。
- 首次启动配置月收入和省钱形象。
- 三种省钱形象：零钱罐 20%、铁公鸡 50%、貔貅精 80%。
- 首页显示月收入、目标存钱、已存钱、已支出、剩余可花、还差多少、完成度。
- 支持记录支出、收入、存钱。
- 支持交易明细查看、编辑、删除。
- 支持 25%、50%、75%、100% 阶段奖励徽章。
- 设置页支持修改月收入、修改形象、清空本地数据。
- 小组页已接入 Supabase Auth + REST：支持注册、登录、同步本机数据、创建小组、邀请码加入、读取比赛排行榜和共同存钱进度。
- Supabase SQL 位于 `docs/supabase.sql`。
- Supabase Kotlin 接口位于 `app/src/main/java/com/pennypinching/app/supabase/SupabaseContracts.kt`。
- Supabase REST 实现位于 `app/src/main/java/com/pennypinching/app/supabase/SupabaseRestRepository.kt`。

## 构建

Windows：

```powershell
.\gradlew.bat assembleDebug
```

macOS / Linux：

```bash
./gradlew assembleDebug
```

## Supabase

1. 在 Supabase 项目中启用 Auth。
2. 在 SQL Editor 执行 `docs/supabase.sql`。
3. 如果此前已经执行过旧版 SQL，请再执行 `docs/supabase_rls_fix.sql`，修复小组 RLS 递归并添加邀请码加入 RPC。
4. Android 端已经内置当前项目的 Supabase URL 和 publishable key，位置在 `SupabaseConfig.kt`。
