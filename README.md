# 🎤 语音（安卓版 / Android）

电脑版的手机版本：悬浮麦克风自己开、自己关；点一下说话，再点一下，识别出的文字自动复制到剪贴板，自己粘贴到正在用的输入框。
Android version of Yuyin: a floating mic you turn on/off yourself; tap to speak, tap again, and the recognised text is copied to the clipboard for you to paste.

> 状态：第一版（0.2），实验中。改用「不需要无障碍服务」的方案，避免被 Google Play 保护机制拦截安装。

## 这一版和上一版的区别

上一版用「无障碍服务」跟着 Gboard 自动出现、自动填字，结果在没有 Play 商店审核记录的情况下，安装时会被 Google Play 保护机制直接拦截（"为了保护您的设备，系统已屏蔽应用"）。这一版去掉了无障碍服务：

- 麦克风不再跟着键盘自动出现，由你自己在应用里点「开启／关闭悬浮麦克风」。
- 识别完的文字**自动复制到剪贴板**，不会自动填进输入框，需要自己长按输入框粘贴。**用 Gboard 的话，复制后候选栏通常会出现一个剪贴板提示，点一下更快，不用长按菜单。**
- 「应用排除名单」改用「使用情况访问权限」判断当前在用哪个软件，这是可选的一步，不用也能正常使用悬浮麦克风。

这样应该不会再被安装拦截；但我没法在这里验证，需要你实际装一次确认。

## ⚠️ 使用前请了解 / Please read first

**中文**

1. 本软件为**马来西亚的语言环境**设计，适合**华语＋马来文**、**英文＋华语**等；其他地方也能使用，但没有专门优化。
2. 悬浮麦克风由你自己开关。点一下说话，再点一下结束，文字会自动复制到剪贴板。
3. 需要**悬浮窗权限**显示麦克风按钮；**使用情况访问权限**可选，只用于应用名单。两者都不是无障碍服务，不会读取屏幕内容。
4. 识别时，**录音会上传到你自己填写密钥的云端服务（Gemini / Groq）**，请勿用于涉及隐私的内容。
5. 识别结果可能出错，药品、金额、证件等重要内容请人工核对。

**English**

1. This app is designed for the language environment in **Malaysia**, suited to **Chinese + Malay**, **English + Chinese** and similar mixes.
2. You turn the floating mic on/off yourself. Tap to speak, tap again to stop — the text is copied to the clipboard.
3. It needs the **"display over other apps"** permission to show the mic; **"usage access"** is optional, used only for the app list. Neither reads your screen content.
4. **Your recording is uploaded to the cloud service (Gemini / Groq) for which you entered your own API key.** Do not use it for private content.
5. Results may be wrong. Please double-check medicine, money amounts, ID numbers yourself.

## 📦 怎么得到安装包（APK）

1. 本仓库的 **Actions** 页会在每次提交后自动编译。
2. 点最新一次运行（绿色 ✓），拉到页面最下面的 **Artifacts**，下载 `yuyin-android-apk`（zip）。
3. 解压得到 apk，传到手机，**先解压再安装**，不要直接在压缩包里点开安装。

## 📱 第一次使用

1. 打开「语音」，阅读说明，点「我已了解并同意」。
2. 允许麦克风。
3. 打开「在其他应用上层显示」权限（第 2 步按钮）。
4. 安卓 13 及以上，允许通知。
5. 填 Gemini 和/或 Groq 密钥（[Gemini](https://aistudio.google.com/apikey)、[Groq](https://console.groq.com/keys)）。
6. 点「🟢 开启悬浮麦克风」，会出现一个绿色圆点，可以拖到任意位置。
7. 打开任意输入框，点绿色麦克风说话，再点一下结束，文字复制好后自己粘贴。

## 隐私说明（技术细节）

这一版不使用无障碍服务：不读取其他软件的屏幕内容，不知道你在其他软件里打了什么字。「使用情况访问权限」只用来判断当前最前面是哪个 app（用于应用名单），不读取该 app 里面的任何内容。录音只在你点麦克风之后开始，结束后上传到你自己填了密钥的服务商，之后不保留在本机。

## 许可证

请自行补充（例如 MIT）。
