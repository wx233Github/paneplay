package com.guanlan.compare.media.ts;

import android.net.Uri;
import androidx.annotation.Nullable;
import androidx.media3.common.util.TimestampAdjuster;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.text.DefaultSubtitleParserFactory;
import androidx.media3.extractor.ts.TsExtractor;
import java.util.List;
import java.util.Map;

/**
 * 把官方 {@link DefaultExtractorsFactory} 产出的 {@link TsExtractor} 换成「带杜比视界感知」
 * 的那个（{@link DolbyVisionTsPayloadReaderFactory}），其余解复用器原样透传。
 *
 * <p>为什么是包装而不是继承：{@code DefaultExtractorsFactory} 是 {@code final}，也没有
 * 「自定义 TsPayloadReader.Factory」的配置项（只有 flags / mode / 时间戳窗口）。所以只能在
 * 它返回的数组里把 TS 那一个实例替换掉。
 *
 * <p>对非杜比视界的流行为完全不变：{@link DolbyVisionTsPayloadReaderFactory} 只在 PMT 里
 * 真的出现 {@code 0xB0} 描述符时才改变 Format，否则走的还是官方 {@link TsExtractor} 逻辑；
 * 而且官方工厂会用它自己的默认 {@code DefaultTsPayloadReaderFactory} 处理其余分支。
 *
 * <p>⚠ 这里复刻了 {@code DefaultExtractorsFactory} 构造 {@link TsExtractor} 时的默认取值
 * （{@code MODE_SINGLE_PMT}、flags = 0、{@code DefaultSubtitleParserFactory}）。项目若开始
 * 用 {@code setTsExtractorFlags} / {@code setTsExtractorMode} / 自定义字幕解析器，必须同步
 * 本类，否则那些设置会在 TS 这一路上被本类覆盖掉。
 */
@UnstableApi
public final class DolbyVisionExtractorsFactory implements ExtractorsFactory {

  private final DefaultExtractorsFactory delegate;
  private final int tsTimestampSearchBytes;

  /**
   * @param tsTimestampSearchBytes 与 {@code DefaultExtractorsFactory.setTsExtractorTimestampSearchBytes}
   *     同义：TS 算时长时搜索时间戳的字节窗口。默认 600 包对 4K 大文件太小，PCR 扫不到时长就是
   *     未知（进度条拖不动），所以调用方会传一个更大的值。
   */
  public DolbyVisionExtractorsFactory(int tsTimestampSearchBytes) {
    this.tsTimestampSearchBytes = tsTimestampSearchBytes;
    // 官方工厂照常承担其余全部容器；本类只替换它产出的 TsExtractor。
    this.delegate = new DefaultExtractorsFactory();
  }

  @Override
  public Extractor[] createExtractors() {
    return createExtractors(Uri.EMPTY, java.util.Collections.emptyMap());
  }

  @Override
  public Extractor[] createExtractors(
      @Nullable Uri uri, Map<String, List<String>> responseHeaders) {
    Extractor[] base = delegate.createExtractors(uri, responseHeaders);
    Extractor[] replaced = new Extractor[base.length];
    for (int i = 0; i < base.length; i++) {
      replaced[i] =
          base[i] instanceof TsExtractor
              ? new TsExtractor(
                  TsExtractor.MODE_SINGLE_PMT,
                  /* extractorFlags= */ 0,
                  new DefaultSubtitleParserFactory(),
                  new TimestampAdjuster(/* firstSampleTimestampUs= */ 0),
                  new DolbyVisionTsPayloadReaderFactory(),
                  tsTimestampSearchBytes)
              : base[i];
    }
    return replaced;
  }
}
