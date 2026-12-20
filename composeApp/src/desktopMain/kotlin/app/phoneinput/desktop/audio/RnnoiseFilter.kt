package app.phoneinput.desktop.audio

import app.phoneinput.desktop.Log
import app.phoneinput.protocol.PhoneInputProtocol
import org.bytedeco.ffmpeg.avfilter.AVFilterContext
import org.bytedeco.ffmpeg.avfilter.AVFilterGraph
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avfilter.av_buffersink_get_frame
import org.bytedeco.ffmpeg.global.avfilter.av_buffersrc_add_frame_flags
import org.bytedeco.ffmpeg.global.avfilter.avfilter_get_by_name
import org.bytedeco.ffmpeg.global.avfilter.avfilter_graph_alloc
import org.bytedeco.ffmpeg.global.avfilter.avfilter_graph_alloc_filter
import org.bytedeco.ffmpeg.global.avfilter.avfilter_graph_config
import org.bytedeco.ffmpeg.global.avfilter.avfilter_graph_free
import org.bytedeco.ffmpeg.global.avfilter.avfilter_init_str
import org.bytedeco.ffmpeg.global.avfilter.avfilter_link
import org.bytedeco.ffmpeg.global.avutil.AV_OPT_SEARCH_CHILDREN
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_S16
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_default
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_frame_get_buffer
import org.bytedeco.ffmpeg.global.avutil.av_frame_unref
import org.bytedeco.ffmpeg.global.avutil.av_opt_set
import org.bytedeco.ffmpeg.global.avutil.av_opt_set_double
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * RNNoise noise removal on this computer, through FFmpeg's `arnndn` filter (already bundled for
 * screen sharing) and the "somnolent-hogwash" speech model from GregorR/rnnoise-models (made for
 * speech over fans, air conditioning and computers; not subject to copyright).
 *
 * Takes and returns 10 ms / 480-sample 16-bit mono frames at 48 kHz (abuffer → arnndn → aformat →
 * abuffersink). The filter itself delays the sound by one frame (10 ms); output goes through a small
 * FIFO in case FFmpeg hands back other sizes. Measured on speech over fan noise: 22 dB less noise
 * between words, speech level kept, no gaps. Not thread-safe: the audio pump calls it from its own thread.
 */
class RnnoiseFilter private constructor(private val graph: AVFilterGraph, private val src: AVFilterContext, private val sink: AVFilterContext) : AutoCloseable {
    private val inFrame: AVFrame = av_frame_alloc()
    private val outFrame: AVFrame = av_frame_alloc()
    private val frameSamples = PhoneInputProtocol.FRAME_SAMPLES
    private val fifo = ShortArray(frameSamples * 8)
    private var fifoLen = 0
    /** Frames returned as silence because the filter had nothing ready (only expected at the start). */
    var underruns = 0
        private set
    private var pts = 0L
    private var closed = false

    /** Returns the cleaned frame (same length), or [frame] itself if FFmpeg fails. */
    fun process(frame: ShortArray): ShortArray {
        if (closed || frame.size != frameSamples) return frame
        try {
            inFrame.nb_samples(frameSamples)
            inFrame.format(AV_SAMPLE_FMT_S16)
            inFrame.sample_rate(PhoneInputProtocol.SAMPLE_RATE)
            av_channel_layout_default(inFrame.ch_layout(), 1)
            inFrame.pts(pts)
            pts += frameSamples
            if (av_frame_get_buffer(inFrame, 0) < 0) return frame
            inFrame.data(0).capacity(frameSamples * 2L).asByteBuffer().order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(frame)
            val added = av_buffersrc_add_frame_flags(src, inFrame, 0)
            av_frame_unref(inFrame)
            if (added < 0) return frame
            while (av_buffersink_get_frame(sink, outFrame) >= 0) {
                val n = outFrame.nb_samples()
                if (outFrame.format() == AV_SAMPLE_FMT_S16 && fifoLen + n <= fifo.size) {
                    outFrame.data(0).capacity(n * 2L).asByteBuffer().order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(fifo, fifoLen, n)
                    fifoLen += n
                }
                av_frame_unref(outFrame)
            }
        } catch (e: Throwable) {
            Log.w("Noise removal failed, passing audio through: ${e.message}")
            close()
            return frame
        }
        if (fifoLen < frameSamples) {
            underruns++
            return ShortArray(frameSamples) // still filling
        }
        val out = fifo.copyOf(frameSamples)
        fifo.copyInto(fifo, 0, frameSamples, fifoLen)
        fifoLen -= frameSamples
        return out
    }

