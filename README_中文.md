# SafeCam Video 24

这是 MP4 分段录像版，不再用 JPG 连拍模拟录像。

## 功能

- 实时网页预览
- MP4 分段录像
- HTML5 录像回放
- 自动循环清理旧视频
- 远程设置
- 手电筒补光远程开关
- 实时预览低光增强
- 开机自启
- 最大空间可设置到 100GB

## 默认参数

- PIN：123456
- 端口：8080
- MP4 录像：开启
- 视频质量：HD
- 分段：5 分钟
- 保留：72 小时
- 空间上限：60000 MB

## 关于 24fps

这版使用 CameraX VideoCapture 调用手机系统视频编码器录制 MP4。
实际帧率由手机摄像头和系统编码器决定，常见为 24fps 或 30fps。
它已经不是 1 秒一张图片的模式，流畅度接近普通手机录像。

## 使用

旧手机安装 APK 后点击 START CAMERA SERVER。

实时：
`http://摄像头手机IP:8080/?pin=123456`

远程设置：
`http://摄像头手机IP:8080/settings?pin=123456`

录像回放：
`http://摄像头手机IP:8080/videos?pin=123456`

## 打包

新建 GitHub 仓库，上传解压后的内容。
如果 `.github` 文件夹没上传成功，就手动创建：

`.github/workflows/build-apk.yml`

内容复制根目录 `build-apk.yml`。

Actions 运行：

`Build SafeCam Video 24 APK`
