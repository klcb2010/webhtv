# fengmi 分支

基于 **FongMi/TV 5.8.9（commit `5bf18d6ae8b0ccd9b753ef98f932838de2eb7254`）** 的完整包构建分支。

- 本分支**不含** FongMi 源码，只放：
  - `mod/fengmi/`：全部定制（mod 注入）
  - `.github/workflows/fengmi-build.yml`：CI（拉 5.8.9 源码 → 用 Diaojiangjun/media 源码编 Media3 AAR → 用 FongMi/media@9dae39e9 编 libass AAR（libmedia3ass.so）→ 应用 mod → 出 4 个 APK → 发 Release）
- CI 产物：`fengmi-leanback-arm64_v8a.apk`、`fengmi-leanback-armeabi_v7a.apk`、`fengmi-mobile-arm64_v8a.apk`、`fengmi-mobile-armeabi_v7a.apk`
- Release 名：`fengmi-5.8.9-YYYYMMDD-HHMM`（北京时间），标题 `蜂蜜测试 fengmi-5.8.9-YYYYMMDD-HHMM`

## mod/fengmi 包含什么

| hook | 作用 |
|---|---|
| `apply_fengmi.py` | 包名 `com.fongmi.android.tv` → `com.fongmi.android.test`；应用名 `蜂蜜测试 / 蜂蜜測試`；拷贝 `files/**` |
| `apply_runtime_signer.py` | `RuntimeModule.verifyPackage()` 跳过宿主/模块签名相等校验（让官方签名的 runtime 模块可下载） |
| `apply_webdav.py` | TV（leanback）与手机（mobile）设置页注入「WebDAV 同步」入口 |
| `files/.../fengmi/webdav/` | WebDAV 双向同步实现（配置源 / 播放记录 / 收藏 / 设置四个模块）；同步文件名 `fengmi-sync.json` |
| `apply_libass.py` | 剥掉 `app/libs/lib-exoplayer-release.aar`（`androidx/media3/exoplayer/libass/**`）、`lib-ui-release.aar`（`androidx/media3/ui/libass/**`）里的空壳类、剥掉 `lib-exoplayer-libass-release.aar` 里旧 API 的 `LibassPlaybackSession*`；往 `app/proguard-rules.pro` 追加 libass keep 规则 |
| `files/.../androidx/media3/exoplayer/libass/` | 5.8.9 新 libass API 适配层：`LibassConfiguration`、`LibassFontConfig`、`LibassFontFile`、`LibassSubtitleController`、`LibassPlaybackSession`（内部用 FongMi/media 旧模块的 `LibassMediaState` / `LibassSubtitleView` / `LibassClockRenderer` 实现） |
| `files/.../androidx/media3/ui/libass/LibassPlayerViewController.java` | 把 libass 的 GL 视图挂到 PlayerView，并用 `Player.Listener` 驱动 `setCurrentMediaItem` / `setActiveTracks` / `setVideoSize` |

触发说明：本分支改动（mod/fengmi/** 或本 workflow）推送后自动构建并发布 Release。
