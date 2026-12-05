# 🎤 语音（安卓版 / Android）

电脑版的手机版本：键盘（Gboard）弹出时，键盘上方自动出现一个悬浮麦克风；点一下说话，再点一下，识别出的文字直接填进正在输入的输入框。
Android version of Yuyin: a floating mic appears above Gboard; tap, speak, tap again, and the text is filled into the current input box.

> 状态：第一版（0.1），实验中。 Status: first version (0.1), experimental.

## ⚠️ 使用前请了解 / Please read first

**中文**

1. 本软件为**马来西亚的语言环境**设计，适合**华语＋马来文**、**英文＋华语**等；其他地方也能使用，但没有专门优化。
2. 本软件与 **Gboard** 配合使用，是第三方软件，**与谷歌无关**。
3. 需要开启**无障碍服务**：用于判断键盘是否弹出，并把识别出的文字填入输入框。**不会读取密码栏，也不会记录你在其他软件里输入的内容。**
4. 识别时，**录音会上传到你自己填写密钥的云端服务（Gemini / Groq）**，请勿用于涉及隐私的内容。
5. 识别结果可能出错，药品、金额、证件等重要内容请人工核对。

**English**

1. This app is designed for the language environment in **Malaysia**, suited to **Chinese + Malay**, **English + Chinese** and similar mixes. It can be used elsewhere, but is not specially optimised for it.
2. It works together with **Gboard**. It is third-party software and is **not affiliated with Google**.
3. It needs the **Accessibility Service**: to detect when the keyboard appears and to fill the recognised text into the input box. **It does not read password fields and does not record what you type in other apps.**
4. When recognising, **your recording is uploaded to the cloud service (Gemini / Groq) for which you entered your own API key.** Do not use it for private or sensitive content.
5. Results may be wrong. Please double-check medicine, money amounts, ID numbers and other important content yourself.

## 📦 怎么得到安装包（APK）

1. 本仓库的 **Actions** 页会在每次提交后自动编译。
2. 点最新一次运行（绿色 ✓），拉到页面最下面的 **Artifacts**，下载 `yuyin-android-apk`（zip）。
3. 解压得到 `app-debug.apk`，传到手机安装（要允许「安装未知应用」）。

## 📱 第一次使用

1. 打开「语音」，阅读说明，点「我已了解并同意」。
2. 允许麦克风。
3. **安卓 13 及以上**：应用信息 → 右上角 ⋮ → **允许受限制的设置**；再到 无障碍 → 语音 → 打开。
4. 填 Gemini 和/或 Groq 密钥（[Gemini](https://aistudio.google.com/apikey)、[Groq](https://console.groq.com/keys)，免费额度由服务商决定，可能变化）。
5. 打开任意输入框，键盘弹出后，点绿色麦克风说话，再点一下结束。

## 第一版有 / 没有

有：跟随 Gboard 的悬浮麦克风、云端识别（Gemini / Groq 自动切换）、填入文字、密码框不显示、应用名单（排除 / 只在这些软件显示）、六种说话语言、常用词、自定义替换规则、说明页（中/英）。

没有（后续分批加）：华语/马来文数字转换、地名与常用词按发音纠正、简繁转换、界面语言切换、本地识别。

## 隐私说明（技术细节）

无障碍服务只做三件事：检测键盘窗口是否出现、读取当前获得焦点的输入框（仅在插入文字时读取其现有内容以便插到光标处，不保存、不上传）、把识别结果填进去。密码框一律跳过。录音只在你点麦克风之后开始，结束后上传到你自己填了密钥的服务商。

## 许可证

请自行补充（例如 MIT）。
