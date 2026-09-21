/*
 * Copyright (C) 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.guanlan.compare.media.ts;

import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.CodecSpecificDataUtil;
import androidx.media3.common.util.ParsableByteArray;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.container.DolbyVisionConfig;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;
import androidx.media3.extractor.ts.PesReader;
import androidx.media3.extractor.ts.SeiReader;
import androidx.media3.extractor.ts.TsExtractor;
import androidx.media3.extractor.ts.TsPayloadReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 在官方 {@link DefaultTsPayloadReaderFactory} 之上，只为 H.265 分支补一件事：把 PMT 里
 * 的杜比视界信令交给 {@link DolbyVisionH265Reader}。
 *
 * <p>为什么不用 fork {@code TsExtractor}：1.11.1 的 {@link TsPayloadReader.EsInfo} 保留了
 * {@code descriptorBytes}（该 ES 在 PMT 里的原始描述符字节），所以 {@code 0xB0} 描述符能在
 * 本工厂内解析出来 —— 这与上游 PR #3280 在 {@code TsExtractor.readEsInfo} 里加
 * {@code dolbyVisionConfig} 字段的目的等价，但无需改动上千行的 {@code TsExtractor}
 * （它是 {@code final}，无法继承；只能靠其 public 构造的 {@code payloadReaderFactory} 参数注入本类）。
 *
 * <p>上游 PR #3280 在 {@code TsExtractor.readEsInfo} 里做了两件相关的事，本类等价复刻：
 *
 * <ol>
 *   <li>{@code 0xB0} → 解出 {@link DolbyVisionConfig} 交给 H265 reader（见 {@link #parseDolbyVisionConfig}）。
 *   <li>{@code 0x05 registration + "DOVI"} → 把 {@code streamType} 改写成 H265。TS 里纯杜比视界流
 *       常用 {@code stream_type = 0x06}（private PES）+ DOVI registration 的形式，此时
 *       {@code TsExtractor} 会先取 ES 描述符解析出的 streamType；1.11.1 不认 DOVI，于是传出
 *       {@code -1}，视频轨会**整条丢失**。本类在 {@link #createPayloadReader} 里按描述符
 *       把这情形接回 H265 分支（见 {@link #hasDolbyVisionRegistration}）。
 * </ol>
 *
 * <p>其余分支一律委托官方实现（含 H.264/H.262/H.263 各自的 CC 解析），避免复制那些分支。
 * 官方 {@code getClosedCaptionFormats} 是 private，H.265 分支要用到，故在本类里完整重写
 * （见 {@link #getClosedCaptionFormats}），语义与 1.11.1 官方实现逐条对齐。
 */
@UnstableApi
public final class DolbyVisionTsPayloadReaderFactory implements TsPayloadReader.Factory {

  /** ATSC A/65 caption_service_descriptor 的 tag。 */
  private static final int DESCRIPTOR_TAG_CAPTION_SERVICE = 0x86;

  /** PMT 里的杜比视界视频描述符（Dolby Vision Streams Within MPEG-2 TS v1.2）。 */
  private static final int TS_PMT_DESC_DOVI = 0xB0;

  /** {@code registration_descriptor}（ISO/IEC 13818-1）。 */
  private static final int TS_PMT_DESC_REGISTRATION = 0x05;

  /** {@code "DOVI"} 的 ASCII 值，与 registration_descriptor 一起出现在纯 DV 流里。 */
  private static final long DOVI_FORMAT_IDENTIFIER = 0x444F5649L;

  /** private PES 的 stream_type（ISO/IEC 13818-1）：真实配置藏在 ES 描述符里。 */
  private static final int TS_STREAM_TYPE_PRIVATE_PES = 0x06;

  private final DefaultTsPayloadReaderFactory delegate;
  private final int flags;
  private final List<Format> closedCaptionFormats;

  /** 用官方默认 flags（0）与空字幕列表构造。 */
  public DolbyVisionTsPayloadReaderFactory() {
    this(/* flags= */ 0, Collections.emptyList());
  }

