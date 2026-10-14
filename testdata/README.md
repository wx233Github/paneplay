# testdata/

## cover-art-sample.mp4

**用途**：真机清单**第 36 条** —— 验证「视频带**内嵌封面（cover art）**时，缩略图取的是封面还是视频帧」。

**怎么造的**（ffmpeg 6.1.1，可复现）：

```bash
# 1) 视频体：5 秒 720p 测试图案（每帧都不同，便于与封面区分）
ffmpeg -y -f lavfi -i testsrc2=size=1280x720:rate=30 -t 5 \
  -pix_fmt yuv420p -c:v libx264 -preset veryfast -crf 30 _body.mp4
# 2) 封面：纯品红（一眼可辨）
ffmpeg -y -f lavfi -i color=c=magenta:size=640x360 -frames:v 1 -q:v 3 _cover.jpg
# 3) 把封面作为 attached_pic 挂上去（mp4 会写成 udta/covr 原子）
ffmpeg -y -i _body.mp4 -i _cover.jpg -map 0 -map 1 -c copy \
  -disposition:v:1 attached_pic cover-art-sample.mp4
```

**文件事实**（`ffprobe` 核过）：流 0 = h264 视频（default）；流 1 = mjpeg（`attached_pic=1`）；
容器内含 `covr` 原子；约 635KB。

**真机怎么验**：

1. 把 `cover-art-sample.mp4` 放到手机的 Download 目录；
2. 打开观澜 → 视频库应能列出它；
3. **看缩略图**：
   - 显示**纯品红** = 读到了内嵌封面 ✓（`LibraryThumbnailCache.readEmbeddedArtwork` 走的就是这条路）
   - 显示**彩条测试图案** = 没用封面、退回了视频帧 ✗
4. 收藏页 / 历史页里的缩略图同样看一眼 ✓。