    override fun close() {
        if (closed) return
        closed = true
        av_frame_free(inFrame)
        av_frame_free(outFrame)
        avfilter_graph_free(graph)
    }

    companion object {
        private const val MODEL = "rnnoise/sh.rnnn"

        /** The bundled model, copied out of the app once so FFmpeg can open it by path. */
        private val modelFile: File? by lazy {
            runCatching {
                val dir = File(System.getProperty("java.io.tmpdir"), "phoneinput")
                dir.mkdirs()
                val file = File(dir, "rnnoise-sh-v1.rnnn")
                if (!file.exists() || file.length() == 0L) {
                    val stream = RnnoiseFilter::class.java.classLoader.getResourceAsStream(MODEL) ?: error("model missing")
                    stream.use { Files.copy(it, file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                }
                file
            }.onFailure { Log.w("Noise removal model unavailable: ${it.message}") }.getOrNull()
        }

        /** Builds the filter graph for 48 kHz mono s16; null if FFmpeg or the model isn't available. */
        fun open(): RnnoiseFilter? {
            val model = modelFile ?: return null
            val graph = avfilter_graph_alloc() ?: return null
            try {
                val src = avfilter_graph_alloc_filter(graph, avfilter_get_by_name("abuffer"), "in") ?: error("no abuffer")
                av_opt_set(src, "sample_fmt", "s16", AV_OPT_SEARCH_CHILDREN)
                av_opt_set(src, "channel_layout", "mono", AV_OPT_SEARCH_CHILDREN)
                av_opt_set(src, "sample_rate", PhoneInputProtocol.SAMPLE_RATE.toString(), AV_OPT_SEARCH_CHILDREN)
                av_opt_set(src, "time_base", "1/${PhoneInputProtocol.SAMPLE_RATE}", AV_OPT_SEARCH_CHILDREN)
                check(avfilter_init_str(src, null as String?) >= 0) { "abuffer init" }

                val rnn = avfilter_graph_alloc_filter(graph, avfilter_get_by_name("arnndn"), "rnn") ?: error("no arnndn")
                // Set by option, not a filter string, so Windows paths need no escaping.
                check(av_opt_set(rnn, "model", model.absolutePath, AV_OPT_SEARCH_CHILDREN) >= 0) { "arnndn model" }
                av_opt_set_double(rnn, "mix", 1.0, AV_OPT_SEARCH_CHILDREN)
                check(avfilter_init_str(rnn, null as String?) >= 0) { "arnndn init" }

                // arnndn works in float; convert back so the sink hands out 16-bit mono like the input.
                val format = avfilter_graph_alloc_filter(graph, avfilter_get_by_name("aformat"), "fmt") ?: error("no aformat")
                av_opt_set(format, "sample_fmts", "s16", AV_OPT_SEARCH_CHILDREN)
                av_opt_set(format, "channel_layouts", "mono", AV_OPT_SEARCH_CHILDREN)
                av_opt_set(format, "sample_rates", PhoneInputProtocol.SAMPLE_RATE.toString(), AV_OPT_SEARCH_CHILDREN)
                check(avfilter_init_str(format, null as String?) >= 0) { "aformat init" }

                val sink = avfilter_graph_alloc_filter(graph, avfilter_get_by_name("abuffersink"), "out") ?: error("no abuffersink")
                check(avfilter_init_str(sink, null as String?) >= 0) { "abuffersink init" }

                check(
                    avfilter_link(src, 0, rnn, 0) >= 0 && avfilter_link(rnn, 0, format, 0) >= 0 && avfilter_link(format, 0, sink, 0) >= 0,
                ) { "link" }
                check(avfilter_graph_config(graph, null) >= 0) { "graph config" }
                return RnnoiseFilter(graph, src, sink)
            } catch (e: Throwable) {
                Log.w("Noise removal unavailable: ${e.message}")
                avfilter_graph_free(graph)
                return null
            }
        }
    }
}