  /**
   * @param flags {@link DefaultTsPayloadReaderFactory.Flags}，与官方工厂同义（本类只用
   *     {@code FLAG_OVERRIDE_CAPTION_DESCRIPTORS}）。
   * @param closedCaptionFormats 覆写用的 CC 格式列表（{@code FLAG_OVERRIDE_CAPTION_DESCRIPTORS}
   *     未设时仅在 PMT 无 0x86 描述符的情况下作为兜底，与官方行为一致）。
   */
  public DolbyVisionTsPayloadReaderFactory(int flags, List<Format> closedCaptionFormats) {
    this.flags = flags;
    this.closedCaptionFormats = closedCaptionFormats;
    this.delegate = new DefaultTsPayloadReaderFactory(flags, closedCaptionFormats);
  }

  @Override
  public android.util.SparseArray<TsPayloadReader> createInitialPayloadReaders() {
    return delegate.createInitialPayloadReaders();
  }

  @Override
  @Nullable
  public TsPayloadReader createPayloadReader(int streamType, TsPayloadReader.EsInfo esInfo) {
    if (isHevcStream(streamType, esInfo)) {
      DolbyVisionConfig dolbyVisionConfig = parseDolbyVisionConfig(esInfo.descriptorBytes);
      return new PesReader(
          new DolbyVisionH265Reader(
              new SeiReader(getClosedCaptionFormats(esInfo), MimeTypes.VIDEO_MP2T),
              MimeTypes.VIDEO_MP2T,
              dolbyVisionConfig));
    }
    return delegate.createPayloadReader(streamType, esInfo);
  }

  /**
   * 这一路是否按 H.265 处理。
   *
   * <p>两种来源：streamType 已是 H265（{@code 0x24}，或 {@code TsExtractor} 已按 HEVC registration
   * 改写），或 streamType 是 private PES 但描述符里有 DOVI registration —— 后者是上游 PR #3280
   * 在 {@code readEsInfo} 里补的那条路径，1.11.1 会把它算成 {@code -1}。
   */
  private static boolean isHevcStream(int streamType, TsPayloadReader.EsInfo esInfo) {
    if (streamType == TsExtractor.TS_STREAM_TYPE_H265) {
      return true;
    }
    // TsExtractor 对 0x06/0x05 会用 ES 描述符解析结果覆盖 streamType；不认 DOVI 时即 -1。
    return (streamType == -1 || streamType == TS_STREAM_TYPE_PRIVATE_PES)
        && hasDolbyVisionRegistration(esInfo.descriptorBytes);
  }

  /**
   * 遍历 ES 描述符链，找到 {@code 0xB0} 就返回其配置；没有则返回 {@code null}（纯 HEVC）。
   *
   * <p>{@link DolbyVisionConfig#parse} 期望的入参是「从 {@code dv_version_major} 开始的描述符体」，
   * 且只读前 4 字节（major、minor、profile 7 位 + 1 位、level 6 位），因此这里把描述符体单独
   * 复制出来再交给它 —— 不能把整段描述符数组直接传进去（那样首字节会是 tag 而非 major）。
   */
  @Nullable
  private static DolbyVisionConfig parseDolbyVisionConfig(@Nullable byte[] descriptors) {
    if (descriptors == null) {
      return null;
    }
    int position = 0;
    while (position + 2 <= descriptors.length) {
      int tag = descriptors[position] & 0xFF;
      int length = descriptors[position + 1] & 0xFF;
      int bodyStart = position + 2;
      int bodyEnd = bodyStart + length;
      if (bodyEnd > descriptors.length) {
        // 描述符声明越过末尾：与官方 readEsInfo 一致，放弃剩余部分。
        break;
      }
      if (tag == TS_PMT_DESC_DOVI && length >= 4) {
        return DolbyVisionConfig.parse(
            new ParsableByteArray(Arrays.copyOfRange(descriptors, bodyStart, bodyEnd)));
      }
      position = bodyEnd;
    }
    return null;
  }

