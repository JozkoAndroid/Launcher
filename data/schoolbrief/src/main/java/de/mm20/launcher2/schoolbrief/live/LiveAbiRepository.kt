package de.mm20.launcher2.schoolbrief.live

import android.content.Context
import de.mm20.launcher2.schoolbrief.AbiForecast
import de.mm20.launcher2.schoolbrief.AbiRepository
import de.mm20.launcher2.schoolbrief.AbiRules
import de.mm20.launcher2.schoolbrief.AbiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Abi-Stand's private forecast (round 42). Whoever has the link sees the numbers, so it is pasted once per
 * device, kept in [SecretStore] and never logged. The last answer stays on the phone for offline use.
 */
internal class LiveAbiRepository(context: Context) : AbiRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secrets = SecretStore(context)
    private val cache = File(context.filesDir, "schoolbrief/abi.json")
    private var job: Job? = null
    private var lastTry = 0L

    override val state = MutableStateFlow<AbiState>(AbiState.Loading)

    init { scope.launch { if (state.value == AbiState.Loading) state.compareAndSet(AbiState.Loading, saved()) } }

    private fun saved(): AbiState {
        if (secrets.get(Token) == null) return AbiState.NoLink
        return cached()?.let { AbiState.Loaded(it) } ?: AbiState.Loading
    }

    private fun cached(): AbiForecast? = runCatching {
        val (at, body) = cache.readText().split('\n', limit = 2)
        AbiRules.parse(body, at.toLong())
    }.getOrNull()

    @Synchronized
    override fun refresh(force: Boolean) {
        val now = System.currentTimeMillis()
        // The goals come only after Abi-Stand was opened once: look again soon, not in an hour.
        val wait = if ((state.value as? AbiState.Loaded)?.forecast?.next == null) 60_000L else Hour
        if (job?.isActive == true || !force && now - lastTry < wait) return
        lastTry = now
        job = scope.launch {
            val token = secrets.get(Token) ?: run { state.value = AbiState.NoLink; return@launch }
            val old = cached()
            if (!force && old != null && now - old.at < (if (old.next == null) 60_000L else Hour)) { state.value = AbiState.Loaded(old); return@launch }
            if (old == null) state.value = AbiState.Loading
            val next = runCatching { Http.request(AbiRules.url(token)) }.fold(
                { r ->
                    val f = if (r.ok) AbiRules.parse(r.body, now) else null
                    when {
                        f != null -> { save(now, r.body); AbiState.Loaded(f) }
                        r.code == 404 || r.code == 401 || r.code == 403 -> failed(old, AbiState.Problem.LinkRejected)
                        r.ok -> failed(old, AbiState.Problem.Unreadable)
                        else -> failed(old, AbiState.Problem.Offline)
                    }
                },
                { failed(old, AbiState.Problem.Offline) },
            )
            // Another link may have been saved (or removed) while this one was loading.
            if (secrets.get(Token) == token) state.value = next
            // Offline: allowed to try again soon, not only in an hour.
            if (next !is AbiState.Loaded || next.problem != null) lastTry = now - Hour + 60_000L
        }
    }

    private fun failed(old: AbiForecast?, p: AbiState.Problem): AbiState = if (old != null) AbiState.Loaded(old, p) else AbiState.Failed(p)

    private fun save(at: Long, body: String) {
        runCatching { cache.parentFile?.mkdirs(); cache.writeText("$at\n$body") }
    }

    @Synchronized
    override fun setLink(text: String?): Boolean {
        if (text == null) {
            job?.cancel()
            secrets.put(Token, null)
            cache.delete()
            state.value = AbiState.NoLink
            return true
        }
        val token = AbiRules.token(text) ?: return false
        job?.cancel()
        job = null
        secrets.put(Token, token)
        cache.delete()
        state.value = AbiState.Loading
        refresh(force = true)
        return true
    }

    private companion object {
        const val Token = "abi_forecast_token"
        const val Hour = 60 * 60_000L
    }
}
