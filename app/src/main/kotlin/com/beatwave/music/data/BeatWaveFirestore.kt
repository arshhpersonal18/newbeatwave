/**
 * BeatWave Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.beatwave.music.data

import com.beatwave.music.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Firestore-backed configuration, announcements, and feedback triage for BeatWave.
 *
 * Schema (auto-created on first run by [ensureInitialized]):
 * - `config/admin` -> `{ password: String, updatedAt: Timestamp }`
 * - `config/announcement` -> `{ enabled: Boolean, title: String, message: String, version: Long, updatedAt: Timestamp }`
 * - `pending_feedbacks/{id}` -> `{ name: String, feedback: String, appVersion: String, createdAt: Timestamp }`
 * - `accepted_feedbacks/{id}` -> `{ name: String, feedback: String, appVersion: String, createdAt: Timestamp, acceptedAt: Timestamp, completed: Boolean, completedAt: Timestamp? }`
 */
object BeatWaveFirestore {
    private const val COLLECTION_CONFIG = "config"
    private const val DOC_ADMIN = "admin"
    private const val DOC_ANNOUNCEMENT = "announcement"
    private const val COLLECTION_PENDING_FEEDBACKS = "pending_feedbacks"
    private const val COLLECTION_ACCEPTED_FEEDBACKS = "accepted_feedbacks"

    private const val DEFAULT_ADMIN_PASSWORD = "Admin67"

    private val db get() = Firebase.firestore

    data class Announcement(
        val enabled: Boolean = false,
        val title: String = "",
        val message: String = "",
        val version: Long = 0L,
        val updatedAt: Timestamp? = null,
    )

    data class PendingFeedback(
        val id: String,
        val name: String,
        val feedback: String,
        val appVersion: String,
        val createdAt: Timestamp?,
    )

    data class AcceptedFeedback(
        val id: String,
        val name: String,
        val feedback: String,
        val appVersion: String,
        val createdAt: Timestamp?,
        val acceptedAt: Timestamp?,
        val completed: Boolean,
        val completedAt: Timestamp?,
    )