  /** 描述符链里是否有 {@code 0x05 registration} 且 format_identifier 为 {@code "DOVI"}。 */
  private static boolean hasDolbyVisionRegistration(@Nullable byte[] descriptors) {
    if (descriptors == null) {
      return false;
    }
    int position = 0;
    while (position + 2 <= descriptors.length) {
      int tag = descriptors[position] & 0xFF;
      int length = descriptors[position + 1] & 0xFF;
      int bodyStart = position + 2;
      int bodyEnd = bodyStart + length;
      if (bodyEnd > descriptors.length) {
        break;
      }
      if (tag == TS_PMT_DESC_REGISTRATION && length >= 4) {
        long formatIdentifier =
            ((long) (descriptors[bodyStart] & 0xFF) << 24)
                | ((long) (descriptors[bodyStart + 1] & 0xFF) << 16)
                | ((long) (descriptors[bodyStart + 2] & 0xFF) << 8)
                | (long) (descriptors[bodyStart + 3] & 0xFF);
        if (formatIdentifier == DOVI_FORMAT_IDENTIFIER) {
          return true;
        }
      }
      position = bodyEnd;
    }
    return false;
  }

  /**
   * 完整移植自 media3 1.11.1 {@code DefaultTsPayloadReaderFactory.getClosedCaptionFormats}
   * （官方为 private，本类需要）。
   *
   * <p>语义：设了 {@code FLAG_OVERRIDE_CAPTION_DESCRIPTORS} 就用传入的列表；否则遍历 PMT 描述符，
   * 命中 {@code 0x86} caption_service_descriptor 时按 ATSC A/65 解析出 CEA-608/708 轨道格式，
   * 没有该描述符时回落到传入列表。
   */
  private List<Format> getClosedCaptionFormats(TsPayloadReader.EsInfo esInfo) {
    if ((flags & DefaultTsPayloadReaderFactory.FLAG_OVERRIDE_CAPTION_DESCRIPTORS) != 0) {
      return closedCaptionFormats;
    }
    ParsableByteArray scratchDescriptorData = new ParsableByteArray(esInfo.descriptorBytes);
    List<Format> resolvedFormats = this.closedCaptionFormats;
    while (scratchDescriptorData.bytesLeft() > 0) {
      int descriptorTag = scratchDescriptorData.readUnsignedByte();
      int descriptorLength = scratchDescriptorData.readUnsignedByte();
      int nextDescriptorPosition = scratchDescriptorData.getPosition() + descriptorLength;
      if (descriptorTag == DESCRIPTOR_TAG_CAPTION_SERVICE) {
        // Note: see ATSC A/65 for detailed information about the caption service descriptor.
        resolvedFormats = new ArrayList<>();
        int numberOfServices = scratchDescriptorData.readUnsignedByte() & 0x1F;
        for (int i = 0; i < numberOfServices; i++) {
          String language = scratchDescriptorData.readString(3);
          int captionTypeByte = scratchDescriptorData.readUnsignedByte();
          boolean isDigital = (captionTypeByte & 0x80) != 0;
          String mimeType;
          int accessibilityChannel;
          if (isDigital) {
            mimeType = MimeTypes.APPLICATION_CEA708;
            accessibilityChannel = captionTypeByte & 0x3F;
          } else {
            mimeType = MimeTypes.APPLICATION_CEA608;
            accessibilityChannel = 1;
          }

          // easy_reader(1), wide_aspect_ratio(1), reserved(6).
          byte captionFlags = (byte) scratchDescriptorData.readUnsignedByte();
          // Skip reserved (8).
          scratchDescriptorData.skipBytes(1);

          @Nullable List<byte[]> initializationData = null;
          // The wide_aspect_ratio flag only has meaning for CEA-708.
          if (isDigital) {
            boolean isWideAspectRatio = (captionFlags & 0x40) != 0;
            initializationData =
                CodecSpecificDataUtil.buildCea708InitializationData(isWideAspectRatio);
          }

          resolvedFormats.add(
              new Format.Builder()
                  .setSampleMimeType(mimeType)
                  .setLanguage(language)
                  .setAccessibilityChannel(accessibilityChannel)
                  .setInitializationData(initializationData)
                  .build());
        }
      } else {
        // Unknown descriptor. Ignore.
      }
      scratchDescriptorData.setPosition(nextDescriptorPosition);
    }

    return resolvedFormats;
  }
}
