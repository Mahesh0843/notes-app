package com.padnotes.app.recognition

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Turns handwriting into text. Languages are named by tags such as "en-US". */
interface HandwritingReader {
    suspend fun isReady(language: String): Boolean

    /** Fetches what is needed for a language from the internet. Everything else works without. */
    suspend fun download(language: String)

    /** Deletes what was downloaded, except for the given language. */
    suspend fun removeOthers(keep: String?)

    /** Different readings of a line, the most likely first. [before] is the text that precedes it. */
    suspend fun read(language: String, line: InkLine, before: String): List<String>
}

/** The languages offered. The library knows many more, but the order of the strokes is made for writing from the left. */
val LANGUAGES = listOf(
    "en-US", "en-GB", "en-IN", "hi", "te", "ta", "kn", "ml", "mr", "bn", "gu", "pa", "or", "ne",
    "hi-Latn", "te-Latn", "ta-Latn", "kn-Latn", "ml-Latn",
    "de", "es", "fr", "id", "it", "nl-NL", "pl", "pt-BR", "ru", "tr-TR", "uk", "vi",
)

/** Google's ML Kit. It is only started once it is needed, that is, after the user has turned the reading on. */
class MlKitReader(context: Context, private val executor: Executor) : HandwritingReader {
    private val models by lazy {
        startLibrary(context)
        RemoteModelManager.getInstance()
    }
    private var openLanguage: String? = null
    private var open: DigitalInkRecognizer? = null

    private fun modelOf(language: String): DigitalInkRecognitionModel {
        val id = checkNotNull(DigitalInkRecognitionModelIdentifier.fromLanguageTag(language)) { "Unknown language $language" }
        return DigitalInkRecognitionModel.builder(id).build()
    }

    override suspend fun isReady(language: String): Boolean = models.isModelDownloaded(modelOf(language)).result()

    override suspend fun download(language: String) {
        models.download(modelOf(language), DownloadConditions.Builder().build()).finished()
    }

    override suspend fun removeOthers(keep: String?) {
        if (openLanguage != keep) close()
        for (model in models.getDownloadedModels(DigitalInkRecognitionModel::class.java).result()) {
            if (keep == null || model != modelOf(keep)) models.deleteDownloadedModel(model).finished()
        }
    }

    override suspend fun read(language: String, line: InkLine, before: String): List<String> {
        val ink = Ink.builder()
        for (path in line.strokes) {
            val stroke = Ink.Stroke.builder()
            for (i in path.xs.indices) stroke.addPoint(Ink.Point.create(path.xs[i] - line.area.left, path.ys[i] - line.area.top))
            ink.addStroke(stroke.build())
        }
        val context = RecognitionContext.builder()
            .setPreContext(before.takeLast(LONGEST_CONTEXT))
            .setWritingArea(WritingArea(maxOf(1f, line.area.width), maxOf(1f, line.area.height)))
            .build()
        return recognizer(language).recognize(ink.build(), context).result().candidates.map { it.text }
    }

    private fun recognizer(language: String): DigitalInkRecognizer {
        open?.let { if (openLanguage == language) return it }
        close()
        val options = DigitalInkRecognizerOptions.builder(modelOf(language)).setMaxResultCount(READINGS).setExecutor(executor).build()
        return DigitalInkRecognition.getClient(options).also {
            open = it
            openLanguage = language
        }
    }

    private fun close() {
        open?.close()
        open = null
        openLanguage = null
    }

    private companion object {
        private var started = false

        /** The library refuses to be started twice. */
        @Synchronized
        fun startLibrary(context: Context) {
            if (started) return
            MlKit.initialize(context)
            started = true
        }

        /** The library uses no more than this. */
        const val LONGEST_CONTEXT = 20
        const val READINGS = 5
    }
}

private suspend fun <T : Any> Task<T>.result(): T = checkNotNull(await())

private suspend fun Task<*>.finished() {
    await()
}

private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { waiting ->
    addOnCompleteListener(Runnable::run) { done ->
        val problem = done.exception
        when {
            problem != null -> waiting.resumeWithException(problem)
            done.isCanceled -> waiting.cancel()
            else -> waiting.resume(done.result)
        }
    }
}
