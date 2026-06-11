package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val destination: String,
    val startDate: String,
    val endDate: String,
    val description: String = "",
    val isSynced: Boolean = true,
    val membersCount: Int = 3
)

@Entity(tableName = "itinerary_items")
data class ItineraryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val title: String,
    val timeText: String, // e.g., "10:00 AM" or "Day 1 - Morning"
    val locationName: String = "",
    val category: String, // "Flight", "Lodging", "Food", "Activity", "Other"
    val notes: String = "",
    val createdBy: String = "Me",
    val voteCount: Int = 0,
    val isSynced: Boolean = true
)

@Entity(tableName = "expenses")
data class ExpenseItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val title: String,
    val amount: Double,
    val paidBy: String,  // e.g. "Me", "Alex", "Sophia"
    val sharedWith: String, // Comma separated, e.g. "Me, Alex, Sophia" or "All"
    val category: String, // "Transport", "Food", "Hotel", "Sights", "Other"
    val timestamp: Long = System.currentTimeMillis(),
    val isSynced: Boolean = true
)

@Entity(tableName = "members")
data class Member(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val name: String,
    val email: String = "",
    val avatarColorHex: String = "#FF3F51B5",
    val isOnline: Boolean = true
)

@Entity(tableName = "sync_logs")
data class SyncLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val actionType: String, // "CREATE", "UPDATE", "EXPENSE", "SYNC", "AI_PLAN"
    val description: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isLocalPending: Boolean = false // true when action occurred while offline
)
