package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class TripRepository(private val database: AppDatabase) {

    val allTrips: Flow<List<Trip>> = database.tripDao.getAllTrips()

    fun getTripById(tripId: Long): Flow<Trip?> = database.tripDao.getTripByIdFlow(tripId)

    fun getItinerary(tripId: Long): Flow<List<ItineraryItem>> =
        database.itineraryDao.getItineraryForTrip(tripId)

    fun getExpenses(tripId: Long): Flow<List<ExpenseItem>> =
        database.expenseDao.getExpensesForTrip(tripId)

    fun getMembers(tripId: Long): Flow<List<Member>> =
        database.memberDao.getMembersForTrip(tripId)

    fun getSyncLogs(tripId: Long): Flow<List<SyncLog>> =
        database.syncLogDao.getSyncLogs(tripId)

    // Writers
    suspend fun createTrip(trip: Trip): Long = database.tripDao.insertTrip(trip)
    suspend fun updateTrip(trip: Trip) = database.tripDao.updateTrip(trip)
    suspend fun deleteTrip(trip: Trip) = database.tripDao.deleteTrip(trip)

    suspend fun addItineraryItem(item: ItineraryItem): Long =
        database.itineraryDao.insertItineraryItem(item)
    suspend fun updateItineraryItem(item: ItineraryItem) =
        database.itineraryDao.updateItineraryItem(item)
    suspend fun deleteItineraryItem(id: Long) =
        database.itineraryDao.deleteItineraryItemById(id)

    suspend fun addExpense(expense: ExpenseItem): Long =
        database.expenseDao.insertExpense(expense)
    suspend fun updateExpense(expense: ExpenseItem) =
        database.expenseDao.updateExpense(expense)
    suspend fun deleteExpense(id: Long) =
        database.expenseDao.deleteExpenseById(id)

    suspend fun addMember(member: Member): Long =
        database.memberDao.insertMember(member)
    suspend fun deleteMember(id: Long) =
        database.memberDao.deleteMemberById(id)

    suspend fun addSyncLog(log: SyncLog): Long =
        database.syncLogDao.insertLog(log)
    suspend fun deleteSyncLog(id: Long) =
        database.syncLogDao.deleteLogById(id)
    suspend fun clearSyncLogs(tripId: Long) =
        database.syncLogDao.clearLogs(tripId)

    // Pre-seed a gorgeous default trip if empty to make the app ready-to-test
    suspend fun checkForSeedData() {
        val currentTrips = allTrips.first()
        if (currentTrips.isEmpty()) {
            val defaultTripId = createTrip(
                Trip(
                    title = "Tokyo Cherry Blossom Escape",
                    destination = "Tokyo, Japan",
                    startDate = "Oct 12, 2026",
                    endDate = "Oct 19, 2026",
                    description = "Collaborative adventure to capture late autumn colors, enjoy street gastronomy, food safaris, and explore tech/art museums in Odaiba.",
                    isSynced = true,
                    membersCount = 3
                )
            )

            // Add members
            addMember(Member(tripId = defaultTripId, name = "Me", email = "joyjati4@gmail.com", avatarColorHex = "#FF10B981", isOnline = true))
            addMember(Member(tripId = defaultTripId, name = "Sophia", email = "sophia.g@nomad.com", avatarColorHex = "#FFEC4899", isOnline = true))
            addMember(Member(tripId = defaultTripId, name = "Liam", email = "liam.d@sync.com", avatarColorHex = "#FF3B82F6", isOnline = false))

            // Add itinerary items
            addItineraryItem(
                ItineraryItem(
                    tripId = defaultTripId,
                    title = "Arrive in Tokyo & Check-in",
                    timeText = "03:30 PM",
                    locationName = "Haneda Airport (HND) to Shinjuku Hotel",
                    category = "Flight",
                    notes = "Grab Pocket WiFi or eSIM at airport. Check-in at Hotel Gracery Tokyo.",
                    createdBy = "Liam",
                    voteCount = 2,
                    isSynced = true
                )
            )
            addItineraryItem(
                ItineraryItem(
                    tripId = defaultTripId,
                    title = "Omoide Yokocho Food Safari",
                    timeText = "07:30 PM",
                    locationName = "Shinjuku Memory Lane",
                    category = "Food",
                    notes = "Authentic yakitori under neon lanterns. Bring cash as many spots don't accept cards.",
                    createdBy = "Me",
                    voteCount = 3,
                    isSynced = true
                )
            )
            addItineraryItem(
                ItineraryItem(
                    tripId = defaultTripId,
                    title = "teamLab Planets Tech Art Exploration",
                    timeText = "10:30 AM",
                    locationName = "Toyosu, Koto City",
                    category = "Activity",
                    notes = "Interactive digital art. MUST wear shorts/pants that roll up (water rooms). Tickets pre-booked.",
                    createdBy = "Sophia",
                    voteCount = 3,
                    isSynced = true
                )
            )
            addItineraryItem(
                ItineraryItem(
                    tripId = defaultTripId,
                    title = "Group Sushi Masterclass",
                    timeText = "01:00 PM",
                    locationName = "Tsukiji Outer Market",
                    category = "Food",
                    notes = "Learn traditional nigiri preparation from a Michelin-star sushi chef.",
                    createdBy = "Me",
                    voteCount = 1,
                    isSynced = true
                )
            )

            // Add expenses
            addExpense(
                ExpenseItem(
                    tripId = defaultTripId,
                    title = "Shinjuku Hotel Gracery (6 Nights)",
                    amount = 1200.0,
                    paidBy = "Sophia",
                    sharedWith = "All",
                    category = "Hotel",
                    isSynced = true
                )
            )
            addExpense(
                ExpenseItem(
                    tripId = defaultTripId,
                    title = "teamLab Planets tickets (Group pack)",
                    amount = 105.0,
                    paidBy = "Liam",
                    sharedWith = "All",
                    category = "Sights",
                    isSynced = true
                )
            )
            addExpense(
                ExpenseItem(
                    tripId = defaultTripId,
                    title = "Michelin Ramen Dinner",
                    amount = 84.5,
                    paidBy = "Me",
                    sharedWith = "All",
                    category = "Food",
                    isSynced = true
                )
            )
            addExpense(
                ExpenseItem(
                    tripId = defaultTripId,
                    title = "eSIM & Tokyo Subway 72hr passes",
                    amount = 60.0,
                    paidBy = "Liam",
                    sharedWith = "Me, Liam", // Split only between two
                    category = "Transport",
                    isSynced = true
                )
            )

            // Logs
            addSyncLog(
                SyncLog(
                    tripId = defaultTripId,
                    actionType = "SYNC",
                    description = "Initial synchronization completed securely with NomadSync Cloud Server.",
                    isLocalPending = false
                )
            )
            addSyncLog(
                SyncLog(
                    tripId = defaultTripId,
                    actionType = "CREATE",
                    description = "Trip 'Tokyo Cherry Blossom Escape' successfully configured.",
                    isLocalPending = false
                )
            )
        }
    }
}
