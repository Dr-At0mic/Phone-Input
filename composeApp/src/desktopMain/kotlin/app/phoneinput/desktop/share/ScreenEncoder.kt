package app.phoneinput.desktop.share

import app.phoneinput.desktop.Log
import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.avutil.AVRational
import org.bytedeco.ffmpeg.global.avcodec.AV_PKT_FLAG_KEY
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_encoder_by_name
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_packet
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_frame
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_QUIET
import org.bytedeco.ffmpeg.global.avutil.AV_PICTURE_TYPE_I
import org.bytedeco.ffmpeg.global.avutil.AV_PICTURE_TYPE_NONE
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_BGR0
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_NV12
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_YUV420P
import org.bytedeco.ffmpeg.global.avutil.av_dict_free
import org.bytedeco.ffmpeg.global.avutil.av_dict_set
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_frame_get_buffer
import org.bytedeco.ffmpeg.global.avutil.av_frame_make_writable
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import org.bytedeco.ffmpeg.global.swscale.SWS_BILINEAR
import org.bytedeco.ffmpeg.global.swscale.sws_freeContext
import org.bytedeco.ffmpeg.global.swscale.sws_getContext
import org.bytedeco.ffmpeg.global.swscale.sws_scale
import org.bytedeco.ffmpeg.swscale.SwsContext
import org.bytedeco.ffmpeg.swscale.SwsFilter
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.DoublePointer
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.javacpp.PointerPointer

/** One encoded picture: [config] holds SPS/PPS when it's a key frame. */
class EncodedFrame(val data: ByteArray, val config: ByteArray?, val keyFrame: Boolean, val ptsUs: Long)

/**
 * H.264 for the computer's screen: BGRX pixels in, Annex-B out. Uses the first encoder that opens:
 * NVIDIA, Intel Quick Sync, then OpenH264 (software, everywhere). Windows Media Foundation's
 * encoder is left out: it keeps SPS/PPS out of the stream, which the phone needs inline.
 */
