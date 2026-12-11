package app.phoneinput.desktop.screen

import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_FLAG_LOW_DELAY
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_H264
import org.bytedeco.ffmpeg.global.avcodec.av_new_packet
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_decoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_frame
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_packet
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_BGRA
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.swscale.SWS_BILINEAR
import org.bytedeco.ffmpeg.global.swscale.sws_freeContext
import org.bytedeco.ffmpeg.global.swscale.sws_getCachedContext
import org.bytedeco.ffmpeg.global.swscale.sws_scale
import org.bytedeco.ffmpeg.swscale.SwsContext
import org.bytedeco.ffmpeg.swscale.SwsFilter
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.DoublePointer
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.javacpp.PointerPointer

/**
 * Decodes the phone's H.264 stream with FFmpeg into BGRA pictures for [FrameSink].
 * Not thread-safe: one decoding thread per instance.
 */
class H264Decoder(private val sink: (width: Int, height: Int, bgra: ByteArray) -> Unit) : AutoCloseable {
    private var ctx: AVCodecContext
    private val frame: AVFrame = av_frame_alloc()
    private var sws: SwsContext? = null
    private var out: BytePointer? = null
    private var outSize = 0
    private var pixels = ByteArray(0)
    private var pending: ByteArray? = null

    init {
        val codec = avcodec_find_decoder(AV_CODEC_ID_H264) ?: throw IllegalStateException("No H.264 decoder in FFmpeg")
        ctx = avcodec_alloc_context3(codec)
        ctx.flags(ctx.flags() or AV_CODEC_FLAG_LOW_DELAY)
        val r = avcodec_open2(ctx, codec, null as AVDictionary?)
        check(r >= 0) { "Couldn't open the H.264 decoder ($r)" }
    }

    /**
     * Feeds one encoder output buffer. The encoder's config (SPS/PPS) comes as its own buffer;
     * it's kept and sent together with the next picture, as FFmpeg's decoder prefers.
     */
    fun decode(data: ByteArray, config: Boolean, ptsUs: Long) {
        if (config) {
            pending = data
            return
        }
        val bytes = pending?.let { it + data } ?: data
        pending = null
        val pkt = av_packet_alloc()
        try {
            if (av_new_packet(pkt, bytes.size) < 0) return
            pkt.data().put(bytes, 0, bytes.size)
            pkt.pts(ptsUs)
            if (avcodec_send_packet(ctx, pkt) < 0) return
        } finally {
            av_packet_free(pkt)
        }
        while (avcodec_receive_frame(ctx, frame) >= 0) convert(frame)
    }

    private fun convert(f: AVFrame) {
        val w = f.width()
        val h = f.height()
        if (w <= 0 || h <= 0) return
        sws = sws_getCachedContext(sws, w, h, f.format(), w, h, AV_PIX_FMT_BGRA, SWS_BILINEAR, null as SwsFilter?, null as SwsFilter?, null as DoublePointer?)
        val size = w * h * 4
        if (size != outSize) {
            out?.deallocate()
            out = BytePointer(size.toLong())
            outSize = size
            pixels = ByteArray(size)
        }
        val dst = out!!
        val dstData = PointerPointer<BytePointer>(1).put(dst)
        val dstStride = IntPointer(1).put(w * 4)
        sws_scale(sws, f.data(), f.linesize(), 0, h, dstData, dstStride)
        dstData.deallocate()
        dstStride.deallocate()
        dst.position(0).get(pixels, 0, size)
        sink(w, h, pixels)
    }

    override fun close() {
        av_frame_free(frame)
        avcodec_free_context(ctx)
        sws?.let { sws_freeContext(it) }
        out?.deallocate()
    }
}
