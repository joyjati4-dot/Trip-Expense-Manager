package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.math.min

sealed interface SyncState {
    object Idle : SyncState
    object Syncing : SyncState
    data class SyncSuccess(val itemsCount: Int) : SyncState
    data class SyncError(val error: String) : SyncState
}

data class DebtTransfer(
    val from: String,
    val to: String,
    val amount: Double
)

class NomadSyncViewModel(
    application: Application,
    private val repository: TripRepository
) : AndroidViewModel(application) {

    // Selection
    private val _selectedTripId = MutableStateFlow<Long>(1L)
    val selectedTripId: StateFlow<Long> = _selectedTripId.asStateFlow()

    // Offline & Sync configuration
    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    // AI suggestions fetch progress
    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _aiSuggestions = MutableStateFlow<List<ItinerarySuggestion>>(emptyList())
    val aiSuggestions: StateFlow<List<ItinerarySuggestion>> = _aiSuggestions.asStateFlow()

    // Notifications queue for display
    private val _notifications = MutableStateFlow<List<String>>(emptyList())
    val notifications: StateFlow<List<String>> = _notifications.asStateFlow()

    init {
        viewModelScope.launch {
            // Seed base trip if DB is empty
            repository.checkForSeedData()
        }
    }

    // Dynamic database streams
    val trips: StateFlow<List<Trip>> = repository.allTrips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentTrip: StateFlow<Trip?> = _selectedTripId
        .flatMapLatest { id -> repository.getTripById(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val itineraryItems: StateFlow<List<ItineraryItem>> = _selectedTripId
        .flatMapLatest { id -> repository.getItinerary(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseItem>> = _selectedTripId
        .flatMapLatest { id -> repository.getExpenses(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val members: StateFlow<List<Member>> = _selectedTripId
        .flatMapLatest { id -> repository.getMembers(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncLogs: StateFlow<List<SyncLog>> = _selectedTripId
        .flatMapLatest { id -> repository.getSyncLogs(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Calculated balances & settlements
    val balances: StateFlow<Map<String, Double>> = combine(members, expenses) { membersList, expensesList ->
        calculateBalances(membersList.map { it.name }, expensesList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val settlements: StateFlow<List<DebtTransfer>> = balances.map { balMap ->
        calculateSettlements(balMap)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectTrip(id: Long) {
        _selectedTripId.value = id
    }

    fun addNotification(msg: String) {
        _notifications.value = _notifications.value + msg
        // Automatic dismiss after 4s
        viewModelScope.launch {
            delay(4000)
            _notifications.value = _notifications.value.filter { it != msg }
        }
    }

    fun dismissNotification(msg: String) {
        _notifications.value = _notifications.value.filter { it != msg }
    }

    // Toggle offline mode and trigger sync!
    fun setOfflineMode(offline: Boolean) {
        _isOffline.value = offline
        val tripId = _selectedTripId.value
        if (offline) {
            addNotification("NomadSync is now in offline mode. Changes will be saved locally.")
            viewModelScope.launch {
                repository.addSyncLog(
                    SyncLog(
                        tripId = tripId,
                        actionType = "SYNC",
                        description = "Disconnected from cloud. Switch on offline buffer queue.",
                        isLocalPending = true
                    )
                )
            }
        } else {
            addNotification("NomadSync is back online! Starting secure database sync...")
            triggerSynchronize()
        }
    }

    // Synchronize pending local tasks
    fun triggerSynchronize() {
        val tripId = _selectedTripId.value
        viewModelScope.launch {
            _syncState.value = SyncState.Syncing
            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "SYNC",
                    description = "Sync process initiated. scanning Room DB pending queue...",
                    isLocalPending = false
                )
            )
            delay(2000) // Aesthetic visual lag for satisfaction of sync

            // Query unsynced items
            val currentItinerary = itineraryItems.value
            val currentExpenses = expenses.value

            var syncCount = 0

            currentItinerary.forEach { item ->
                if (!item.isSynced) {
                    repository.updateItineraryItem(item.copy(isSynced = true))
                    syncCount++
                }
            }

            currentExpenses.forEach { exp ->
                if (!exp.isSynced) {
                    repository.updateExpense(exp.copy(isSynced = true))
                    syncCount++
                }
            }

            // Sync with mock server log
            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "SYNC",
                    description = "Secure synchronization Complete. Transmitted $syncCount records, downloaded 0 new conflicts.",
                    isLocalPending = false
                )
            )

            _syncState.value = SyncState.SyncSuccess(syncCount)
            addNotification("Database Sync complete! Transmitted $syncCount local edits.")
            delay(3000)
            _syncState.value = SyncState.Idle
        }
    }

    // Creating collaborative elements
    fun createNewTrip(title: String, destination: String, startDate: String, endDate: String, description: String) {
        viewModelScope.launch {
            val tripId = repository.createTrip(
                Trip(
                    title = title,
                    destination = destination,
                    startDate = startDate,
                    endDate = endDate,
                    description = description,
                    isSynced = !_isOffline.value,
                    membersCount = 3
                )
            )
            _selectedTripId.value = tripId

            // Add default traveler team
            repository.addMember(Member(tripId = tripId, name = "Me", email = "joyjati4@gmail.com", avatarColorHex = "#FF10B981"))
            repository.addMember(Member(tripId = tripId, name = "Sophia", email = "sophia@sync.com", avatarColorHex = "#FFEC4899"))
            repository.addMember(Member(tripId = tripId, name = "Liam", email = "liam@sync.com", avatarColorHex = "#FF3B82F6"))

            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "CREATE",
                    description = "Trip '$title' created successfully.",
                    isLocalPending = _isOffline.value
                )
            )

            addNotification("Trip '$title' established!")
        }
    }

    fun addItinerary(title: String, timeText: String, location: String, category: String, notes: String, creator: String = "Me") {
        val tripId = _selectedTripId.value
        val online = !_isOffline.value
        viewModelScope.launch {
            val itemId = repository.addItineraryItem(
                ItineraryItem(
                    tripId = tripId,
                    title = title,
                    timeText = timeText,
                    locationName = location,
                    category = category,
                    notes = notes,
                    createdBy = creator,
                    voteCount = if (creator == "Me") 1 else 0,
                    isSynced = online
                )
            )

            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "CREATE",
                    description = "Itinerary item added: '$title' (${category}) by $creator.",
                    isLocalPending = !online
                )
            )

            addNotification("Added activity: $title")

            if (online) {
                // If online, simulate collaborative reaction after 3 seconds
                simulateCollaboratorAction(title)
            }
        }
    }

    fun upvoteItineraryItem(item: ItineraryItem) {
        viewModelScope.launch {
            repository.updateItineraryItem(item.copy(voteCount = item.voteCount + 1))
            val logDesc = "Sophia liked/upvoted '${item.title}' activity."
            repository.addSyncLog(
                SyncLog(tripId = item.tripId, actionType = "UPDATE", description = logDesc, isLocalPending = _isOffline.value)
            )
            addNotification("Voted for ${item.title}")
        }
    }

    fun removeItineraryItem(id: Long, title: String) {
        val tripId = _selectedTripId.value
        viewModelScope.launch {
            repository.deleteItineraryItem(id)
            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "UPDATE",
                    description = "Removed activity: '$title'",
                    isLocalPending = _isOffline.value
                )
            )
            addNotification("Removed activity: $title")
        }
    }

    fun addExpenseItem(title: String, amount: Double, paidBy: String, sharedWith: String, category: String) {
        val tripId = _selectedTripId.value
        val online = !_isOffline.value
        viewModelScope.launch {
            repository.addExpense(
                ExpenseItem(
                    tripId = tripId,
                    title = title,
                    amount = amount,
                    paidBy = paidBy,
                    sharedWith = sharedWith,
                    category = category,
                    isSynced = online
                )
            )

            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "EXPENSE",
                    description = "New expense logged: $$amount for '$title' paid by $paidBy split among $sharedWith.",
                    isLocalPending = !online
                )
            )

            addNotification("Logged expense: $$amount for $title")
            
            if (online) {
                // Simulate collaborative acknowledgment
                delay(3000)
                val peer = if (paidBy == "Sophia") "Liam" else "Sophia"
                addNotification("$peer confirmed split allocation for $title.")
            }
        }
    }

    fun removeExpenseItem(id: Long, title: String) {
        val tripId = _selectedTripId.value
        viewModelScope.launch {
            repository.deleteExpense(id)
            repository.addSyncLog(
                SyncLog(
                    tripId = tripId,
                    actionType = "EXPENSE",
                    description = "Deleted expense: '$title'",
                    isLocalPending = _isOffline.value
                )
            )
            addNotification("Removed expense: $title")
        }
    }

    // Clear sync history
    fun clearSyncHistory() {
        viewModelScope.launch {
            repository.clearSyncLogs(_selectedTripId.value)
            addNotification("Local logs history cleared.")
        }
    }

    // Gemini AI Travel suggestion dispatcher
    fun fetchAiSuggestions() {
        val trip = currentTrip.value ?: return
        val destination = trip.destination
        val description = trip.description

        viewModelScope.launch {
            _isAiLoading.value = true
            _aiSuggestions.value = emptyList()
            addNotification("Connecting Gemini 3.5 Flash for customized suggestions...")

            try {
                val results = GeminiService.getItinerarySuggestions(destination, description)
                _aiSuggestions.value = results
                addNotification("Gemini found ${results.size} tailored travel activities!")
            } catch (e: Exception) {
                addNotification("Failed to fetch suggestions from Gemini AI.")
            } finally {
                _isAiLoading.value = false
            }
        }
    }

    fun acceptAiSuggestion(sug: ItinerarySuggestion) {
        addItinerary(
            title = sug.title,
            timeText = sug.timeText,
            location = sug.locationName,
            category = sug.category,
            notes = sug.notes,
            creator = "Gemini Co-pilot"
        )
        // Remove from dynamic list
        _aiSuggestions.value = _aiSuggestions.value.filter { it.title != sug.title }
    }

    fun rejectAiSuggestion(sug: ItinerarySuggestion) {
        _aiSuggestions.value = _aiSuggestions.value.filter { it.title != sug.title }
    }

    // Automated simulated collaborator activity to mock live group interactions
    private fun simulateCollaboratorAction(activityName: String) {
        viewModelScope.launch {
            delay(5000)
            if (_isOffline.value) return@launch // No notifications/simulations if offline

            val names = listOf("Sophia", "Liam")
            val peer = names.random()
            
            // Randomly upvotes or makes a comment on the logs
            val isVote = kotlin.random.Random.nextBoolean()
            if (isVote) {
                // Find and upvote
                val currentList = itineraryItems.value
                val itemToUpvote = currentList.find { it.title == activityName }
                if (itemToUpvote != null) {
                    repository.updateItineraryItem(itemToUpvote.copy(voteCount = itemToUpvote.voteCount + 1))
                    val logDesc = "$peer upvoted your activity request '$activityName'."
                    repository.addSyncLog(
                        SyncLog(tripId = _selectedTripId.value, actionType = "UPDATE", description = logDesc, isLocalPending = false)
                    )
                    addNotification("$peer liked your itinerary activity '$activityName'!")
                }
            } else {
                val logDesc = "$peer updated sync status for '$activityName': 'Splendid! I am looking forward to this.'"
                repository.addSyncLog(
                    SyncLog(tripId = _selectedTripId.value, actionType = "UPDATE", description = logDesc, isLocalPending = false)
                )
                addNotification("$peer commented on your activity: 'Count me in!'")
            }
        }
    }

    // Expense math computations
    private fun calculateBalances(memberNames: List<String>, expenseItems: List<ExpenseItem>): Map<String, Double> {
        val balanceMap = memberNames.associateWith { 0.0 }.toMutableMap()
        if (memberNames.isEmpty()) return balanceMap

        for (expense in expenseItems) {
            val payer = expense.paidBy
            val amount = expense.amount

            // Register amount paid by payer
            balanceMap[payer] = (balanceMap[payer] ?: 0.0) + amount

            // Share calculation
            val splitParticipants = if (expense.sharedWith == "All") {
                memberNames
            } else {
                expense.sharedWith.split(",").map { it.trim() }.filter { it.isNotEmpty() && memberNames.contains(it) }
            }

            if (splitParticipants.isNotEmpty()) {
                val perPersonShare = amount / splitParticipants.size
                for (participant in splitParticipants) {
                    balanceMap[participant] = (balanceMap[participant] ?: 0.0) - perPersonShare
                }
            }
        }
        return balanceMap
    }

    private fun calculateSettlements(balances: Map<String, Double>): List<DebtTransfer> {
        val debtors = balances.filter { it.value < -0.01 }.map { it.key to -it.value }.toMutableList()
        val creditors = balances.filter { it.value > 0.01 }.map { it.key to it.value }.toMutableList()

        val transfers = mutableListOf<DebtTransfer>()

        var dIdx = 0
        var cIdx = 0

        while (dIdx < debtors.size && cIdx < creditors.size) {
            val (debtorName, debtAmount) = debtors[dIdx]
            val (creditorName, creditAmount) = creditors[cIdx]

            val transferAmount = min(debtAmount, creditAmount)
            if (transferAmount > 0.01) {
                transfers.add(
                    DebtTransfer(
                        from = debtorName,
                        to = creditorName,
                        amount = Math.round(transferAmount * 100.0) / 100.0
                    )
                )
            }

            // Adjust values remaining
            debtors[dIdx] = debtorName to (debtAmount - transferAmount)
            creditors[cIdx] = creditorName to (creditAmount - transferAmount)

            // Increment indices if fully paid or fully received
            if (debtors[dIdx].second <= 0.01) dIdx++
            if (creditors[cIdx].second <= 0.01) cIdx++
        }

        return transfers
    }
}

class ViewModelFactory(
    private val application: Application,
    private val repository: TripRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NomadSyncViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return NomadSyncViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