class ScreenEncoder(
    private val srcWidth: Int,
    private val srcHeight: Int,
    val width: Int,
    val height: Int,
    fps: Int,
    bitrate: Int,
    /** Only these encoders, in order (tests); null for the usual list. */
    only: List<String>? = null,
) : AutoCloseable {
    private var ctx: AVCodecContext? = null
    val encoderName: String
    private val frame: AVFrame = av_frame_alloc()
    private val pkt: AVPacket = av_packet_alloc()
    private val sws: SwsContext
    private val src = BytePointer((srcWidth.toLong() * srcHeight * 4))
    private var frameIndex = 0L
    private val fps = fps

    init {
        av_log_set_level(AV_LOG_QUIET)
        var opened: Pair<String, Int>? = null
        for (name in only ?: CANDIDATES) {
            val codec = avcodec_find_encoder_by_name(name) ?: continue
            for (fmt in intArrayOf(AV_PIX_FMT_NV12, AV_PIX_FMT_YUV420P)) {
                val c = tryOpen(codec, name, fmt, fps, bitrate)
                if (c != null) {
                    ctx = c
                    opened = name to fmt
                    break
                }
            }
            if (opened != null) break
        }
        val (name, fmt) = opened ?: throw IllegalStateException("No H.264 encoder could be opened")
        encoderName = name
        Log.i("Screen encoder: $name ${width}x$height @ $fps fps, ${bitrate / 1000} kbit/s")
        frame.format(fmt)
        frame.width(width)
        frame.height(height)
        check(av_frame_get_buffer(frame, 32) >= 0) { "Couldn't allocate a frame" }
        sws = sws_getContext(srcWidth, srcHeight, AV_PIX_FMT_BGR0, width, height, fmt, SWS_BILINEAR, null as SwsFilter?, null as SwsFilter?, null as DoublePointer?)
    }

    private fun tryOpen(codec: AVCodec, name: String, fmt: Int, fps: Int, bitrate: Int): AVCodecContext? {
        val c = avcodec_alloc_context3(codec) ?: return null
        c.width(width)
        c.height(height)
        c.pix_fmt(fmt)
        c.time_base(AVRational().num(1).den(fps))
        c.framerate(AVRational().num(fps).den(1))
        c.bit_rate(bitrate.toLong())
        c.rc_max_rate(bitrate.toLong() * 3 / 2)
        c.rc_buffer_size(bitrate)
        c.gop_size(fps * 4)
        c.max_b_frames(0)
        val opts = AVDictionary(null)
        when (name) {
            "h264_nvenc" -> {
                av_dict_set(opts, "preset", "p2", 0)
                av_dict_set(opts, "tune", "ull", 0)
                av_dict_set(opts, "zerolatency", "1", 0)
            }
            "h264_qsv" -> {
                av_dict_set(opts, "preset", "veryfast", 0)
                av_dict_set(opts, "async_depth", "1", 0)
            }
            "libopenh264" -> av_dict_set(opts, "allow_skip_frames", "1", 0)
        }
        val r = avcodec_open2(c, codec, opts)
        av_dict_free(opts)
        if (r < 0) {
            avcodec_free_context(c)
            return null
        }
        return c
    }

    /**
     * Encodes one picture of [srcWidth]×[srcHeight] BGRX pixels ([pixels] as ARGB ints, the layout
     * of a TYPE_INT_RGB BufferedImage). Returns what the encoder produced (often one frame, may be
     * none while it fills its pipeline).
     */
    fun encode(pixels: IntArray, keyFrame: Boolean): List<EncodedFrame> {
        val c = ctx ?: return emptyList()
        IntPointer(src).put(pixels, 0, minOf(pixels.size, srcWidth * srcHeight))
        av_frame_make_writable(frame)
        val srcData = PointerPointer<BytePointer>(1).put(src)
        val srcStride = IntPointer(1).put(srcWidth * 4)
        sws_scale(sws, srcData, srcStride, 0, srcHeight, frame.data(), frame.linesize())
        srcData.deallocate()
        srcStride.deallocate()
        frame.pts(frameIndex++)
        if (keyFrame) {
            frame.pict_type(AV_PICTURE_TYPE_I)
            frame.flags(frame.flags() or AV_FRAME_FLAG_KEY)
        } else {
            frame.pict_type(AV_PICTURE_TYPE_NONE)
            frame.flags(frame.flags() and AV_FRAME_FLAG_KEY.inv())
        }
        if (avcodec_send_frame(c, frame) < 0) return emptyList()
        val out = ArrayList<EncodedFrame>(1)
        while (avcodec_receive_packet(c, pkt) >= 0) {
            val bytes = ByteArray(pkt.size())
            pkt.data().get(bytes)
            val key = pkt.flags() and AV_PKT_FLAG_KEY != 0
            val (config, rest) = splitConfig(bytes)
            out += EncodedFrame(rest, config, key || config != null, pkt.pts() * 1_000_000L / fps)
            av_packet_unref(pkt)
        }
        return out
    }

    override fun close() {
        ctx?.let { avcodec_free_context(it) }
        ctx = null
        av_frame_free(frame)
        av_packet_free(pkt)
        sws_freeContext(sws)
        src.deallocate()
    }

    companion object {
        /** AV_FRAME_FLAG_KEY (1 << 1); not exported by the Java bindings. */
        private const val AV_FRAME_FLAG_KEY = 2

        private val CANDIDATES = listOf("h264_nvenc", "h264_qsv", "libopenh264")

        /** Moves SPS/PPS NAL units out of an Annex-B packet (the phone's decoder takes them as config). */
        fun splitConfig(b: ByteArray): Pair<ByteArray?, ByteArray> {
            val starts = ArrayList<Int>()
            var i = 0
            while (i + 3 <= b.size) {
                if (b[i].toInt() == 0 && b[i + 1].toInt() == 0 && (b[i + 2].toInt() == 1 || (i + 4 <= b.size && b[i + 2].toInt() == 0 && b[i + 3].toInt() == 1))) {
                    starts += i
                    i += if (b[i + 2].toInt() == 1) 3 else 4
                } else {
                    i++
                }
            }
            if (starts.isEmpty()) return null to b
            val config = java.io.ByteArrayOutputStream()
            val rest = java.io.ByteArrayOutputStream()
            for ((k, s) in starts.withIndex()) {
                val e = if (k + 1 < starts.size) starts[k + 1] else b.size
                val hdr = if (b[s + 2].toInt() == 1) s + 3 else s + 4
                if (hdr >= e) continue
                val type = b[hdr].toInt() and 0x1F
                (if (type == 7 || type == 8) config else rest).write(b, s, e - s)
            }
            return (if (config.size() > 0) config.toByteArray() else null) to rest.toByteArray()
        }

        /** Even size with the longest side at most [maxSize]. */
        fun fit(w: Int, h: Int, maxSize: Int): Pair<Int, Int> {
            val scale = minOf(1.0, maxSize.toDouble() / maxOf(w, h))
            fun even(v: Double) = ((v.toInt()) / 2 * 2).coerceAtLeast(2)
            return even(w * scale) to even(h * scale)
        }
    }
}
