package com.padnotes.app.paint

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.FileDescriptor
import java.io.IOException

/** Small pictures of a painting after each step, which become a video of how it was made. */
class Timelapse(private val directory: File) {
    /** In the order they were painted. The names are numbers with leading zeros. */
    val frames: List<File> get() = directory.listFiles { _, name -> name.endsWith(".jpg") }.orEmpty().sortedBy { it.name }

    /** When there are too many, every second one goes. The video keeps its length and covers it all. */
    fun add(picture: Picture) {
        directory.mkdirs()
        val kept = frames
        val number = (kept.lastOrNull()?.nameWithoutExtension?.toIntOrNull() ?: 0) + 1
        val file = File(directory, "%07d.jpg".format(java.util.Locale.ROOT, number))
        val temporary = File(directory, "new")
        temporary.outputStream().use { picture.toBitmap(WIDTH).compress(Bitmap.CompressFormat.JPEG, 85, it) }
        temporary.renameTo(file)
        if (kept.size >= MAX_FRAMES) kept.filterIndexed { i, _ -> i % 2 == 1 }.forEach { it.delete() }
    }

    /** Writes an MP4 file. [last] is shown a little longer at the end. */
    fun writeVideo(output: FileDescriptor, last: Bitmap) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, RATE)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val files = frames
        val repeat = (RATE * SHORTEST_SECONDS / maxOf(files.size, 1)).coerceIn(1, 8)
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val video = Video(codec, MediaMuxer(output, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4))
            try {
                for (file in files) {
                    val image = BitmapFactory.decodeFile(file.path) ?: continue
                    if (image.width == WIDTH && image.height == HEIGHT) video.add(image, repeat)
                }
                video.add(last, RATE * 2)
                video.finish()
            } finally {
                video.release()
            }
        } finally {
            codec.release()
        }
    }

    private class Video(private val codec: MediaCodec, private val muxer: MediaMuxer) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1
        private var count = 0L
        private val pixels = IntArray(WIDTH * HEIGHT)

        fun add(image: Bitmap, times: Int) {
            image.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
            repeat(times) {
                val index = nextInput()
                writeYuv(codec.getInputImage(index) ?: throw IOException("The encoder takes no pictures"))
                codec.queueInputBuffer(index, 0, WIDTH * HEIGHT * 3 / 2, count++ * 1_000_000 / RATE, 0)
                drain(wait = 0)
            }
        }

        private fun nextInput(): Int {
            repeat(MAX_TRIES) {
                val index = codec.dequeueInputBuffer(WAIT_US)
                if (index >= 0) return index
                drain(wait = 0)
            }
            throw IOException("The encoder does not respond")
        }

        /** BT.601 with limited range, which is what players assume. */
        private fun writeYuv(image: android.media.Image) {
            val (luma, blue, red) = image.planes
            Pixels.rows(HEIGHT) { y ->
                for (x in 0 until WIDTH) {
                    val c = pixels[y * WIDTH + x]
                    val value = ((66 * (c shr 16 and 255) + 129 * (c shr 8 and 255) + 25 * (c and 255) + 128) shr 8) + 16
                    luma.buffer.put(y * luma.rowStride + x * luma.pixelStride, value.toByte())
                }
            }
            Pixels.rows(HEIGHT / 2) { y ->
                for (x in 0 until WIDTH / 2) {
                    val c = pixels[y * 2 * WIDTH + x * 2]
                    val r = c shr 16 and 255
                    val g = c shr 8 and 255
                    val b = c and 255
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    blue.buffer.put(y * blue.rowStride + x * blue.pixelStride, u.toByte())
                    red.buffer.put(y * red.rowStride + x * red.pixelStride, v.toByte())
                }
            }
        }

        /** Moves finished video into the file. Returns true at the end of the video. */
        private fun drain(wait: Long): Boolean {
            while (true) {
                val index = codec.dequeueOutputBuffer(info, wait)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                } else if (index < 0) {
                    return false
                } else {
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (info.size > 0 && !isConfig) muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }
        }

        fun finish() {
            codec.queueInputBuffer(nextInput(), 0, 0, count * 1_000_000 / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            repeat(MAX_TRIES) { if (drain(WAIT_US)) return }
            throw IOException("The encoder does not finish")
        }

        fun release() {
            // Stopping fails if nothing was written; that problem has already been reported.
            runCatching { muxer.stop() }
            muxer.release()
            runCatching { codec.stop() }
        }
    }

    companion object {
        /** Half the size of a painting. Encoders want multiples of 16. */
        const val WIDTH = PAINTING_WIDTH / 2
        const val HEIGHT = PAINTING_HEIGHT / 2
        const val MAX_FRAMES = 400
        private const val RATE = 30
        private const val SHORTEST_SECONDS = 8
        private const val WAIT_US = 10_000L
        private const val MAX_TRIES = 500
    }
}
