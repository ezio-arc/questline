package io.github.ezio4518.questline.feature.settings

import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.LoginItem
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.PanelHealth
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.testing.FakeNoticeCare
import io.github.ezio4518.questline.core.testing.FakePanelCare
import io.github.ezio4518.questline.core.testing.FakePhoneCalendar
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val main = StandardTestDispatcher()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private val repository = InMemorySettingsRepository()
    private val panel = FakePanelCare()
    private val hasNotch = MutableStateFlow(false)
    private val about = AboutApp(
        version = "1.0",
        hasWallpaperColors = false,
        handleCanHide = true,
        alarmsNeedPermission = true,
        recordsScreens = true
    )

    private fun TestScope.viewModel(loginItem: LoginItem? = null): SettingsViewModel {
        val viewModel = SettingsViewModel(
            repository,
            panel,
            FakeNoticeCare(),
            CalendarFeed(FakePhoneCalendar(), repository, backgroundScope),
            about,
            loginItem,
            hasNotch,
            worker = main
        )
        backgroundScope.launch { viewModel.state.collect() }
        runCurrent()
        return viewModel
    }

    @Test
    fun aLostChangeIsShownUntilTheNextOneIsSaved() = runTest(main) {
        val viewModel = viewModel()
        fun choose(theme: ThemeMode) {
            viewModel.change { it.copy(theme = theme) }
            runCurrent()
        }

        repository.isFull = true
        choose(ThemeMode.LIGHT)
        assertEquals(SettingsState(AppSettings(), about, notSaved = true), viewModel.state.value)

        repository.isFull = false
        choose(ThemeMode.LIGHT)
        assertEquals(
            SettingsState(AppSettings(theme = ThemeMode.LIGHT), about),
            viewModel.state.value
        )
    }

    @Test
    fun aReturnFromTheSystemsSettingsAsksThePanelAgain() = runTest(main) {
        val viewModel = viewModel()
        repeat(2) { viewModel.checkDevice() }
        assertEquals(2, panel.checks)
    }

    @Test
    fun theSwitchOfThePanelAsksThePhoneOnlyWhenItHasTo() = runTest(main) {
        val viewModel = viewModel()
        fun turn(isOn: Boolean) {
            viewModel.turnPanel(isOn)
            runCurrent()
        }

        panel.health.value = PanelHealth(isAllowed = false)
        turn(true)
        assertEquals(PanelSettings(isOn = true, isOffered = false), repository.settings.value.panel)
        assertEquals(1, panel.asks)

        turn(false)
        assertEquals(false, repository.settings.value.panel.isOn)
        panel.health.value = PanelHealth(isAllowed = true)
        turn(true)
        assertEquals(1, panel.asks)
    }

    @Test
    fun aMacThatRefusesTheStartKeepsTheSwitchOff() = runTest(main) {
        val item = FakeLoginItem()
        val viewModel = viewModel(item)

        item.isRefused = true
        viewModel.startAtLogin(true)
        runCurrent()
        assertEquals(false, viewModel.state.value?.startsAtLogin)

        item.isRefused = false
        viewModel.startAtLogin(true)
        runCurrent()
        assertEquals(true, viewModel.state.value?.startsAtLogin)
    }

    @Test
    fun aStartThatWasTurnedOffOutsideOfTheAppShowsAfterALook() = runTest(main) {
        val item = FakeLoginItem()
        val viewModel = viewModel(item)
        viewModel.startAtLogin(true)
        item.inTheSystem = false

        viewModel.checkDevice()
        runCurrent()

        assertEquals(false, viewModel.state.value?.startsAtLogin)
    }

    @Test
    fun theNotchComesBackWithTheLidOfTheMac() = runTest(main) {
        val viewModel = viewModel()
        assertEquals(false, viewModel.state.value?.hasNotch)

        hasNotch.value = true
        runCurrent()
        assertEquals(true, viewModel.state.value?.hasNotch)
    }

    private class FakeLoginItem : LoginItem {
        var inTheSystem = false
        var isRefused = false
        override val isOn = MutableStateFlow(false)

        override fun check() {
            isOn.value = inTheSystem
        }

        override fun change(isOn: Boolean) {
            if (!isRefused) inTheSystem = isOn
            check()
        }
    }
}
