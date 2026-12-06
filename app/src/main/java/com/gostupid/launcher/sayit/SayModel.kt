package com.gostupid.launcher.sayit

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gostupid.launcher.together.Match
import com.gostupid.launcher.together.Person
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The say-it model's life. It is loaded when you start typing, answers the sentences the rules
 * didn't understand, and is let go a minute and a half after you stop: it never sits in memory in the
 * background. Everything runs on one thread of its own, so the screen never waits for it.
 */
object SayModel {
    private const val TAG = "GoSay"
    private const val IDLE_MS = 90_000L
    private const val CONTEXT = 1536
    private const val ANSWER_TOKENS = 96

    /** What the model is doing, for Settings and the say-it line. */
    enum class State { Off, Asleep, Waking, Awake, Failed }
    var state by mutableStateOf(State.Off)
        private set
    /** How long the last answer took, for the Settings row. */
    var lastAnswerMs by mutableStateOf<Long?>(null)
        private set

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "sayit").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val letGo = Runnable { release() }

    // Touched only on the worker thread.
    private var handle = 0L
    private var primed = ""
    private var template: String? = null
    private var grammar: String? = null

    private fun prefs(context: Context) = context.getSharedPreferences("sayit", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", true)
    fun setEnabled(context: Context, on: Boolean) { prefs(context).edit().putBoolean("enabled", on).apply(); if (!on) release(); refresh(context) }

    /** Whether the model can be asked at all: the library is in the app, the file is on the phone, and it's switched on. */
    fun usable(context: Context) = Llama.available && enabled(context) && ModelFile.present(context)

    fun refresh(context: Context) {
        if (state == State.Waking || state == State.Awake) return
        state = if (usable(context)) State.Asleep else State.Off
    }

    private fun cache(context: Context) = File(File(context.filesDir, "sayit").apply { mkdirs() }, "primed.bin")
    /** The saved read of the instructions belongs to one model file; a new file starts afresh. */
    fun forget(context: Context) { cache(context).delete(); main.post { refresh(context) } }

    private fun stayAwake() { main.removeCallbacks(letGo); main.postDelayed(letGo, IDLE_MS) }

    /** Worker thread: the model in memory with these instructions read. Returns false if that can't be had. */
    private fun ready(context: Context, people: List<String>, notes: List<String>): Boolean {
        val app = context.applicationContext
        if (template == null) template = app.assets.open("sayit/system.txt").bufferedReader().use { it.readText() }
        if (grammar == null) grammar = app.assets.open("sayit/grammar.gbnf").bufferedReader().use { it.readText() }
        if (handle == 0L) {
            main.post { state = State.Waking }
            val t = System.currentTimeMillis()
            handle = Llama.load(ModelFile.file(app).absolutePath, threads(), CONTEXT)
            if (handle == 0L) { main.post { state = State.Failed }; return false }
            primed = ""
            Log.i(TAG, "model loaded in ${System.currentTimeMillis() - t} ms")
        }
        val prefix = SayPrompt.prefix(SayPrompt.system(template!!, people, notes))
        if (prefix != primed) {
            main.post { state = State.Waking }
            val t = System.currentTimeMillis()
            if (Llama.prime(handle, prefix, cache(app).absolutePath) <= 0) { primed = ""; main.post { state = State.Asleep }; return false }
            primed = prefix
            Log.i(TAG, "instructions ready in ${System.currentTimeMillis() - t} ms")
        }
        main.post { state = State.Awake }
        return true
    }

    /** The four fast cores on most phones; fewer where there aren't that many. */
    private fun threads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    /** Called as you start typing: gets the model into memory so the first answer isn't the slow one. */
    fun warm(context: Context, people: List<String>, notes: List<String>) {
        if (!usable(context)) return
        stayAwake()
        worker.execute { runCatching { ready(context, people, notes) }.onFailure { Log.w(TAG, "couldn't wake the model", it) } }
    }

    /**
     * Reads the instructions for the first time, straight after the model arrives. It is the one slow
     * step (a quarter of a minute or so) and it is kept afterwards, so it's done now rather than
     * while you wait on your first sentence.
     */
    fun prepare(context: Context) {
        val app = context.applicationContext
        worker.execute {
            runCatching {
                val data = com.gostupid.launcher.together.loadHomeData(app)
                if (usable(app)) { main.post { stayAwake() }; ready(app, data.people.map { it.first }, data.notes) }
            }.onFailure { Log.w(TAG, "couldn't prepare the model", it) }
        }
    }

    /**
     * Asks what a sentence means. Returns a suggestion, or null if the model chose nothing, took too
     * long, or isn't there. If the typing moves on, the question is dropped mid-thought.
     */
    suspend fun ask(context: Context, text: String, people: List<Person>, notes: List<String>, timeoutMs: Long = 25_000): Match? {
        if (!usable(context)) return null
        stayAwake()
        val names = people.map { it.first }
        val wanted = AtomicBoolean(true)
        val answer = CompletableDeferred<Match?>()
        worker.execute {
            answer.complete(runCatching {
                if (!wanted.get() || !ready(context, names, notes) || !wanted.get()) return@runCatching null
                val t = System.currentTimeMillis()
                val out = Llama.ask(handle, SayPrompt.turn(text), grammar!!, ANSWER_TOKENS)
                val took = System.currentTimeMillis() - t
                Log.i(TAG, "answered in $took ms: $out")
                if (out.isEmpty() || !wanted.get()) null else { main.post { lastAnswerMs = took }; SayPrompt.read(out, people, notes) }
            }.onFailure { Log.w(TAG, "the model couldn't answer", it) }.getOrNull())
        }
        return try {
            withTimeoutOrNull(timeoutMs) { answer.await() }.also { if (!answer.isCompleted) { wanted.set(false); Llama.cancel() } }
        } catch (e: CancellationException) {
            // The typing moved on: stop the model where it is; its answer would be to an old question.
            wanted.set(false); Llama.cancel(); throw e
        }
    }

    /** Lets the model go: its memory is handed back. Called when you've stopped typing for a while, and when the phone locks. */
    fun release() {
        main.removeCallbacks(letGo)
        if (!Llama.available) return
        Llama.cancel()
        worker.execute {
            if (handle != 0L) { Llama.free(handle); handle = 0L; primed = ""; Log.i(TAG, "model let go") }
            main.post { if (state != State.Off) state = State.Asleep }
        }
    }
}
