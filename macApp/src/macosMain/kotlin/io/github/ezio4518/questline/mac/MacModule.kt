package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.LoginItem
import io.github.ezio4518.questline.core.data.OwnChanges
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.Storage
import io.github.ezio4518.questline.core.data.openSettingsRepository
import io.github.ezio4518.questline.core.data.openStorage
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.SessionStore
import io.github.ezio4518.questline.core.sync.Supabase
import io.github.ezio4518.questline.core.sync.SupabaseSyncClient
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.sync.questlineServer
import io.github.ezio4518.questline.feature.details.DetailsViewModel
import io.github.ezio4518.questline.feature.onboarding.OnboardingViewModel
import io.github.ezio4518.questline.feature.onboarding.PhoneCare
import io.github.ezio4518.questline.feature.rituals.CatchUpViewModel
import io.github.ezio4518.questline.feature.rituals.LockInViewModel
import io.github.ezio4518.questline.feature.rituals.MissedDays
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import io.github.ezio4518.questline.feature.rituals.WrapUpViewModel
import io.github.ezio4518.questline.feature.settings.AboutApp
import io.github.ezio4518.questline.feature.settings.AccountViewModel
import io.github.ezio4518.questline.feature.settings.ExportSource
import io.github.ezio4518.questline.feature.settings.SettingsGroup
import io.github.ezio4518.questline.feature.settings.SettingsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import io.github.ezio4518.questline.feature.upcoming.UpcomingViewModel
import io.github.ezio4518.questline.feature.vault.VaultViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import platform.Foundation.NSBundle

/** Who gets what. Each `single` is made once, when somebody first asks for it. */
internal val macModule = module {
    single<Logger> { ConsoleLogger() }
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single { openSettingsRepository(get()) }
    single { openStorage(get()) }
    single { get<Storage>().tasks }
    single { get<Storage>().sync }
    single { ExportSource(get(), get()) }
    single { Quests(get(), get(), get(), get()) }
    single { Supabase(questlineServer) }
    single<SessionStore> { SessionInKeychain(get()) }
    single { Account(get(), get()) }
    single { SyncEngine({ user -> SupabaseSyncClient(get(), get(), user) }, get(), get()) }
    single { RemoteStops(get(), NoStops) }
    single { Backup(get(), get(), get(), get(), get()) }
    single { OwnChanges(get(), get(), get(), get()) }
    single { SyncOnMac(get(), get(), get(), get()) }
    single { CalendarFeed(NoCalendar, get(), get()) }
    single<LoginItem> { LoginItemOnMac(get()) }
    single { MissedDays(get()) }
    viewModel { TodayViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { UpcomingViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { VaultViewModel(get()) }
    viewModel { (id: TaskId) -> DetailsViewModel(id, get()) }
    viewModel { LockInViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { WrapUpViewModel(get()) }
    viewModel { CatchUpViewModel(get(), get()) }
    viewModel { OpenRitual(get()) }
    viewModel { AccountViewModel(get(), get(), get<Storage>()::erase, get()) }
    viewModel {
        OnboardingViewModel(
            quests = get(),
            repository = get(),
            care = PhoneCare(NoEdgePanel, NoNotices),
            saved = get(),
            onLeave = { _, _ -> },
            pages = IntroStep.ON_MAC
        )
    }
    viewModel { SettingsViewModel(get(), NoEdgePanel, NoNotices, get(), aboutApp(), get()) }
}

private fun aboutApp() = AboutApp(
    version = NSBundle.mainBundle
        .objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "",
    hasWallpaperColors = false,
    groups = setOf(SettingsGroup.BACKUP, SettingsGroup.NOTCH)
)
