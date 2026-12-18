package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.SessionStore
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.Currencies
import com.vbm.money.tracker.core.network.ChangeCurrencyRequest
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.apiCall
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the phone's currency and the account's in step around sign-in. */
interface AccountCurrency {
    /** After sign-in: show amounts in the account's own currency. */
    suspend fun adoptAccountCurrency()

    /** After moving guest data to an account: the account takes the phone's currency. */
    suspend fun pushPhoneCurrency(code: String)

    /** Used when nothing needs to happen, such as in tests. */
    object None : AccountCurrency {
        override suspend fun adoptAccountCurrency() = Unit
        override suspend fun pushPhoneCurrency(code: String) = Unit
    }
}

/**
 * The currency every amount is shown in. Changing it relabels all amounts (₹500 becomes $500);
 * nothing is converted. A signed-in account changes on the server too, so other phones follow.
 */
@Singleton
class CurrencyRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val api: MoneyApi,
    private val sessions: SessionStore,
    private val prefs: UserPreferencesRepository,
    private val sync: dagger.Lazy<SyncEngine>,
) : AccountCurrency {
    val current: Flow<String> = prefs.currency

    /** Throws [ApiError] when a signed-in account can't reach the server; then nothing changes. */
    suspend fun change(code: String) {
        require(Currencies.all.any { it.code == code }) { "Unsupported currency $code" }
        val signedIn = sessions.current() != null
        if (signedIn) {
            // Send waiting changes first, so the server relabels them too.
            sync.get().sync()
            apiCall { api.changeCurrency(ChangeCurrencyRequest(code)) }
        }
        relabel(code)
        if (signedIn) runCatching { sync.get().sync() }
    }

    override suspend fun adoptAccountCurrency() {
        val code = runCatching { api.me().baseCurrency }.getOrNull() ?: return
        if (Currencies.all.any { it.code == code }) relabel(code)
    }

    override suspend fun pushPhoneCurrency(code: String) {
        val server = runCatching { api.me().baseCurrency }.getOrNull() ?: return
        if (server != code) runCatching { api.changeCurrency(ChangeCurrencyRequest(code)) }
    }

    private suspend fun relabel(code: String) {
        // The setting first, so lists that redraw when the rows change already use the new symbol.
        Currencies.current = code
        prefs.setCurrency(code)
        val dao = db.syncDao()
        db.withTransaction {
            dao.relabelAccounts(code)
            dao.relabelTransactions(code)
            dao.relabelDebts(code)
            dao.relabelBudgets(code)
        }
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
internal abstract class CurrencyBindings {
    @dagger.Binds abstract fun accountCurrency(impl: CurrencyRepository): AccountCurrency
}
