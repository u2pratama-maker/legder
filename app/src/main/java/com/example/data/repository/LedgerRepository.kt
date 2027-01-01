package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AssetType
import com.example.data.model.CurrencyOption
import com.example.data.model.InvestmentHolding
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.data.model.TransactionType
import com.example.data.model.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun transactionsRef(userId: String) =
        db.collection("users").document(userId).collection("transactions")

    private fun preferencesRef(userId: String) =
        db.collection("users").document(userId).collection("settings").document(PREFS_DOC_ID)

    fun observeTransactions(userId: String): Flow<List<LedgerTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "users/$userId/transactions"
        emitAll(
            transactionsRef(userId)
                .orderBy("dateEpochDay", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LedgerTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSettings(userId: String): Flow<UserSettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "users/$userId/settings/$PREFS_DOC_ID"
        emitAll(
            preferencesRef(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        UserSettings(userId = userId)
                    } else {
                        snapshot.toObject(
                            UserSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: UserSettings(userId = userId)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addTransaction(
        userId: String,
        type: TransactionType,
        amountCents: Long,
        title: String,
        category: LedgerCategory,
        note: String?,
        dateEpochDay: Long,
    ): Result<Unit> {
        var docPath = "users/$userId/transactions"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing write." }
            val trimmedTitle = title.trim()
            val trimmedNote = note?.trim()?.takeIf { it.isNotEmpty() }
            require(amountCents in 1L..MAX_AMOUNT_CENTS) { "Enter a valid positive amount." }
            require(trimmedTitle.length in 1..MAX_TITLE_LEN) { "Title must be 1–$MAX_TITLE_LEN characters." }
            require(category.type == type) { "Selected category does not match transaction type." }
            require(trimmedNote == null || trimmedNote.length <= MAX_NOTE_LEN) {
                "Note cannot exceed $MAX_NOTE_LEN characters."
            }
            require(dateEpochDay in 0L..MAX_EPOCH_DAY) { "Selected date is out of range." }

            val docRef = transactionsRef(uid).document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "type" to type.name,
                "amountCents" to amountCents,
                "title" to trimmedTitle,
                "category" to category.name,
                "note" to trimmedNote,
                "dateEpochDay" to dateEpochDay,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        userId: String,
        transactionId: String,
        type: TransactionType,
        amountCents: Long,
        title: String,
        category: LedgerCategory,
        note: String?,
        dateEpochDay: Long,
    ): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing update." }
            require(transactionId.isNotBlank()) { "Missing transaction ID." }
            val trimmedTitle = title.trim()
            val trimmedNote = note?.trim()?.takeIf { it.isNotEmpty() }
            require(amountCents in 1L..MAX_AMOUNT_CENTS) { "Enter a valid positive amount." }
            require(trimmedTitle.length in 1..MAX_TITLE_LEN) { "Title must be 1–$MAX_TITLE_LEN characters." }
            require(category.type == type) { "Selected category does not match transaction type." }
            require(trimmedNote == null || trimmedNote.length <= MAX_NOTE_LEN) {
                "Note cannot exceed $MAX_NOTE_LEN characters."
            }
            require(dateEpochDay in 0L..MAX_EPOCH_DAY) { "Selected date is out of range." }

            val updates = mutableMapOf<String, Any>(
                "type" to type.name,
                "amountCents" to amountCents,
                "title" to trimmedTitle,
                "category" to category.name,
                "dateEpochDay" to dateEpochDay,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            // Delete optional note field when cleared so rules see key absence instead of null
            updates["note"] = trimmedNote ?: FieldValue.delete()

            transactionsRef(uid).document(transactionId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing delete." }
            require(transactionId.isNotBlank()) { "Missing transaction ID." }
            transactionsRef(uid).document(transactionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(
        userId: String,
        currency: CurrencyOption,
        monthlyBudgetCents: Long,
    ): Result<Unit> {
        val docPath = "users/$userId/settings/$PREFS_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing write." }
            require(monthlyBudgetCents in 0L..MAX_AMOUNT_CENTS) {
                "Budget must be between 0 and a valid upper limit."
            }
            val ref = preferencesRef(uid)
            db.runTransaction { tx ->
                val existing = tx.get(ref)
                if (!existing.exists()) {
                    tx.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "currencyCode" to currency.code,
                            "monthlyBudgetCents" to monthlyBudgetCents,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.update(
                        ref,
                        mapOf(
                            "currencyCode" to currency.code,
                            "monthlyBudgetCents" to monthlyBudgetCents,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun investmentsRef(userId: String) =
        db.collection("users").document(userId).collection("investments")

    fun observeInvestments(userId: String): Flow<List<InvestmentHolding>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "users/$userId/investments"
        emitAll(
            investmentsRef(userId)
                .orderBy("currentValueCents", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        InvestmentHolding::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addInvestment(
        userId: String,
        name: String,
        assetType: AssetType,
        unitsMilli: Long,
        costBasisCents: Long,
        currentValueCents: Long,
        note: String?,
        purchaseEpochDay: Long,
    ): Result<Unit> {
        var docPath = "users/$userId/investments"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing write." }
            val trimmedName = name.trim()
            val trimmedNote = note?.trim()?.takeIf { it.isNotEmpty() }
            require(trimmedName.length in 1..MAX_TITLE_LEN) { "Name must be 1–$MAX_TITLE_LEN characters." }
            require(unitsMilli in 1L..MAX_UNITS_MILLI) { "Units must be greater than zero." }
            require(costBasisCents in 1L..MAX_AMOUNT_CENTS) { "Invested amount must be greater than zero." }
            require(currentValueCents in 0L..MAX_AMOUNT_CENTS) { "Current value cannot be negative." }
            require(trimmedNote == null || trimmedNote.length <= MAX_NOTE_LEN) {
                "Note cannot exceed $MAX_NOTE_LEN characters."
            }
            require(purchaseEpochDay in 0L..MAX_EPOCH_DAY) { "Selected date is out of range." }

            val docRef = investmentsRef(uid).document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to trimmedName,
                "assetType" to assetType.name,
                "unitsMilli" to unitsMilli,
                "costBasisCents" to costBasisCents,
                "currentValueCents" to currentValueCents,
                "note" to trimmedNote,
                "purchaseEpochDay" to purchaseEpochDay,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateInvestment(
        userId: String,
        investmentId: String,
        name: String,
        assetType: AssetType,
        unitsMilli: Long,
        costBasisCents: Long,
        currentValueCents: Long,
        note: String?,
        purchaseEpochDay: Long,
    ): Result<Unit> {
        val docPath = "users/$userId/investments/$investmentId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing update." }
            require(investmentId.isNotBlank()) { "Missing investment ID." }
            val trimmedName = name.trim()
            val trimmedNote = note?.trim()?.takeIf { it.isNotEmpty() }
            require(trimmedName.length in 1..MAX_TITLE_LEN) { "Name must be 1–$MAX_TITLE_LEN characters." }
            require(unitsMilli in 1L..MAX_UNITS_MILLI) { "Units must be greater than zero." }
            require(costBasisCents in 1L..MAX_AMOUNT_CENTS) { "Invested amount must be greater than zero." }
            require(currentValueCents in 0L..MAX_AMOUNT_CENTS) { "Current value cannot be negative." }
            require(trimmedNote == null || trimmedNote.length <= MAX_NOTE_LEN) {
                "Note cannot exceed $MAX_NOTE_LEN characters."
            }
            require(purchaseEpochDay in 0L..MAX_EPOCH_DAY) { "Selected date is out of range." }

            val updates = mutableMapOf<String, Any>(
                "name" to trimmedName,
                "assetType" to assetType.name,
                "unitsMilli" to unitsMilli,
                "costBasisCents" to costBasisCents,
                "currentValueCents" to currentValueCents,
                "purchaseEpochDay" to purchaseEpochDay,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            updates["note"] = trimmedNote ?: FieldValue.delete()

            investmentsRef(uid).document(investmentId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInvestment(userId: String, investmentId: String): Result<Unit> {
        val docPath = "users/$userId/investments/$investmentId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing delete." }
            require(investmentId.isNotBlank()) { "Missing investment ID." }
            investmentsRef(uid).document(investmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val PREFS_DOC_ID = "preferences"
        const val MAX_AMOUNT_CENTS = 99_999_999_999L
        const val MAX_UNITS_MILLI = 999_999_999_999L
        const val MAX_TITLE_LEN = 80
        const val MAX_NOTE_LEN = 240
        const val MAX_EPOCH_DAY = 100_000L
    }
}
