package space.thefive.hr.core.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Storage boundary for the rotating refresh token only.
 * Access tokens remain strictly in memory and are never persisted.
 */
interface RefreshTokenStore {
    fun read(): String?
    fun save(refresh: String)
    fun clear()
}

/**
 * In-memory no-op implementation used before platform Keystore wiring or in unit tests.
 */
class InMemoryRefreshTokenStore : RefreshTokenStore {
    @Volatile
    private var token: String? = null

    override fun read(): String? = token

    override fun save(refresh: String) {
        token = refresh
    }

    override fun clear() {
        token = null
    }
}

/**
 * Sole owner of session access and refresh tokens across both the clean `/v1` client
 * and the deprecated `mobile/` bridge.
 *
 * All refresh-token reads, writes, clears, and refresh executions are serialized through
 * a single-flight [Mutex] so old and new clients can never race on Supabase refresh tokens
 * and trigger reused-token session revocation.
 */
class AuthTokenOwner(
    private val refreshStore: RefreshTokenStore,
) {
    private val lock = Mutex()

    @Volatile
    private var accessTokenInMemory: String? = null

    @Volatile
    private var workplaceIdInMemory: String? = null

    private val _sessionExpiredEvents = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val sessionExpiredEvents: SharedFlow<Unit> = _sessionExpiredEvents.asSharedFlow()

    /** Returns the current in-memory access token without blocking. Never persisted. */
    fun accessToken(): String? = accessTokenInMemory

    /** Returns the current in-memory verified workplace/org ID without blocking. */
    fun workplaceId(): String? = workplaceIdInMemory

    /** Stores the verified workplace/org ID in memory (trimmed; blank becomes null). */
    fun setWorkplaceId(id: String?) {
        workplaceIdInMemory = id?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Emits a session-expired signal for UI/navigation layers to react and route to sign-in. */
    fun notifySessionExpired() {
        _sessionExpiredEvents.tryEmit(Unit)
    }

    /** Reads the persisted refresh token through the single-flight mutex. */
    suspend fun readRefreshToken(): String? = lock.withLock {
        refreshStore.read()
    }

    /** Persists a rotated refresh token through the single-flight mutex. */
    suspend fun saveRefreshToken(refresh: String) = lock.withLock {
        require(refresh.isNotBlank()) { "refresh_token_blank" }
        refreshStore.save(refresh)
    }

    /** Updates the in-memory access token and optionally persists the rotating refresh token. */
    suspend fun setSessionTokens(
        access: String,
        refresh: String,
        persistRefresh: Boolean,
    ) = lock.withLock {
        require(access.isNotBlank() && refresh.isNotBlank()) { "session_tokens_blank" }
        if (persistRefresh) {
            refreshStore.save(refresh)
        } else {
            refreshStore.clear()
        }
        accessTokenInMemory = access
    }

    /** Clears the in-memory access token, workplace ID, and the persisted refresh token. */
    suspend fun clearSessionTokens() = lock.withLock {
        accessTokenInMemory = null
        workplaceIdInMemory = null
        refreshStore.clear()
    }

    /**
     * Scoped handle exposed only while holding the sole refresh-token [Mutex].
     * Prevents nested locking when the legacy `mobile/` session updates access and refresh
     * tokens atomically inside a single critical section.
     */
    interface LockedTokenSession {
        fun readRefresh(): String?
        fun saveRefresh(refresh: String)
        fun clearRefresh()
        fun setAccessToken(access: String?)
    }

    private val lockedSession = object : LockedTokenSession {
        override fun readRefresh(): String? = refreshStore.read()
        override fun saveRefresh(refresh: String) = refreshStore.save(refresh)
        override fun clearRefresh() = refreshStore.clear()
        override fun setAccessToken(access: String?) {
            accessTokenInMemory = access
        }
    }

    /**
     * Runs [block] while holding the sole refresh-token mutex.
     * Used by the legacy `mobile/` session layer to serialize token rotation without
     * introducing a second lock that could race with `/v1` calls.
     */
    suspend fun <T> withRefreshLock(block: suspend (session: LockedTokenSession) -> T): T =
        lock.withLock { block(lockedSession) }

    /**
     * Performs a single-flight token refresh. If another coroutine already rotated the access
     * token away from [staleAccessToken], returns the newer in-memory access token without
     * calling [refresher] again.
     */
    suspend fun refreshSingleFlight(
        staleAccessToken: String?,
        persistRefresh: Boolean = true,
        clearOnFailure: Boolean = false,
        refresher: suspend (currentRefreshToken: String) -> Pair<String, String>,
    ): String = lock.withLock {
        val currentAccess = accessTokenInMemory
        if (staleAccessToken != null && currentAccess != null && currentAccess != staleAccessToken) {
            return@withLock currentAccess
        }
        val currentRefresh = refreshStore.read()
        if (currentRefresh == null) {
            if (clearOnFailure) {
                accessTokenInMemory = null
                workplaceIdInMemory = null
                refreshStore.clear()
            }
            error("refresh_token_missing")
        }
        val (newAccess, newRefresh) = try {
            refresher(currentRefresh)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (clearOnFailure) {
                accessTokenInMemory = null
                workplaceIdInMemory = null
                refreshStore.clear()
            }
            throw t
        }
        require(newAccess.isNotBlank() && newRefresh.isNotBlank()) { "session_tokens_blank" }
        if (persistRefresh) {
            refreshStore.save(newRefresh)
        } else {
            refreshStore.clear()
        }
        accessTokenInMemory = newAccess
        newAccess
    }
}
