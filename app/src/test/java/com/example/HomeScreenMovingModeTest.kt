package com.example

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.LatLngPoint
import com.example.data.TripEntity
import com.example.service.CanadianMileageEstimate
import com.example.service.LiveTrackingState
import com.example.service.TrackingManager
import com.example.ui.MileageViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveDriveScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeScreenMovingModeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModel: MileageViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Application>()
        TrackingManager.resetForTesting()
        runBlocking {
            AppDatabase.getDatabase(app).tripDao().clearAllTrips()
        }
        viewModel = MileageViewModel(app)
    }

    @After
    fun tearDown() {
        TrackingManager.resetForTesting()
    }

    // AI draft: human reviewer/date pending.
    @Test fun completedTripClassifiesOnFirstTap() {
        val dao = AppDatabase.getDatabase(app).tripDao()
        val draft = TripEntity(startDate = 1000L, endDate = 61000L, distanceKm = 1.2,
            type = null, startAddress = "Origin", endAddress = "Destination")
        val saved = draft.copy(id = runBlocking { dao.insertTrip(draft) })
        viewModel.continueAsGuest()
        composeTestRule.setContent { MileageTrackerApp(viewModel) }
        composeTestRule.runOnIdle { TrackingManager.onTripSavedCallback?.invoke(saved) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("end_trip_bottom_sheet").assertExists()
        composeTestRule.onNodeWithTag("end_trip_business_button").performClick()
        composeTestRule.waitUntil(5000) {
            runBlocking { dao.getTripById(saved.id)?.type == "Business" }
        }
        composeTestRule.onNodeWithTag("end_trip_bottom_sheet").assertDoesNotExist()
        org.junit.Assert.assertNull(viewModel.justCompletedTrip.value)
    }

    @Test
    fun testIdleHomeScreenShowsStandardDashboard() {
        composeTestRule.setContent {
            HomeScreen(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        // Standard idle elements exist
        composeTestRule.onNodeWithTag("home_screen").assertExists()
        composeTestRule.onNodeWithTag("home_start_drive_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_profile_avatar").assertExists()
        composeTestRule.onNodeWithTag("home_total_driven_dial").assertExists()
        composeTestRule.onNodeWithText("TOTAL DRIVEN").assertExists()
        composeTestRule.onNodeWithText("Tracking is off").assertExists()
        composeTestRule.onNodeWithText("Resets Dec 31").assertExists()
        composeTestRule.onNodeWithText("Your trips will appear here").assertExists()
        // Driving mode layout is not active
        composeTestRule.onNodeWithTag("home_screen_driving_mode").assertDoesNotExist()
    }

    @Test
    fun testMovingModeShowsLiveTrackingScreen() {
        viewModel.startManualTracking(app)
        TrackingManager.processGpsPoint(
            LatLngPoint(37.77, -122.42, timestamp = System.currentTimeMillis(), speedKmh = 25f)
        )

        composeTestRule.setContent {
            HomeScreen(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_screen_driving_mode").assertExists()
        composeTestRule.onNodeWithTag("home_tracking_banner").assertExists()
        composeTestRule.onNodeWithTag("home_tracking_stats").assertExists()
        composeTestRule.onNodeWithText("Tracking live").assertExists()
        composeTestRule.onNodeWithText("Personal").assertExists()
        composeTestRule.onNodeWithText("Business").assertExists()
        composeTestRule.onNodeWithTag("home_tracking_stop").assertExists()

        composeTestRule.onNodeWithTag("home_total_driven_dial").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_profile_avatar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_active_live_trip_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_all_trips_classified_banner").assertDoesNotExist()
    }

    @Test
    fun testLiveAmountUpdatesBeforeClassification() {
        val startedAt = Instant.parse("2026-06-01T12:00:00Z").toEpochMilli()
        val prior = TripEntity(
            id = 1,
            startDate = startedAt - 120_000,
            endDate = startedAt - 60_000,
            distanceKm = 4_990.0,
            type = "Business"
        )
        val estimate = CanadianMileageEstimate(listOf(prior))
        val trackingState = mutableStateOf(LiveTrackingState(isTracking = true, tripStartedAtMs = startedAt))
        composeTestRule.setContent {
            LiveDriveScreen(
                trackingState = trackingState.value,
                isMiles = false,
                reimbursementRate = 0.73,
                vehicleName = "Toyota RAV4",
                onVehicleChange = {},
                onStop = {},
                onDraftChange = { _, _, _, _ -> },
                canadianMileageEstimate = estimate
            )
        }

        composeTestRule.onNodeWithText("$0").assertExists()
        composeTestRule.runOnIdle {
            trackingState.value = trackingState.value.copy(distanceKm = 26.71)
        }
        composeTestRule.onNodeWithText("$18.50").assertExists()

        composeTestRule.onNodeWithTag("home_tracking_personal").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("$0").assertExists()
        composeTestRule.onNodeWithTag("home_tracking_business").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("$18.50").assertExists()
    }

    @Test
    fun testStoppingDriveReturnsToStandardDashboard() {
        viewModel.startManualTracking(app)
        TrackingManager.processGpsPoint(
            LatLngPoint(37.77, -122.42, timestamp = System.currentTimeMillis(), speedKmh = 25f)
        )

        composeTestRule.setContent {
            HomeScreen(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_screen_driving_mode").assertExists()

        composeTestRule.onNodeWithTag("home_tracking_stop").performClick()
        composeTestRule.waitForIdle()

        // Standard dashboard is restored
        composeTestRule.onNodeWithTag("home_screen").assertExists()
        composeTestRule.onNodeWithTag("home_screen_driving_mode").assertDoesNotExist()
    }
}
