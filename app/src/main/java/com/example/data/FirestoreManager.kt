package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class FirestoreManager(private val context: Context) {

    private val tag = "FirestoreManager"
    private val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().apply {
            runCatching {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(100L * 1024 * 1024)
                            .build()
                    )
                    .build()
            }
        }
    }

    private val _users = MutableStateFlow<List<FirestoreUser>>(emptyList())
    val users: StateFlow<List<FirestoreUser>> = _users.asStateFlow()

    private val _projects = MutableStateFlow<List<FirestoreProject>>(emptyList())
    val projects: StateFlow<List<FirestoreProject>> = _projects.asStateFlow()

    private val _activeProject = MutableStateFlow<FirestoreProject?>(null)
    val activeProject: StateFlow<FirestoreProject?> = _activeProject.asStateFlow()

    private val _remoteFindings = MutableStateFlow<List<FirestoreFindingDocument>>(emptyList())
    val remoteFindings: StateFlow<List<FirestoreFindingDocument>> = _remoteFindings.asStateFlow()

    private val _remoteNotifications = MutableStateFlow<List<FirestoreNotification>>(emptyList())
    val remoteNotifications: StateFlow<List<FirestoreNotification>> = _remoteNotifications.asStateFlow()

    private val _lastSyncTimestamp = MutableStateFlow(0L)
    val lastSyncTimestamp: StateFlow<Long> = _lastSyncTimestamp.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?> (null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _remoteGasConfig = MutableStateFlow<GasRemoteConfig?>(null)
    val remoteGasConfig: StateFlow<GasRemoteConfig?> = _remoteGasConfig.asStateFlow()

    private var usersListener: ListenerRegistration? = null
    private var projectsListener: ListenerRegistration? = null
    private var findingsListener: ListenerRegistration? = null
    private var notificationsListener: ListenerRegistration? = null
    private var configListener: ListenerRegistration? = null

    private val prefs = context.getSharedPreferences("lsr_firestore_prefs", Context.MODE_PRIVATE)

    init {
        // Load cached metadata only; realtime listeners are activated strictly when ENTERPRISE_FIREBASE tier is active.
        loadCachedData()
    }

    fun stopRealtimeListeners() {
        usersListener?.remove()
        usersListener = null
        projectsListener?.remove()
        projectsListener = null
        findingsListener?.remove()
        findingsListener = null
        notificationsListener?.remove()
        notificationsListener = null
        configListener?.remove()
        configListener = null
        _users.value = emptyList()
        _projects.value = emptyList()
        _remoteFindings.value = emptyList()
        _remoteNotifications.value = emptyList()
    }

    private fun loadCachedData() {
        val cachedActiveProjectId = prefs.getString("active_project_id", "") ?: ""
        val cachedActiveProjectName = prefs.getString("active_project_name", "") ?: ""

        // Production state: No hardcoded dummy data!
        _users.value = emptyList()
        _projects.value = emptyList()

        if (cachedActiveProjectId.isNotBlank() && cachedActiveProjectName.isNotBlank()) {
            _activeProject.value = FirestoreProject(
                id = cachedActiveProjectId,
                name = cachedActiveProjectName
            )
        } else {
            _activeProject.value = null
        }
    }

    fun startRealtimeListeners() {
        try {
            // Listen to `users` collection (bounded to 100 docs to control reads at scale)
            usersListener?.remove()
            usersListener = firestore.collection("users")
                .limit(100)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(tag, "Listen failed for users collection: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val parsedUsers = snapshot.documents.mapNotNull { doc ->
                            try {
                                val uid = doc.getString("uid") ?: doc.id
                                val displayName = doc.getString("displayName") ?: (doc.getString("email")?.substringBefore("@") ?: "User")
                                val email = doc.getString("email") ?: ""
                                val company = doc.getString("company") ?: "Unassigned"
                                val position = doc.getString("position") ?: "Not Set"
                                val photoURL = doc.getString("photoURL")
                                    ?.let { EObsRepository.normalizeLh3Url(it) }
                                    ?.takeIf { it.isNotBlank() }
                                val aiEnabled = doc.getBoolean("aiEnabled") ?: false

                                @Suppress("UNCHECKED_CAST")
                                val projectIds = when (val p = doc.get("projectIds")) {
                                    is List<*> -> p.mapNotNull { it?.toString() }
                                    is String -> listOf(p)
                                    else -> emptyList()
                                }

                                FirestoreUser(
                                    uid = uid,
                                    displayName = displayName,
                                    email = email,
                                    company = company,
                                    position = position,
                                    photoURL = photoURL,
                                    aiEnabled = aiEnabled,
                                    projectIds = projectIds
                                )
                            } catch (e: Exception) {
                                Log.e(tag, "Error parsing user doc ${doc.id}", e)
                                null
                            }
                        }
                        _users.value = parsedUsers
                        Log.d(tag, "Firestore Realtime: Loaded ${parsedUsers.size} users")
                    }
                }

            // Listen to `projects` collection (bounded to 50 workspaces)
            projectsListener?.remove()
            projectsListener = firestore.collection("projects")
                .limit(50)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(tag, "Listen failed for projects collection: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val parsedProjects = snapshot.documents.mapNotNull { doc ->
                            try {
                                val id = doc.getString("id") ?: doc.id
                                val name = doc.getString("name") ?: "Project $id"
                                val createdAt = doc.getString("createdAt") ?: ""
                                val ownerUid = doc.getString("ownerUid") ?: ""
                                val isOpen = doc.getBoolean("isOpen") ?: false

                                @Suppress("UNCHECKED_CAST")
                                val memberUids = when (val m = doc.get("memberUids")) {
                                    is List<*> -> m.mapNotNull { it?.toString() }
                                    else -> emptyList()
                                }

                                @Suppress("UNCHECKED_CAST")
                                val customCompanies = when (val c = doc.get("customCompanies")) {
                                    is List<*> -> c.mapNotNull { it?.toString() }
                                    else -> emptyList()
                                }

                                @Suppress("UNCHECKED_CAST")
                                val customLocations = when (val l = doc.get("customLocations")) {
                                    is List<*> -> l.mapNotNull { it?.toString() }
                                    else -> emptyList()
                                }

                                @Suppress("UNCHECKED_CAST")
                                val customObservationCategories = when (val o = doc.get("customObservationCategories")) {
                                    is List<*> -> o.mapNotNull { it?.toString() }
                                    else -> emptyList()
                                }

                                @Suppress("UNCHECKED_CAST")
                                val roles = (doc.get("roles") as? Map<String, Any>) ?: emptyMap()
                                val totalFindings = (doc.getLong("totalFindings") ?: 0L).toInt()
                                val openFindings = (doc.getLong("openFindings") ?: 0L).toInt()
                                val closedFindings = (doc.getLong("closedFindings") ?: 0L).toInt()

                                FirestoreProject(
                                    id = id,
                                    name = name,
                                    createdAt = createdAt,
                                    ownerUid = ownerUid,
                                    isOpen = isOpen,
                                    memberUids = memberUids,
                                    customCompanies = customCompanies,
                                    customLocations = customLocations,
                                    customObservationCategories = customObservationCategories,
                                    roles = roles,
                                    totalFindings = totalFindings,
                                    openFindings = openFindings,
                                    closedFindings = closedFindings
                                )
                            } catch (e: Exception) {
                                Log.e(tag, "Error parsing project doc ${doc.id}", e)
                                null
                            }
                        }
                        _projects.value = parsedProjects
                        Log.d(tag, "Firestore Realtime: Loaded ${parsedProjects.size} projects")

                        // If active project is not set or not in list, pick appropriate
                        val current = _activeProject.value
                        if (current == null || parsedProjects.none { it.id == current.id }) {
                            val cachedId = prefs.getString("active_project_id", "") ?: ""
                            val match = parsedProjects.find { it.id == cachedId } ?: parsedProjects.firstOrNull()
                            if (match != null) {
                                selectActiveProject(match)
                            }
                        } else {
                            // Refresh current project data with new snapshot
                            parsedProjects.find { it.id == current.id }?.let {
                                _activeProject.value = it
                            }
                        }
                    }
                }

            // Listen to global `system/config` for centralized GAS Webhook URL
            configListener?.remove()
            configListener = firestore.collection("system").document("config")
                .addSnapshotListener { doc, error ->
                    if (error != null) {
                        Log.d(tag, "system/config listener note: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (doc != null && doc.exists()) {
                        val url = doc.getString("gasWebhookUrl")?.trim() ?: ""
                        if (url.startsWith("https://", ignoreCase = true)) {
                            _remoteGasConfig.value = GasRemoteConfig(
                                webhookUrl = url,
                                isGasEnabled = doc.getBoolean("isGasEnabled") ?: true,
                                updatedBy = doc.getString("updatedBy") ?: "",
                                updatedAt = doc.getLong("updatedAt") ?: 0L
                            )
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(tag, "Error starting Firestore listeners", e)
        }
    }

    suspend fun publishGasConfigToFirestore(
        webhookUrl: String,
        isGasEnabled: Boolean,
        updatedBy: String
    ): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val payload = mapOf(
                    "gasWebhookUrl" to webhookUrl.trim(),
                    "isGasEnabled" to isGasEnabled,
                    "updatedBy" to updatedBy.ifBlank { "Admin" },
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("system").document("config")
                    .set(payload, SetOptions.merge())
                    .await()
                Result.success(Unit)
            } catch (e: Exception) {
                Log.w(tag, "publishGasConfigToFirestore note: ${e.message}")
                Result.failure(e)
            }
        }
    }

    suspend fun ensureDefaultWorkspace(
        creatorUid: String,
        creatorEmail: String,
        creatorCompany: String
    ): Result<FirestoreProject> {
        return withContext(Dispatchers.IO) {
            try {
                val existing = firestore.collection("projects").get().await()
                if (!existing.isEmpty) {
                    val firstDoc = existing.documents.first()
                    val p = FirestoreProject(
                        id = firstDoc.id,
                        name = firstDoc.getString("name") ?: firstDoc.id,
                        code = firstDoc.getString("code") ?: "LZ-HSE",
                        ownerUid = firstDoc.getString("ownerUid") ?: "",
                        isOpen = firstDoc.getBoolean("isOpen") ?: true
                    )
                    selectActiveProject(p)
                    return@withContext Result.success(p)
                }

                val defaultProject = FirestoreProject(
                    id = "hsse-workspace-default",
                    name = "HSSE Project Workspace",
                    code = "HSSE-01",
                    createdAt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).format(java.util.Date()),
                    ownerUid = creatorUid,
                    isOpen = true,
                    memberUids = if (creatorUid.isNotBlank()) listOf(creatorUid) else emptyList(),
                    customCompanies = listOf(
                        creatorCompany.ifBlank { "HSSE Tech Operations" }
                    ),
                    customLocations = ProjectSetupConfig.DEFAULT_SUGGESTED_LOCATIONS,
                    customObservationCategories = listOf(
                        "Unsafe Action",
                        "Unsafe Condition",
                        "Nearmiss",
                        "Safe Action",
                        "Safe Condition"
                    )
                )

                val projectMap = hashMapOf<String, Any>(
                    "id" to defaultProject.id,
                    "name" to defaultProject.name,
                    "code" to defaultProject.code,
                    "createdAt" to defaultProject.createdAt,
                    "ownerUid" to defaultProject.ownerUid,
                    "isOpen" to defaultProject.isOpen,
                    "memberUids" to defaultProject.memberUids,
                    "customCompanies" to defaultProject.customCompanies,
                    "customLocations" to defaultProject.customLocations,
                    "customObservationCategories" to defaultProject.customObservationCategories
                )

                firestore.collection("projects").document(defaultProject.id).set(projectMap, SetOptions.merge()).await()
                selectActiveProject(defaultProject)
                Log.d(tag, "Initialized default workspace in Firestore: ${defaultProject.name}")
                Result.success(defaultProject)
            } catch (e: Exception) {
                Log.e(tag, "Failed to ensure default workspace: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    suspend fun refreshData(): Result<Unit> {
        return withContext(Dispatchers.IO) {
            _isLoading.value = true
            try {
                // Fetch users
                val usersSnap = firestore.collection("users").get().await()
                if (!usersSnap.isEmpty) {
                    val parsed = usersSnap.documents.mapNotNull { doc ->
                        val uid = doc.getString("uid") ?: doc.id
                        val displayName = doc.getString("displayName") ?: (doc.getString("email")?.substringBefore("@") ?: "User")
                        val email = doc.getString("email") ?: ""
                        val company = doc.getString("company") ?: "Unassigned"
                        val position = doc.getString("position") ?: "Not Set"
                        val photoURL = doc.getString("photoURL")
                        val aiEnabled = doc.getBoolean("aiEnabled") ?: false

                        @Suppress("UNCHECKED_CAST")
                        val projectIds = when (val p = doc.get("projectIds")) {
                            is List<*> -> p.mapNotNull { it?.toString() }
                            is String -> listOf(p)
                            else -> emptyList()
                        }

                        FirestoreUser(
                            uid = uid,
                            displayName = displayName,
                            displayNameLowercase = displayName.lowercase(),
                            email = email,
                            company = company,
                            position = position,
                            photoURL = photoURL,
                            aiEnabled = aiEnabled,
                            projectIds = projectIds,
                            searchKeywords = listOf(displayName.lowercase(), email.lowercase())
                        )
                    }
                    if (parsed.isNotEmpty()) {
                        _users.value = parsed
                    }
                }

                // Fetch projects
                val projSnap = firestore.collection("projects").get().await()
                if (!projSnap.isEmpty) {
                    val parsedProjects = projSnap.documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: doc.id
                        val name = doc.getString("name") ?: "Project $id"
                        val createdAt = doc.getString("createdAt") ?: ""
                        val ownerUid = doc.getString("ownerUid") ?: ""
                        val isOpen = doc.getBoolean("isOpen") ?: false

                        @Suppress("UNCHECKED_CAST")
                        val memberUids = when (val m = doc.get("memberUids")) {
                            is List<*> -> m.mapNotNull { it?.toString() }
                            else -> emptyList()
                        }

                        @Suppress("UNCHECKED_CAST")
                        val customCompanies = when (val c = doc.get("customCompanies")) {
                            is List<*> -> c.mapNotNull { it?.toString() }
                            else -> emptyList()
                        }

                        @Suppress("UNCHECKED_CAST")
                        val customLocations = when (val l = doc.get("customLocations")) {
                            is List<*> -> l.mapNotNull { it?.toString() }
                            else -> emptyList()
                        }

                        @Suppress("UNCHECKED_CAST")
                        val customObservationCategories = when (val o = doc.get("customObservationCategories")) {
                            is List<*> -> o.mapNotNull { it?.toString() }
                            else -> emptyList()
                        }

                        @Suppress("UNCHECKED_CAST")
                        val roles = (doc.get("roles") as? Map<String, Any>) ?: emptyMap()

                        FirestoreProject(
                            id = id,
                            name = name,
                            createdAt = createdAt,
                            ownerUid = ownerUid,
                            isOpen = isOpen,
                            memberUids = memberUids,
                            customCompanies = customCompanies,
                            customLocations = customLocations,
                            customObservationCategories = customObservationCategories,
                            roles = roles
                        )
                    }
                    if (parsedProjects.isNotEmpty()) {
                        _projects.value = parsedProjects
                    }
                }

                _isLoading.value = false
                Result.success(Unit)
            } catch (e: Exception) {
                _isLoading.value = false
                Log.e(tag, "Firestore refresh error: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    fun fetchAllNow() {
        CoroutineScope(Dispatchers.IO).launch {
            refreshData()
        }
    }

    /**
     * Get accessible projects for a specific user based on Firestore structure:
     * - project.isOpen == true OR
     * - project.memberUids contains user.uid OR
     * - project.ownerUid == user.uid OR
     * - user.projectIds contains project.id
     */
    fun getAccessibleProjectsForUser(userUid: String, userEmail: String): List<FirestoreProject> {
        val allProjects = _projects.value
        val allUsers = _users.value
        val userObj = allUsers.find { it.uid == userUid || (userEmail.isNotBlank() && it.email.equals(userEmail, ignoreCase = true)) }

        val userProjectIds = userObj?.projectIds ?: emptyList()

        val matching = allProjects.filter { proj ->
            proj.hasUserAccess(userUid, userProjectIds)
        }

        // If no restricted projects matched, return all available projects or open ones
        return if (matching.isNotEmpty()) matching else allProjects
    }

    /**
     * Set active project, save preference, and scope findings listener to active workspace only.
     */
    fun selectActiveProject(project: FirestoreProject) {
        val changed = _activeProject.value?.id != project.id
        _activeProject.value = project
        prefs.edit()
            .putString("active_project_id", project.id)
            .putString("active_project_name", project.name)
            .apply()
        if (changed || findingsListener == null) {
            startScopedFindingsListener(project.id)
        }
    }

    /**
     * Workspace-scoped realtime listener for findings in the active project (bounded to 100 latest updates).
     */
    fun startScopedFindingsListener(projectId: String) {
        if (projectId.isBlank()) return
        try {
            findingsListener?.remove()
            findingsListener = firestore.collection("projects")
                .document(projectId)
                .collection("findings")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(100)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(tag, "Scoped findings listen note for $projectId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val docs = snapshot.documents.mapNotNull { parseFindingDoc(it, projectId) }
                        _remoteFindings.value = docs
                        val now = System.currentTimeMillis()
                        _lastSyncTimestamp.value = now
                        prefs.edit().putLong("last_findings_sync_$projectId", now).apply()
                    }
                }
        } catch (e: Exception) {
            Log.w(tag, "Failed starting scoped findings listener: ${e.message}")
        }
    }

    /**
     * Incremental delta sync for the active project (fetches only docs updated since lastSync).
     */
    suspend fun syncDeltaForActiveProject(): Result<Int> = withContext(Dispatchers.IO) {
        val projId = _activeProject.value?.id ?: return@withContext Result.success(0)
        try {
            val lastSync = prefs.getLong("last_findings_sync_$projId", 0L)
            val baseRef = firestore.collection("projects").document(projId).collection("findings")
            val snap = if (lastSync > 0L) {
                baseRef.whereGreaterThan("updatedAt", lastSync).limit(100).get().await()
            } else {
                baseRef.orderBy("updatedAt", Query.Direction.DESCENDING).limit(100).get().await()
            }
            val deltaDocs = snap.documents.mapNotNull { parseFindingDoc(it, projId) }
            if (deltaDocs.isNotEmpty()) {
                val merged = (_remoteFindings.value.associateBy { it.id } + deltaDocs.associateBy { it.id })
                    .values
                    .sortedByDescending { it.updatedAt }
                _remoteFindings.value = merged
            }
            val now = System.currentTimeMillis()
            _lastSyncTimestamp.value = now
            prefs.edit().putLong("last_findings_sync_$projId", now).apply()
            Result.success(deltaDocs.size)
        } catch (e: Exception) {
            Log.w(tag, "Delta sync warning: ${e.message}")
            Result.failure(e)
        }
    }

    data class FirestoreFindingPageResult(
        val items: List<FirestoreFindingDocument>,
        val lastVisibleSnapshot: DocumentSnapshot?,
        val hasMore: Boolean
    )

    /**
     * Cursor-based remote pagination using startAfter(lastVisibleSnapshot) + __name__ tie-breaker.
     */
    suspend fun fetchFindingsPageByCursor(
        projectId: String,
        statusFilter: String = "ALL",
        pageSize: Int = 25,
        lastVisibleSnapshot: DocumentSnapshot? = null
    ): Result<FirestoreFindingPageResult> = withContext(Dispatchers.IO) {
        if (projectId.isBlank()) {
            return@withContext Result.success(FirestoreFindingPageResult(emptyList(), null, false))
        }
        try {
            var query: Query = firestore.collection("projects")
                .document(projectId)
                .collection("findings")

            when (statusFilter.uppercase()) {
                "OPEN", "CLOSED", "REOPENED" -> query = query.whereEqualTo("status", statusFilter.uppercase())
                "IN_REVIEW" -> query = query.whereEqualTo("status", "IN_REVIEW")
            }

            query = query
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING)
                .limit(pageSize.toLong())

            if (lastVisibleSnapshot != null) {
                query = query.startAfter(lastVisibleSnapshot)
            }

            val snap = query.get().await()
            val docs = snap.documents.mapNotNull { parseFindingDoc(it, projectId) }
            Result.success(
                FirestoreFindingPageResult(
                    items = docs,
                    lastVisibleSnapshot = snap.documents.lastOrNull(),
                    hasMore = snap.size() >= pageSize
                )
            )
        } catch (e: Exception) {
            Log.w(tag, "Cursor page fetch note for $projectId: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Delta sync returning changed Firestore findings since [sinceUpdatedAt] for L2 Room merge.
     */
    suspend fun fetchFindingsDeltaSince(
        projectId: String,
        sinceUpdatedAt: Long,
        batchLimit: Int = 100
    ): Result<List<FirestoreFindingDocument>> = withContext(Dispatchers.IO) {
        if (projectId.isBlank()) return@withContext Result.success(emptyList())
        try {
            val baseRef = firestore.collection("projects").document(projectId).collection("findings")
            val snap = if (sinceUpdatedAt > 0L) {
                baseRef.whereGreaterThan("updatedAt", sinceUpdatedAt)
                    .orderBy("updatedAt", Query.Direction.ASCENDING)
                    .limit(batchLimit.toLong())
                    .get()
                    .await()
            } else {
                baseRef.orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(batchLimit.toLong())
                    .get()
                    .await()
            }
            val docs = snap.documents.mapNotNull { parseFindingDoc(it, projectId) }
            Result.success(docs)
        } catch (e: Exception) {
            Log.w(tag, "Delta findings fetch note: ${e.message}")
            Result.failure(e)
        }
    }

    private fun parseFindingDoc(doc: DocumentSnapshot, projectId: String): FirestoreFindingDocument? {
        return try {
            @Suppress("UNCHECKED_CAST")
            val evidencePhotos = (doc.get("evidencePhotos") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            @Suppress("UNCHECKED_CAST")
            val proofPhotos = (doc.get("proofPhotos") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            FirestoreFindingDocument(
                id = doc.getString("id") ?: doc.id,
                projectId = doc.getString("projectId") ?: projectId,
                ruleId = doc.getString("ruleId") ?: "",
                checklistCategory = doc.getString("checklistCategory") ?: "",
                questionText = doc.getString("questionText") ?: "",
                description = doc.getString("description") ?: "",
                location = doc.getString("location") ?: "",
                severity = doc.getString("severity") ?: "HIGH",
                status = doc.getString("status") ?: "OPEN",
                creatorUid = doc.getString("creatorUid") ?: "",
                creatorName = doc.getString("creatorName") ?: "",
                creatorEmail = doc.getString("creatorEmail") ?: "",
                creatorRole = doc.getString("creatorRole") ?: "",
                creatorCompany = doc.getString("creatorCompany") ?: "",
                picUid = doc.getString("picUid") ?: "",
                picName = doc.getString("picName") ?: "",
                picEmail = doc.getString("picEmail") ?: "",
                picRole = doc.getString("picRole") ?: "",
                picCompany = doc.getString("picCompany") ?: "",
                evidencePhotos = evidencePhotos,
                proofPhotos = proofPhotos,
                actionTaken = doc.getString("actionTaken") ?: "",
                actionEvidenceNotes = doc.getString("actionEvidenceNotes") ?: "",
                picRating = (doc.getLong("picRating") ?: 0L).toInt(),
                verificationRemarks = doc.getString("verificationRemarks") ?: "",
                reopenReason = doc.getString("reopenReason") ?: "",
                createdAt = doc.getLong("createdAt") ?: 0L,
                updatedAt = doc.getLong("updatedAt") ?: (doc.getLong("createdAt") ?: 0L)
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Sync or create user profile in Firestore collection "users"
     */
    suspend fun syncUserToFirestore(
        uid: String,
        displayName: String,
        email: String,
        company: String,
        position: String,
        assignedProjectId: String? = null,
        photoURL: String? = null
    ): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val existingDoc = firestore.collection("users").document(uid).get().await()
                val currentProjectIds = if (existingDoc.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    (existingDoc.get("projectIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                } else emptyList()

                val updatedProjectIds = if (assignedProjectId != null && !currentProjectIds.contains(assignedProjectId)) {
                    currentProjectIds + assignedProjectId
                } else currentProjectIds

                val normalizedPhoto = photoURL?.let { EObsRepository.normalizeLh3Url(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?: existingDoc.getString("photoURL")?.let { EObsRepository.normalizeLh3Url(it) }?.takeIf { it.isNotBlank() }

                val userMap = hashMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "company" to company,
                    "position" to position,
                    "aiEnabled" to (existingDoc.getBoolean("aiEnabled") ?: false),
                    "projectIds" to updatedProjectIds
                )
                if (!normalizedPhoto.isNullOrBlank()) {
                    userMap["photoURL"] = normalizedPhoto
                }

                firestore.collection("users").document(uid).set(userMap, SetOptions.merge()).await()
                Log.d(tag, "Successfully synced user $uid to Firestore")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(tag, "Failed to sync user to Firestore: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * Deletes or anonymizes the user's personal profile document in Firestore `users/{uid}`
     * for Play Store Account Deletion compliance without deleting append-only safety logs.
     */
    suspend fun deleteOrScrubUserDocument(uid: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (uid.isBlank() || uid.startsWith("demo_") || uid.startsWith("gas_")) {
            return@withContext Result.success(Unit)
        }
        try {
            firestore.collection("users").document(uid).delete().await()
            Log.d(tag, "Deleted Firestore user profile $uid")
            Result.success(Unit)
        } catch (deleteErr: Exception) {
            Log.w(tag, "Direct Firestore user delete fallback to PII scrub: ${deleteErr.message}")
            try {
                val scrubbed = hashMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to "Deleted Account",
                    "displayNameLowercase" to "deleted account",
                    "email" to "deleted_${uid.take(8)}@deleted.local",
                    "company" to "",
                    "position" to "",
                    "photoURL" to "",
                    "fcmToken" to "",
                    "projectIds" to emptyList<String>(),
                    "searchKeywords" to emptyList<String>(),
                    "updatedAt" to System.currentTimeMillis()
                )
                firestore.collection("users").document(uid).set(scrubbed, SetOptions.merge()).await()
                Result.success(Unit)
            } catch (scrubErr: Exception) {
                Log.w(tag, "Firestore user scrub failed: ${scrubErr.message}")
                Result.failure(scrubErr)
            }
        }
    }

    /**
     * Get only users belonging to the specified Project Circle.
     * Enforces Circle / Tenant isolation.
     */
    fun getUsersInProjectCircle(projectId: String): List<FirestoreUser> {
        val proj = _projects.value.find { it.id == projectId } ?: _activeProject.value
        val allUsers = _users.value
        if (proj == null) return allUsers

        return allUsers.filter { u ->
            proj.isOpen ||
            proj.memberUids.contains(u.uid) ||
            proj.ownerUid == u.uid ||
            u.projectIds.contains(proj.id)
        }
    }

    /**
     * Search users by name within active project circle.
     * Cost-effective prefix matching with local & remote fallback.
     */
    suspend fun searchUsersInCircle(
        projectId: String,
        keyword: String,
        maxResults: Int = 10
    ): List<FirestoreUser> {
        val clean = keyword.trim().lowercase()
        if (clean.isBlank()) return getUsersInProjectCircle(projectId).take(maxResults)

        return withContext(Dispatchers.IO) {
            try {
                val circleUsers = getUsersInProjectCircle(projectId)
                val filtered = circleUsers.filter { u ->
                    u.displayName.lowercase().contains(clean) ||
                    u.email.lowercase().contains(clean) ||
                    u.position.lowercase().contains(clean) ||
                    u.company.lowercase().contains(clean)
                }.take(maxResults)

                if (filtered.isNotEmpty()) return@withContext filtered

                // Firestore prefix search query: whereGreaterThanOrEqualTo + whereLessThanOrEqualTo
                val snap = firestore.collection("users")
                    .whereGreaterThanOrEqualTo("displayNameLowercase", clean)
                    .whereLessThanOrEqualTo("displayNameLowercase", clean + "\uf8ff")
                    .limit(maxResults.toLong())
                    .get()
                    .await()

                if (!snap.isEmpty) {
                    snap.documents.mapNotNull { doc ->
                        val uid = doc.getString("uid") ?: doc.id
                        val displayName = doc.getString("displayName") ?: ""
                        val email = doc.getString("email") ?: ""
                        val company = doc.getString("company") ?: "Unassigned"
                        val position = doc.getString("position") ?: "Not Set"
                        val photoURL = doc.getString("photoURL")
                            ?.let { EObsRepository.normalizeLh3Url(it) }
                            ?.takeIf { it.isNotBlank() }
                        @Suppress("UNCHECKED_CAST")
                        val pIds = (doc.get("projectIds") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                        FirestoreUser(uid, displayName, clean, email, company, position, photoURL, false, pIds)
                    }
                } else {
                    filtered
                }
            } catch (e: Exception) {
                Log.w(tag, "Search user error: ${e.message}")
                getUsersInProjectCircle(projectId).filter {
                    it.displayName.contains(clean, ignoreCase = true) || it.email.contains(clean, ignoreCase = true)
                }.take(maxResults)
            }
        }
    }

    /**
     * Map Firestore circle users to TeamRosterMember for PIC assignments
     */
    fun getTeamRosterForCircle(projectId: String): List<TeamRosterMember> {
        val circleUsers = getUsersInProjectCircle(projectId)
        if (circleUsers.isNotEmpty()) {
            return circleUsers.map { u ->
                TeamRosterMember(
                    name = u.displayName.ifBlank { u.email.substringBefore("@") },
                    email = u.email,
                    role = u.getEffectiveRole(),
                    department = u.getEffectiveCompany()
                )
            }
        }
        return getTeamRosterFromUsers()
    }

    /**
     * Save Denormalized Finding to Firestore (/projects/{projectId}/findings/{findingId})
     * Eliminates N+1 Reads across all clients.
     */
    suspend fun saveFindingToFirestore(finding: FirestoreFindingDocument): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val projId = finding.projectId.ifBlank { _activeProject.value?.id ?: "default_proj" }
                val docId = finding.id.ifBlank { firestore.collection("projects").document(projId).collection("findings").document().id }
                val finalDoc = finding.copy(id = docId, projectId = projId, updatedAt = System.currentTimeMillis())

                firestore.collection("projects")
                    .document(projId)
                    .collection("findings")
                    .document(docId)
                    .set(finalDoc, SetOptions.merge())
                    .await()

                Log.d(tag, "Denormalized finding $docId saved in Firestore project $projId")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(tag, "Failed to save finding to Firestore: ${e.message}", e)
                Result.failure(e)
            }
        }
    }

    /**
     * Record Immutable Audit Trail in Firestore Subcollection
     * (/projects/{projectId}/findings/{findingId}/action_logs/{logId})
     */
    suspend fun recordAuditActionLog(log: FirestoreActionLog): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val projId = log.projectId.ifBlank { _activeProject.value?.id ?: "default_proj" }
                val findingId = log.findingId.ifBlank { "finding_${System.currentTimeMillis()}" }
                val logId = log.id.ifBlank { "log_${System.currentTimeMillis()}" }

                firestore.collection("projects")
                    .document(projId)
                    .collection("findings")
                    .document(findingId)
                    .collection("action_logs")
                    .document(logId)
                    .set(log.copy(id = logId, projectId = projId, findingId = findingId), SetOptions.merge())
                    .await()

                Log.d(tag, "Audit action log recorded in Firestore for finding $findingId")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.w(tag, "Audit log write warning: ${e.message}")
                Result.failure(e)
            }
        }
    }

    /**
     * Map Firestore users to TeamRosterMember for PIC assignments
     */
    fun getTeamRosterFromUsers(): List<TeamRosterMember> {
        val currentUsers = _users.value
        if (currentUsers.isEmpty()) return emptyList()

        return currentUsers.map { u ->
            TeamRosterMember(
                name = u.displayName.ifBlank { u.email.substringBefore("@") },
                email = u.email,
                role = u.getEffectiveRole(),
                department = u.getEffectiveCompany()
            )
        }
    }

    fun syncFcmToken(uid: String) {
        if (uid.isBlank()) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    firestore.collection("users")
                        .document(uid)
                        .set(
                            mapOf("fcmToken" to token, "updatedAt" to System.currentTimeMillis()),
                            SetOptions.merge()
                        )
                        .addOnFailureListener { e ->
                            Log.w(tag, "FCM token save note: ${e.message}")
                        }
                }
            }
        }
    }

    /**
     * Scoped realtime listener for cross-user notifications, reminders, and finding messages.
     * Uses single-field index on `timestamp` (works out-of-the-box) and filters client-side for recipient.
     */
    fun startScopedNotificationsListener(
        projectId: String,
        userUid: String,
        userEmail: String
    ) {
        if (projectId.isBlank()) return
        try {
            notificationsListener?.remove()
            notificationsListener = firestore.collection("projects")
                .document(projectId)
                .collection("notifications")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(60)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(tag, "Notifications listen note for $projectId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val parsed = snapshot.documents.mapNotNull { doc ->
                            runCatching {
                                FirestoreNotification(
                                    id = doc.getString("id") ?: doc.id,
                                    projectId = doc.getString("projectId") ?: projectId,
                                    projectName = doc.getString("projectName") ?: "",
                                    findingId = doc.getString("findingId") ?: "",
                                    recipientUid = doc.getString("recipientUid") ?: "",
                                    recipientEmail = doc.getString("recipientEmail") ?: "",
                                    senderUid = doc.getString("senderUid") ?: "",
                                    senderName = doc.getString("senderName") ?: "",
                                    senderEmail = doc.getString("senderEmail") ?: "",
                                    title = doc.getString("title") ?: "",
                                    message = doc.getString("message") ?: "",
                                    type = doc.getString("type") ?: "ASSIGNMENT",
                                    isCritical = doc.getBoolean("isCritical") ?: false,
                                    isBroadcast = doc.getBoolean("isBroadcast") ?: false,
                                    isRead = doc.getBoolean("isRead") ?: false,
                                    timestamp = doc.getLong("timestamp") ?: 0L
                                )
                            }.getOrNull()
                        }.filter { n ->
                            val matchesUid = userUid.isNotBlank() && n.recipientUid == userUid
                            val matchesEmail = userEmail.isNotBlank() && n.recipientEmail.equals(userEmail, ignoreCase = true)
                            val isPublicOrCritical = n.isBroadcast || (n.recipientUid.isBlank() && n.recipientEmail.isBlank())
                            matchesUid || matchesEmail || isPublicOrCritical
                        }
                        _remoteNotifications.value = parsed
                    }
                }
        } catch (e: Exception) {
            Log.w(tag, "Failed starting notifications listener: ${e.message}")
        }
    }

    suspend fun pushCrossUserNotification(notification: FirestoreNotification): Result<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                val projId = notification.projectId.ifBlank { _activeProject.value?.id ?: "default_proj" }
                val notifId = notification.id.ifBlank { "notif_${System.currentTimeMillis()}_${(100..999).random()}" }
                val finalDoc = notification.copy(
                    id = notifId,
                    projectId = projId,
                    projectName = notification.projectName.ifBlank { _activeProject.value?.name ?: "" }
                )
                firestore.collection("projects")
                    .document(projId)
                    .collection("notifications")
                    .document(notifId)
                    .set(finalDoc, SetOptions.merge())
                    .await()
                Result.success(Unit)
            } catch (e: Exception) {
                Log.w(tag, "Cross-user notification push note: ${e.message}")
                Result.failure(e)
            }
        }
    }

    fun observeFindingActionLogs(projectId: String, findingDocId: String): Flow<List<FirestoreActionLog>> = callbackFlow {
        val projId = projectId.ifBlank { _activeProject.value?.id ?: "default_proj" }
        if (findingDocId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = firestore.collection("projects")
            .document(projId)
            .collection("findings")
            .document(findingDocId)
            .collection("action_logs")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val logs = snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            FirestoreActionLog(
                                id = doc.getString("id") ?: doc.id,
                                findingId = doc.getString("findingId") ?: findingDocId,
                                projectId = doc.getString("projectId") ?: projId,
                                timestamp = doc.getLong("timestamp") ?: 0L,
                                actorUid = doc.getString("actorUid") ?: "",
                                actorName = doc.getString("actorName") ?: "",
                                actorRole = doc.getString("actorRole") ?: "",
                                actionType = doc.getString("actionType") ?: "COMMENT",
                                oldStatus = doc.getString("oldStatus") ?: "",
                                newStatus = doc.getString("newStatus") ?: "",
                                remarks = doc.getString("remarks") ?: "",
                                rating = (doc.getLong("rating") ?: 0L).toInt()
                            )
                        }.getOrNull()
                    }
                    trySend(logs)
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun appendAuditLedgerToFirestore(
        projectId: String,
        event: AuditLedgerEvent
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val projId = projectId.ifBlank { _activeProject.value?.id ?: "default_proj" }
            val docId = "seq_${event.sequenceIndex}_${event.recordHash.take(12)}"
            val now = System.currentTimeMillis()
            val doc = hashMapOf<String, Any>(
                "sequenceIndex" to event.sequenceIndex,
                "recordId" to event.recordId,
                "module" to event.module,
                "eventType" to event.eventType,
                "lsrRuleId" to event.lsrRuleId,
                "category" to event.category,
                "status" to event.status,
                "actorId" to event.actorId,
                "capturedAt" to event.capturedAt,
                "gpsTime" to event.gpsTime,
                "serverReceivedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "serverReceivedAtEpoch" to now,
                "latitude" to event.latitude,
                "longitude" to event.longitude,
                "accuracyMeters" to event.accuracyMeters,
                "photoSha256" to event.photoSha256,
                "prevHash" to event.prevHash,
                "recordHash" to event.recordHash,
                "entryFlag" to event.entryFlag,
                "incidentDate" to event.incidentDate,
                "lateEntryReason" to event.lateEntryReason,
                "hmacSignature" to event.hmacSignature
            )
            firestore.collection("projects")
                .document(projId)
                .collection("audit_ledger")
                .document(docId)
                .set(doc, SetOptions.merge())
                .await()
            Result.success(now)
        } catch (e: Exception) {
            Log.w(tag, "Audit ledger Firestore append note: ${e.message}")
            Result.failure(e)
        }
    }

    fun cleanup() {
        usersListener?.remove()
        projectsListener?.remove()
        findingsListener?.remove()
        notificationsListener?.remove()
    }
}
