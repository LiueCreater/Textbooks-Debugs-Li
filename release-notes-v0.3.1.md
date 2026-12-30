# WoduChapterSpider v0.3.1（textbooks.debugs.li）

Textbooks-Debugs-Li 仓库的首个发布版本。

## 主要变更

- 应用包名由 `com.anttools.woduspider` 修改为 `textbooks.debugs.li`：`namespace`、`applicationId`、Kotlin 源码包路径与全部 `import` 同步更新；FileProvider authority 仍由 `${applicationId}.fileprovider` 自动生成（即 `textbooks.debugs.li.fileprovider`）。
- 应用源码归档至仓库 `android/` 目录；选择器配置 Skill 归档至 `skill/novel-selector-config/`。
- 保留 v0.3.1 全部功能：三种抓取模式、批量暂停/继续、断网自动暂停、选择器文本导入/导出、目录搜索与序号跳转、横屏/宽屏双栏、GBK/GB2312 编码探测、`<br>` 正文分段回退与 xyyuedu 选择器预设。

## 验证结果

- 单元测试：17 个测试类、81 个用例全部通过。
- `assembleDebug` 构建成功；APK 校验 `package=textbooks.debugs.li`、`versionName=0.3.1`、`versionCode=4`、`minSdk=24`、`targetSdk=34`、`compileSdk=34`。

## 附件说明

| 附件 | 说明 |
| --- | --- |
| `WoduChapterSpider-v0.3.1-textbooks.debugs.li.apk` | Debug 签名 APK |
| `WoduChapterSpider-v0.3.1-textbooks.debugs.li-src.zip` | 源码 ZIP（含 Gradle 工程与预设） |
| `novel-selector-config-skill.zip` | 选择器配置 Skill 包 |

## 合规边界

本应用仅限个人学习与技术验证，禁止商用、二次发布或传播全文；robots.txt 检查仅作提示不阻断；不提供验证码绕过或登录破解能力。
