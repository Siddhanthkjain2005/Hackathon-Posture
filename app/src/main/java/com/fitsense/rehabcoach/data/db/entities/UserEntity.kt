package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a user in the FitSense Rehab Coach system.
 *
 * Users can have one of two roles:
 * - **"doctor"**: Can assign exercises, view patient progress, and manage patients.
 * - **"patient"**: Can perform exercises, track own progress, and view assigned routines.
 *
 * The [username] field is enforced unique at the database level to prevent duplicate accounts.
 *
 * @property id Auto-generated primary key.
 * @property name Display name of the user.
 * @property username Unique login identifier.
 * @property passwordHash SHA-256 hashed password for authentication.
 * @property role User role, either "doctor" or "patient".
 * @property age Optional age of the user, relevant for patient profiles.
 * @property createdAt Epoch timestamp (milliseconds) when the account was created.
 */
@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Int = 0,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "username")
    val username: String,

    @ColumnInfo(name = "password_hash")
    val passwordHash: String,

    @ColumnInfo(name = "role")
    val role: String,

    @ColumnInfo(name = "age")
    val age: Int? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        /** Role constant for doctor users. */
        const val ROLE_DOCTOR = "doctor"
        /** Role constant for patient users. */
        const val ROLE_PATIENT = "patient"

        /** Validates that the given role is one of the accepted values. */
        fun isValidRole(role: String): Boolean =
            role == ROLE_DOCTOR || role == ROLE_PATIENT
    }
}
