package com.example.data.remote

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class FirestoreSyncRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun saveAndObserveProfile_authenticatedOwner_succeeds() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = FirestoreSyncRepository(firestore)
        val profileId = "prof_${UUID.randomUUID().toString().replace("-", "").take(12)}"

        val saveResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.saveProfile(
                profileId = profileId,
                profile = CloudFamilyProfile(
                    userId = uid,
                    name = "Sara",
                    role = "OWNER",
                    caregiverAlertsEnabled = true,
                    consentGranted = true,
                )
            )
        }
        assertTrue(saveResult.isSuccess)

        val profiles = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProfiles().first { list -> list.any { it.id == profileId } }
        }
        assertTrue(profiles.any { it.id == profileId && it.name == "Sara" })
    }

    @Test
    fun saveAndObserveMedicine_authenticatedOwner_succeeds() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = FirestoreSyncRepository(firestore)
        val medId = "med_${UUID.randomUUID().toString().replace("-", "").take(12)}"

        val saveResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.saveMedicine(
                medicineId = medId,
                medicine = CloudMedicine(
                    userId = uid,
                    profileId = "prof_owner",
                    name = "Metformin",
                    type = "TABLET",
                    dosageAmount = 1.0,
                    dosageUnit = "tablet",
                    frequencyType = "TWICE_DAILY",
                    scheduleSummary = "08:00, 20:00",
                    stockQuantity = 28.0,
                    stockUnit = "tablet",
                    refillThreshold = 5.0,
                    isActive = true,
                )
            )
        }
        assertTrue(saveResult.isSuccess)

        val meds = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeMedicines().first { list -> list.any { it.id == medId } }
        }
        assertTrue(meds.any { it.id == medId && it.name == "Metformin" })
    }

    @Test
    fun crossUserRead_authenticatedNonOwner_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = FirestoreSyncRepository(firestore)
        val medId = "med_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.saveMedicine(
                medicineId = medId,
                medicine = CloudMedicine(
                    userId = aliceUid,
                    profileId = "prof_owner",
                    name = "Vitamin D",
                    type = "CAPSULE",
                    dosageAmount = 1.0,
                    dosageUnit = "capsule",
                    frequencyType = "ONCE_DAILY",
                    stockQuantity = 10.0,
                    refillThreshold = 2.0,
                    isActive = true,
                )
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        var capturedCode: FirebaseFirestoreException.Code? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(aliceUid)
                    .collection("medicines").document(medId).get().await()
            }
        } catch (e: Exception) {
            capturedCode = e.unwrapFirestoreException()?.code
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, capturedCode)
    }

    @Test
    fun unauthenticatedQuery_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        var capturedCode: FirebaseFirestoreException.Code? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document("some_uid")
                    .collection("medicines").get().await()
            }
        } catch (e: Exception) {
            capturedCode = e.unwrapFirestoreException()?.code
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, capturedCode)
    }

    private companion object {
        const val ALICE_EMAIL = "alice_med@test.com"
        const val BOB_EMAIL = "bob_med@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 5000L
    }
}