    /**
     * Ensures all required Firestore config documents and fields exist.
     * Safe to call repeatedly; never overwrites existing values.
     */
    suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val adminRef = db.collection(COLLECTION_CONFIG).document(DOC_ADMIN)
            val adminSnap = adminRef.get().await()
            if (!adminSnap.exists() || adminSnap.getString("password").isNullOrBlank()) {
                adminRef.set(
                    mapOf(
                        "password" to DEFAULT_ADMIN_PASSWORD,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
            }

            val announcementRef = db.collection(COLLECTION_CONFIG).document(DOC_ANNOUNCEMENT)
            val announcementSnap = announcementRef.get().await()
            if (!announcementSnap.exists()) {
                announcementRef.set(
                    mapOf(
                        "enabled" to false,
                        "title" to "",
                        "message" to "",
                        "version" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
            } else {
                val missing = mutableMapOf<String, Any>()
                if (!announcementSnap.contains("enabled")) missing["enabled"] = false
                if (!announcementSnap.contains("title")) missing["title"] = ""
                if (!announcementSnap.contains("message")) missing["message"] = ""
                if (!announcementSnap.contains("version")) missing["version"] = 0L
                if (missing.isNotEmpty()) {
                    missing["updatedAt"] = FieldValue.serverTimestamp()
                    announcementRef.set(missing, SetOptions.merge()).await()
                }
            }
            Unit
        }.onFailure { err ->
            Timber.w(err, "Firestore initialization failed")
        }
    }

    /**
     * Verifies the supplied password against `config/admin.password` in Firestore.
     * Auto-initializes the document first if it does not exist yet.
     */
    suspend fun verifyAdminPassword(candidate: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized().getOrThrow()
            val adminSnap = db.collection(COLLECTION_CONFIG).document(DOC_ADMIN).get().await()
            val stored = adminSnap.getString("password") ?: return@runCatching false
            candidate.isNotBlank() && candidate == stored
        }
    }

    suspend fun getAnnouncement(): Result<Announcement> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized().getOrThrow()
            val snap = db.collection(COLLECTION_CONFIG).document(DOC_ANNOUNCEMENT).get().await()
            Announcement(
                enabled = snap.getBoolean("enabled") ?: false,
                title = snap.getString("title").orEmpty(),
                message = snap.getString("message").orEmpty(),
                version = snap.getLong("version") ?: 0L,
                updatedAt = snap.getTimestamp("updatedAt"),
            )
        }
    }

    suspend fun saveAnnouncement(
        enabled: Boolean,
        title: String,
        message: String,
    ): Result<Announcement> = withContext(Dispatchers.IO) {
        runCatching {
            val ref = db.collection(COLLECTION_CONFIG).document(DOC_ANNOUNCEMENT)
            val currentVersion = runCatching { ref.get().await().getLong("version") ?: 0L }.getOrDefault(0L)
            val nextVersion = currentVersion + 1L
            val cleanTitle = title.trim()
            val cleanMessage = message.trim()
            ref.set(
                mapOf(
                    "enabled" to enabled,
                    "title" to cleanTitle,
                    "message" to cleanMessage,
                    "version" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            Announcement(
                enabled = enabled,
                title = cleanTitle,
                message = cleanMessage,
                version = nextVersion,
                updatedAt = Timestamp.now(),
            )
        }
    }

    suspend fun submitFeedback(
        name: String,
        feedback: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = db.collection(COLLECTION_PENDING_FEEDBACKS).document()
            doc.set(
                mapOf(
                    "name" to name.trim(),
                    "feedback" to feedback.trim(),
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            doc.id
        }
    }

    suspend fun getPendingFeedbacks(): Result<List<PendingFeedback>> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = db.collection(COLLECTION_PENDING_FEEDBACKS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .await()
            snapshot.documents.map { doc ->
                PendingFeedback(
                    id = doc.id,
                    name = doc.getString("name").orEmpty().ifBlank { "Anonymous" },
                    feedback = doc.getString("feedback").orEmpty(),
                    appVersion = doc.getString("appVersion").orEmpty(),
                    createdAt = doc.getTimestamp("createdAt"),
                )
            }
        }
    }

    suspend fun getAcceptedFeedbacks(): Result<List<AcceptedFeedback>> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = db.collection(COLLECTION_ACCEPTED_FEEDBACKS)
                .orderBy("acceptedAt", Query.Direction.DESCENDING)
                .get()
                .await()
            snapshot.documents.map { doc ->
                AcceptedFeedback(
                    id = doc.id,
                    name = doc.getString("name").orEmpty().ifBlank { "Anonymous" },
                    feedback = doc.getString("feedback").orEmpty(),
                    appVersion = doc.getString("appVersion").orEmpty(),
                    createdAt = doc.getTimestamp("createdAt"),
                    acceptedAt = doc.getTimestamp("acceptedAt"),
                    completed = doc.getBoolean("completed") ?: false,
                    completedAt = doc.getTimestamp("completedAt"),
                )
            }
        }
    }

    suspend fun acceptFeedback(item: PendingFeedback): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val pendingRef = db.collection(COLLECTION_PENDING_FEEDBACKS).document(item.id)
            val acceptedRef = db.collection(COLLECTION_ACCEPTED_FEEDBACKS).document(item.id)
            db.runBatch { batch ->
                batch.set(
                    acceptedRef,
                    mapOf(
                        "name" to item.name,
                        "feedback" to item.feedback,
                        "appVersion" to item.appVersion,
                        "createdAt" to (item.createdAt ?: FieldValue.serverTimestamp()),
                        "acceptedAt" to FieldValue.serverTimestamp(),
                        "completed" to false,
                        "completedAt" to null,
                    ),
                )
                batch.delete(pendingRef)
            }.await()
            Unit
        }
    }

    suspend fun declineFeedback(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            db.collection(COLLECTION_PENDING_FEEDBACKS).document(id).delete().await()
            Unit
        }
    }

    suspend fun setAcceptedFeedbackCompleted(id: String, completed: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            db.collection(COLLECTION_ACCEPTED_FEEDBACKS).document(id).update(
                mapOf(
                    "completed" to completed,
                    "completedAt" to if (completed) FieldValue.serverTimestamp() else null,
                ),
            ).await()
            Unit
        }
    }

    suspend fun deleteAcceptedFeedback(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            db.collection(COLLECTION_ACCEPTED_FEEDBACKS).document(id).delete().await()
            Unit
        }
    }
}
